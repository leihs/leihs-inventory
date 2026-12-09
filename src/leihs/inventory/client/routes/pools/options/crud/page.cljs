(ns leihs.inventory.client.routes.pools.options.crud.page
  (:require
   ["@/components/react/scrollspy/scrollspy" :refer [Scrollspy ScrollspyItem
                                                     ScrollspyMenu]]
   ["@/routes/pools/options/crud/form" :refer [schema structure]]
   ["@@/alert-dialog" :refer [AlertDialog AlertDialogAction AlertDialogCancel
                              AlertDialogContent AlertDialogDescription
                              AlertDialogFooter AlertDialogHeader
                              AlertDialogTitle]]
   ["@@/button" :refer [Button]]
   ["@@/button-group" :refer [ButtonGroup ButtonGroupSeparator]]
   ["@@/card" :refer [Card CardContent]]
   ["@@/dropdown-menu" :refer [DropdownMenu DropdownMenuContent
                               DropdownMenuItem
                               DropdownMenuTrigger]]
   ["@@/form" :refer [Form]]
   ["@@/spinner" :refer [Spinner]]
   ["@hookform/resolvers/zod" :refer [zodResolver]]
   ["lucide-react" :refer [ChevronDown]]
   ["react-hook-form" :refer [useForm]]
   ["react-i18next" :refer [useTranslation]]
   ["react-router" :as router :refer [Link useLoaderData]]
   ["sonner" :refer [toast]]
   [cljs.core.async :as async :refer [go]]
   [cljs.core.async.interop :refer-macros [<p!]]
   [leihs.inventory.client.components.typo :refer [Typo]]
   [leihs.inventory.client.lib.client :refer [http-client]]
   [leihs.inventory.client.lib.errors :as errors]
   [leihs.inventory.client.lib.form-helper :as form-helper]
   [leihs.inventory.client.lib.utils :refer [cj jc]]
   [leihs.inventory.client.routes.pools.options.crud.components.field-dispatcher :refer [FieldDispatcher]]
   [uix.core :as uix :refer [$ defui]]
   [uix.dom]))

(def default-values {:product ""
                     :inventory_code ""
                     :version ""
                     :price 0})

(defui page []
  (let [[t] (useTranslation)
        location (router/useLocation)
        navigate (router/useNavigate)

        ;; state to get search-params from pevious route
        state (.. location -state)
        ;; remove "with_items" from the URL params
        params-with-all-items (fn []
                                (let [params (js/URLSearchParams. (.-searchParams state))]
                                  (.delete params "with_items")
                                  (.. params (toString))))

        is-create (.. location -pathname (includes "create"))
        is-delete (.. location -pathname (includes "delete"))

        is-edit (not (or is-create is-delete))

        {:keys [data]} (useLoaderData)
        form (useForm #js {:resolver (zodResolver schema)
                           :defaultValues (if is-edit
                                            (fn []
                                              (-> default-values
                                                  (merge (jc data))
                                                  form-helper/replace-nil-values
                                                  (form-helper/process-files :images)))
                                            (cj default-values))})

        is-loading (.. form -formState -isLoading)

        control (.. form -control)
        params (router/useParams)

        on-invalid (fn [data]
                     (let [invalid-filds-count (count (jc data))]
                       (if (= invalid-filds-count 0)
                         (.. toast (error (t "pool.option.create.invalid" #js {:count invalid-filds-count})))
                         (.. toast (error (t "pool.option.create.invalid" #js {:count invalid-filds-count}))))

                       (js/console.debug "is invalid: " data)))

        handle-submit (.. form -handleSubmit)
        handle-delete (fn []
                        (go
                          (let [pool-id (aget params "pool-id")
                                option-id (aget params "option-id")
                                res (<p! (-> http-client
                                             (.delete (str "/inventory/" pool-id "/options/" option-id))
                                             (.then (fn [data]
                                                      {:status (.. data -status)
                                                       :statusText (.. data -statusText)
                                                       :data (.. data -data)}))
                                             (.catch errors/error-result)))
                                status (:status res)]

                            (if (= status 200)
                              (do
                                (.. toast (success (t "pool.option.delete.success")))

                                ;; navigate to models list
                                (navigate (router/generatePath "/inventory/:pool-id/list" params)
                                          #js {:state state}))

                              ;; show error message
                              (errors/toast-error! t res ["pool.option.delete.error"])))))

        on-submit (fn [submit-data event]
                    (go
                      (let [pool-id (aget params "pool-id")
                            form-images (:images (jc submit-data))
                            new-images (filter #(nil? (:id %)) form-images)
                            images-to-delete (when is-edit
                                               (->> (:images data)
                                                    (map :id)
                                                    (remove (set (map :id form-images)))))
                            loaded-cover-id (->> (:images data) (filter :is_cover) first :id)
                            option-data (-> submit-data jc (dissoc :images) cj)

                            option-res (if is-create
                                         (<p! (-> http-client
                                                  (.post (str "/inventory/" pool-id "/options/")
                                                         (js/JSON.stringify option-data))

                                                  (.then (fn [res]
                                                           {:status (.. res -status)
                                                            :statusText (.. res -statusText)
                                                            :id (.. res -data -id)}))
                                                  (.catch errors/error-result)))

                                         (<p! (let [option-id (aget params "option-id")]
                                                (-> http-client
                                                    (.put (str "/inventory/" pool-id "/options/" option-id)
                                                          (js/JSON.stringify option-data)
                                                          (cj {:cache
                                                               {:update {(keyword option-id) "delete"}}}))
                                                    (.then (fn [res]
                                                             {:status (.. res -status)
                                                              :statusText (.. res -statusText)
                                                              :id (.. res -data -id)}))
                                                    (.catch errors/error-result)))))]
                        (.. event (preventDefault))

                        (if (not= (:status option-res) 200)
                          (errors/toast-error! t option-res [(str "pool.option." (if is-create "create" "edit") "." (:status option-res))])

                          (let [option-id (:id option-res)
                                images-path (str "/inventory/" pool-id "/options/" option-id "/images/")
                                uploaded-cover-id (atom nil)]

                            (doseq [image-id images-to-delete]
                              (<p! (.delete http-client (str images-path image-id))))

                            (doseq [{:keys [file is_cover]} new-images]
                              (let [binary-data (<p! (.. file (arrayBuffer)))
                                    image-res (<p! (-> http-client
                                                       (.post images-path
                                                              binary-data
                                                              (cj {:headers {"Content-Type" (.-type file)
                                                                             "X-Filename" (.-name file)}}))
                                                       (.then #(.-data %))))]
                                (when is_cover
                                  (reset! uploaded-cover-id (.. image-res -image -id)))))

                            (when-let [cover-id (or (->> form-images (filter :is_cover) first :id)
                                                    @uploaded-cover-id)]
                              (when (not= cover-id loaded-cover-id)
                                (<p! (.patch http-client
                                             (str "/inventory/" pool-id "/options/" option-id)
                                             (js/JSON.stringify (cj {:is_cover cover-id}))))))

                            (if is-create
                              (.. toast (success (t "pool.option.create.success")))
                              (.. toast (success (t "pool.option.edit.success"))))

                              ;; state needs to be forwarded for back navigation
                            (if is-create
                              (navigate (str (router/generatePath
                                              "/inventory/:pool-id/list"
                                              #js {:pool-id pool-id}) "?" (params-with-all-items))
                                        #js {:state state
                                             :viewTransition true})

                              (navigate (str (router/generatePath
                                              "/inventory/:pool-id/list"
                                              #js {:pool-id pool-id}) (some-> state .-searchParams))
                                        #js {:state state
                                             :viewTransition true})))))))]

    (if is-loading
      ($ :div {:class-name "flex justify-center items-center h-screen"}
         ($ Spinner))

      ($ :article
         ($ Typo {:variant :h1}
            (if is-create
              (t "pool.option.create.title")
              (t "pool.option.edit.title")))

         ($ Typo {:variant :description
                  :class-name "mb-6"}
            (if is-create
              (t "pool.option.create.description")
              (t "pool.option.edit.description")))

         ($ Card {:class-name "py-8 mb-12"}
            ($ CardContent
               ($ Scrollspy {:class-name "flex gap-4"}
                  ($ ScrollspyMenu {:class-name "w-1/5"})

                  ($ Form (merge form)
                     ($ :form {:id "option-form"
                               :class-name "space-y-12 w-full lg:w-3/5"
                               :no-validate true
                               :on-submit (handle-submit on-submit on-invalid)}

                        (for [section (jc structure)]
                          ($ ScrollspyItem {:class-name "scroll-mt-[10vh]"
                                            :key (:title section)
                                            :id (:title section)
                                            :name (t (:title section))}

                             ($ :h2 {:class-name "text-lg"} (t (:title section)))
                             ($ :hr {:class-name "mb-4"})

                             (for [block (:blocks section)]
                               ($ FieldDispatcher {:key (:name block)
                                                   :form form
                                                   :block block}))))))

                  ($ ButtonGroup {:class-name "ml-auto sticky self-end bottom-[1.5rem]"}
                     ($ Button {:type "submit"
                                :form "option-form"}
                        (if is-create
                          (t "pool.option.create.submit")
                          (t "pool.option.edit.submit")))

                     ($ ButtonGroupSeparator)
                     ($ DropdownMenu
                        ($ DropdownMenuTrigger {:asChild true}
                           ($ Button {:data-test-id "submit-dropdown"
                                      :size "icon"}
                              ($ ChevronDown {:class-name "w-4 h-4"})))
                        ($ DropdownMenuContent {:align "end"}
                           ($ DropdownMenuItem {:asChild true}
                              ($ Link {:to (str (router/generatePath "/inventory/:pool-id/list" params)
                                                (some-> state .-searchParams))
                                       :viewTransition true}
                                 (if is-create
                                   (t "pool.option.create.cancel")
                                   (t "pool.option.edit.cancel"))))

                              ;; currently disabled until decided if we want to allow deleting options
                           (when (and (not is-create)
                                      (:is_deletable data))
                             ($ DropdownMenuItem {:asChild true}
                                ($ Link {:to (router/generatePath "/inventory/:pool-id/options/:option-id/delete" params)
                                         :state state}
                                   "Delete"))))))

                     ;; Dialog when deleting a model
                  (when (and (not is-create)
                             (:is_deletable data))
                    ($ AlertDialog {:open is-delete}
                       ($ AlertDialogContent

                          ($ AlertDialogHeader
                             ($ AlertDialogTitle (t "pool.option.delete.title"))
                             ($ AlertDialogDescription (t "pool.option.delete.description")))

                          ($ AlertDialogFooter
                             ($ AlertDialogAction {:class-name "bg-destructive text-destructive-foreground 
                                                    hover:bg-destructive hover:text-destructive-foreground"
                                                   :onClick handle-delete}
                                (t "pool.option.delete.confirm"))
                             ($ AlertDialogCancel
                                ($ Link {:to (router/generatePath "/inventory/:pool-id/options/:option-id" params)
                                         :state state}

                                   (t "pool.option.delete.cancel"))))))))))))))
