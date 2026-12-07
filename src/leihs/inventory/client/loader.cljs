(ns leihs.inventory.client.loader
  (:require
   ["react-router" :as router]
   [clojure.edn :as edn]
   [clojure.string :as str]
   [leihs.inventory.client.lib.client :refer [http-client]]
   [leihs.inventory.client.lib.utils :refer [jc cj]]
   [promesa.core :as p]))

;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;
;; This file contains the loaders for the inventory routes.
;; The loaders are used to fetch data before rendering the components.
;; The root layout loader fetches the user profile and sets the language for i18n.
;; The other loaders fetch data for the specific pages, such as models, software, etc.
;;
;; Generic view data should be named with the `data` key in the returned map.
;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;;

(defn not-found
  "Loader that throws a 404 error to trigger the error boundary"
  []
  (let [error (js/Error "Page not found")]
    (set! (.-status error) 404)
    (set! (.-statusText error) "Not Found")
    (throw error)))

(defn request-error
  "Loader that throws a other than 404 error to trigger the error boundary"
  [status]
  (let [error (js/Error "Client error")]
    (set! (.-status error) status)
    (set! (.-statusText error) "Client error")
    (throw error)))

(defn server-error
  "Loader that throws a >=500 error to trigger the error boundary"
  [status]
  (let [error (js/Error "Server error")]
    (set! (.-status error) status)
    (set! (.-statusText error) "Server error")
    (throw error)))

(defn handle-error
  [err]
  (let [status (.-status err)]
    (cond
      (and (< status 500)
           (>= status 400))
      (request-error status)

      (>= status 500)
      (server-error status)

      :else
      (throw (js/Error "Loading route data failed"
                       #js {:cause "loader-error"})))))

(defn root-layout []
  (p/let [profile (-> http-client
                      (.get "/inventory/profile/" #js {:id "profile"})
                      (.then (fn [res] (jc (.. res -data)))))
          settings (-> http-client
                       (.get "/inventory/settings/")
                       (.then #(jc (.-data %))))]
    (try
      {:profile profile
       :settings settings}
      (catch js/Error err
        (handle-error err)))))

(defn list-page [route-data]
  (let [url (js/URL. (.. route-data -request -url))
        search (.-search url)]
    (if (empty? search)
      (router/redirect "?page=1&size=50")
      (p/let [params (.. ^js route-data -params)
              pool-id (aget params "pool-id")
              categories (-> http-client
                             (.get (str "/inventory/" pool-id "/category-tree/"))
                             (.then #(jc (.-data %))))

              responsible-pools (-> http-client
                                    (.get (str "/inventory/" pool-id "/inventory-pools/?responsible=true"))
                                    (.then #(jc (.-data %))))

              fields (-> http-client
                         (.get (str "/inventory/" pool-id "/fields/?target_type=license") #js {:cache false})
                         (.then #(jc (.-data %))))

              data (-> http-client
                       (.get (str "/inventory/" pool-id "/list/" search) #js {:cache false})
                       (.then #(jc (.. % -data))))]

        (try
          {:categories categories
           :responsible-pools responsible-pools
           :fields (:fields fields)
           :data data}
          (catch js/Error err
            (handle-error err)))))))

(defn search-edit-page [route-data]
  (let [url (js/URL. (.. route-data -request -url))
        search-params (.-searchParams url)
        filter (.get search-params "filter_q")
        page (or (.get search-params "page") "1")
        size (or (.get search-params "size") "50")]

    (p/let [params (.. ^js route-data -params)
            pool-id (aget params "pool-id")
            parsed-filter (when filter (jc (edn/read-string filter)))

            query (js/encodeURIComponent parsed-filter)

            data (-> http-client
                     (.get (str "/inventory/" pool-id "/fields/?target_type=item")
                           #js {:cache false})
                     (.then #(jc (.-data %))))

            items (when filter
                    (-> http-client
                        (.get (str "/inventory/" pool-id "/items/?filter_q=" query
                                   "&page=" page "&size=" size)
                              (cj {:cache false}))
                        (.then (fn [response]
                                 (jc (.-data response))))))]

      (try
        {:data data
         :items items}
        (catch js/Error err
          (handle-error err))))))

(defn scan-edit-page [route-data]
  (p/let [params (.. ^js route-data -params)
          pool-id (aget params "pool-id")
          url (js/URL. (.. route-data -request -url))
          search-params (.-searchParams url)
          ids (vec (.getAll search-params "ids"))

          data (-> http-client
                   (.get (str "/inventory/" pool-id "/fields/?target_type=item"))
                   (.then #(jc (.-data %))))

          items (when (seq ids)
                  (-> http-client
                      (.get (str "/inventory/" pool-id "/items/?"
                                 (str/join "&" (map #(str "ids=" %) ids)))
                            #js {:cache false})
                      (.then #(jc (.-data %)))))]

    (try
      {:data data
       :items items}
      (catch js/Error err
        (handle-error err)))))

(defn software-crud-page [route-data]
  (p/let [params (.. ^js route-data -params)
          pool-id (aget params "pool-id")
          manufacturers (-> http-client
                            (.get (str "/inventory/" pool-id "/manufacturers/?type=Software") #js {:id "manufacturers"})
                            (.then #(remove (fn [el] (= "" el)) (jc (.-data %)))))

          software-id (or (:software-id (jc params)) nil)
          software-path (when software-id (str "/inventory/" pool-id "/software/" software-id))

          data (when software-path
                 (-> http-client
                     (.get software-path #js {:id software-id})
                     (.then #(jc (.-data %)))))]

    (try
      {:manufacturers manufacturers
       :data (if data data nil)}
      (catch js/Error err
        (handle-error err)))))

(defn items-crud-page [route-data]
  (p/let [params (.. ^js route-data -params)
          query-params (-> (js/URL. (.. route-data -request -url))
                           (.-search)
                           (js/URLSearchParams.))

          pool-id (aget params "pool-id")
          item-id (or (aget params "item-id") nil)
          copy-item-id (or (aget params "fromItem")
                           (.get query-params "fromItem")
                           nil)
          model-id (or (aget params "model-id") nil)

          model (when model-id
                  (-> http-client
                      (.get (str "/inventory/" pool-id "/models/" model-id)
                            #js {:cache false})
                      (.then #(jc (.-data %)))))

          item (when item-id
                 (-> http-client
                     (.get (str "/inventory/" pool-id "/items/" item-id)
                           #js {:cache false})
                     (.then #(jc (.-data %)))))

          package (when (:parent_id item)
                    (-> http-client
                        (.get (str "/inventory/" pool-id "/items/" (:parent_id item))
                              #js {:cache false})
                        (.then #(jc (.-data %)))))

          package-model (when package
                          (-> http-client
                              (.get (str "/inventory/" pool-id "/models/" (:model_id package))
                                    #js {:cache false})
                              (.then #(jc (.-data %)))))

          copy-data (when copy-item-id
                      (-> http-client
                          (.get (str "/inventory/" pool-id "/items/" copy-item-id)
                                #js {:cache false})
                          (.then #(jc (.-data %)))))

          fields (when-not item-id
                   (-> http-client
                       (.get (str "/inventory/" pool-id "/fields/?target_type=item")
                             #js {:cache false})
                       (.then #(jc (.-data %)))))]

    (try
      {:data (if item-id {:fields (:fields item)} fields)
       :copy-data (when copy-item-id {:fields (:fields copy-data)})
       :model model
       :package package
       :package-model package-model}
      (catch js/Error err
        (handle-error err)))))

(defn items-review-page [route-data]
  (p/let [params (.. ^js route-data -params)
          pool-id (aget params "pool-id")
          query-params (-> (js/URL. (.. route-data -request -url))
                           (.-search)
                           (js/URLSearchParams.))
          ;; Normalize case: list API returns lowercase UUID strings.
          ids (->> (.getAll query-params "ids")
                   (map (comp str/lower-case str))
                   vec)
          model-id (.get query-params "mid")

          model (-> http-client
                    (.get (str "/inventory/" pool-id "/models/" model-id)
                          #js {:cache false})
                    (.then #(jc (.. % -data))))

          ;; One list request; keep URL order.
          fetched-items (if (seq ids)
                          (-> http-client
                              (.get (->> ids
                                         (map #(str "ids=" %))
                                         (str/join "&")
                                         (str "/inventory/" pool-id "/items/?"))
                                    #js {:cache false})
                              (.then #(jc (.-data %))))
                          [])
          by-id (into {} (map (fn [item]
                                [(-> item :id str str/lower-case) item])
                              fetched-items))
          data (into [] (keep #(get by-id %) ids))]

    (when-not (and (seq data) (= (count data) (count ids)))
      (not-found))
    (try
      {:data data
       :model model}
      (catch js/Error err
        (handle-error err)))))

(defn packages-crud-page [route-data]
  (p/let [params (.. ^js route-data -params)
          query-params (-> (js/URL. (.. route-data -request -url))
                           (.-search)
                           (js/URLSearchParams.))

          pool-id (aget params "pool-id")
          item-id (or (aget params "item-id") nil)
          copy-item-id (or (aget params "fromItem")
                           (.get query-params "fromItem")
                           nil)
          model-id (or (aget params "model-id") nil)

          model (when model-id
                  (-> http-client
                      (.get (str "/inventory/" pool-id "/models/" model-id)
                            #js {:cache false})
                      (.then #(jc (.-data %)))))

          items (when item-id
                  (-> http-client
                      (.get (str "/inventory/" pool-id "/items/?parent_id=" item-id)
                            #js {:cache false})
                      (.then #(jc (.-data %)))))

          package (when item-id
                    (-> http-client
                        (.get (str "/inventory/" pool-id "/items/" item-id)
                              #js {:cache false})
                        (.then #(jc (.-data %)))))

          fields (when-not item-id
                   (-> http-client
                       (.get (str "/inventory/" pool-id "/fields/?target_type=package")
                             #js {:cache false})
                       (.then #(jc (.-data %)))))

          copy-data (when copy-item-id
                      (-> http-client
                          (.get (str "/inventory/" pool-id "/items/" copy-item-id)
                                #js {:cache false})
                          (.then #(jc (.-data %)))))]

    (try
      {:data (if item-id {:fields (:fields package)} fields)
       :copy-data (when copy-item-id {:fields (:fields copy-data)})
       :package package
       :items (if items items nil)
       :model (if model model nil)}
      (catch js/Error err
        (handle-error err)))))

(defn licenses-crud-page [route-data]
  (p/let [params (.. ^js route-data -params)
          query-params (-> (js/URL. (.. route-data -request -url))
                           (.-search)
                           (js/URLSearchParams.))

          pool-id (aget params "pool-id")
          item-id (or (aget params "item-id") nil)
          copy-item-id (or (aget params "fromItem")
                           (.get query-params "fromItem")
                           nil)
          software-id (or (aget params "software-id") nil)

          model (when software-id
                  (-> http-client
                      (.get (str "/inventory/" pool-id "/software/" software-id)
                            #js {:cache false})
                      (.then #(jc (.-data %)))))

          license (when item-id
                    (-> http-client
                        (.get (str "/inventory/" pool-id "/items/" item-id)
                              #js {:cache false})
                        (.then #(jc (.-data %)))))

          copy-data (when copy-item-id
                      (-> http-client
                          (.get (str "/inventory/" pool-id "/items/" copy-item-id)
                                #js {:cache false})
                          (.then #(jc (.-data %)))))

          fields (if item-id
                   {:fields (:fields license)}
                   (-> http-client
                       (.get (str "/inventory/" pool-id "/fields/?target_type=license")
                             #js {:cache false})
                       (.then #(jc (.-data %)))))]

    (try
      {:data fields
       :copy-data (when copy-item-id {:fields (:fields copy-data)})
       :model model}
      (catch js/Error err
        (handle-error err)))))

(defn models-crud-page [route-data]
  (p/let [params (.. ^js route-data -params)
          pool-id (aget params "pool-id")
          model-id (or (aget params "model-id") nil)

          entitlement-groups (-> http-client
                                 (.get (str "/inventory/" pool-id "/entitlement-groups/"))
                                 (.then #(jc (.-data %))))

          categories (-> http-client
                         (.get (str "/inventory/" pool-id "/category-tree/"))
                         (.then #(jc (.-data %))))

          manufacturers (-> http-client
                            (.get (str "/inventory/" pool-id "/manufacturers/?type=Model")
                                  #js {:id "manufacturers"})
                            (.then #(remove (fn [el] (= "" el)) (jc (.-data %)))))

          model-path (when model-id
                       (str "/inventory/" pool-id "/models/" model-id))

          data (when model-path
                 (-> http-client
                     (.get model-path #js {:id model-id})
                     (.then #(jc (.-data %)))))]

    (try
      {:categories categories
       :manufacturers manufacturers
       :entitlement-groups entitlement-groups
       :data (if data data nil)}
      (catch js/Error err
        (handle-error err)))))

(defn options-crud-page [route-data]
  (p/let [params (.. ^js route-data -params)
          pool-id (aget params "pool-id")
          option-id (or (aget params "option-id") nil)

          option-path (when option-id
                        (str "/inventory/" pool-id "/options/" option-id))

          data (when option-path
                 (-> http-client
                     (.get option-path #js {:id option-id})
                     (.then #(jc (.-data %)))))]

    (try
      {:data (if data data nil)}
      (catch js/Error err
        (handle-error err)))))

(defn entitlement-groups-page [route-data]
  (let [url (js/URL. (.. route-data -request -url))
        search (.-search url)]
    (if (empty? search)
      (router/redirect "?page=1&size=50")
      (p/let [params (.. ^js route-data -params)
              pool-id (aget params "pool-id")
              data (-> http-client
                       (.get (str "/inventory/" pool-id "/entitlement-groups/" search)
                             #js {:cache false})
                       (.then (fn [res]
                                (jc (.. res -data))))
                       (.catch (fn [error]
                                 (js/console.error "Error fetching entitlement groups" error)
                                 (throw error))))]

        (try
          {:data data}
          (catch js/Error err
            (handle-error err)))))))

(defn entitlement-group-crud-page [route-data]
  (p/let [params (.. ^js route-data -params)
          pool-id (aget params "pool-id")
          entitlement-group-id (or (aget params "entitlement-group-id") nil)

          entitlement-group-path (when entitlement-group-id
                                   (str "/inventory/" pool-id "/entitlement-groups/" entitlement-group-id))

          data (when entitlement-group-path
                 (-> http-client
                     (.get entitlement-group-path #js {:id entitlement-group-id})
                     (.then #(jc (.-data %)))
                     (.catch (fn [error]
                               (js/console.error "Error fetching entitlement group" error)
                               (throw error)))))]

    (try
      {:data (if data data nil)}
      (catch js/Error err
        (handle-error err)))))

(defn templates-page [route-data]
  (let [url (js/URL. (.. route-data -request -url))
        search (.-search url)]
    (if (empty? search)
      (router/redirect "?page=1&size=50")
      (p/let [params (.. ^js route-data -params)
              pool-id (aget params "pool-id")
              data (-> http-client
                       (.get (str "/inventory/" pool-id "/templates/" search)
                             #js {:cache false})
                       (.then (fn [res]
                                (jc (.. res -data)))))]

        (try
          {:data data}
          (catch js/Error err
            (handle-error err)))))))

(defn template-crud-page [route-data]
  (p/let [params (.. ^js route-data -params)
          pool-id (aget params "pool-id")
          template-id (or (aget params "template-id") nil)

          template-path (when template-id
                          (str "/inventory/" pool-id "/templates/" template-id))

          data (when template-path
                 (-> http-client
                     (.get template-path #js {:id template-id})
                     (.then #(jc (.-data %)))))]

    (try
      {:data (if data data nil)}
      (catch js/Error err
        (handle-error err)))))

(defn error-test
  "Test loader that always throws an error"
  []
  (throw (js/Error "Test loader error - this should trigger the error boundary!"
                   #js {:cause "loader-error"})))
