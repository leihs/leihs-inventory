(ns leihs.inventory.server.resources.pool.images.shared
  (:require
   [clojure.java.io :as io]
   [clojure.string :as str]
   [honey.sql :refer [format] :rename {format sql-format}]
   [honey.sql.helpers :as sql]
   [leihs.inventory.server.constants :refer [IMAGE_RESPONSE_CACHE_CONTROL]]
   [leihs.inventory.server.middlewares.debug :refer [log-by-severity]]
   [leihs.inventory.server.middlewares.exception-handler :refer [exception-handler]]
   [leihs.inventory.server.resources.pool.images.types :as types]
   [leihs.inventory.server.resources.pool.models.basic-coercion :as co]
   [leihs.inventory.server.utils.filter-keys :refer [filter-and-coerce-by-spec
                                                     filter-map-by-schema]]
   [leihs.inventory.server.utils.image :refer [file-to-base64
                                               resize-and-convert-to-base64]]
   [leihs.inventory.server.utils.pagination :refer [create-pagination-response]]
   [leihs.inventory.server.utils.request :refer [path-params]]
   [leihs.inventory.server.utils.response :as rh]
   [leihs.inventory.server.utils.transform :refer [to-uuid]]
   [leihs.inventory.server.utils.upload :refer [config-get sanitize-filename]]
   [next.jdbc :as jdbc]
   [ring.util.response :refer [bad-request not-found response status]])
  (:import
   [java.io ByteArrayInputStream]
   [java.util Base64]))

(def CONVERTING_ERROR "Failed to convert Base64 string")
(defn- clean-base64-string [base64-str]
  (clojure.string/replace base64-str #"\s+" ""))

(defn- url-safe-to-standard-base64 [base64-str]
  (-> base64-str
      (clojure.string/replace "-" "+")
      (clojure.string/replace "_" "/")))

(defn- add-padding [base64-str]
  (let [mod (mod (count base64-str) 4)]
    (cond
      (= mod 2) (str base64-str "==")
      (= mod 3) (str base64-str "=")
      :else base64-str)))

(defn- decode-base64-str [base64-str]
  (let [cleaned-str (-> base64-str
                        clean-base64-string
                        url-safe-to-standard-base64
                        add-padding)
        decoder (Base64/getDecoder)]
    (.decode decoder cleaned-str)))

(defn convert-base64-to-byte-stream [image-data]
  (try
    (let [content-type (:content_type image-data)
          base64-str (:content image-data)
          decoded-bytes (decode-base64-str base64-str)]
      {:status 200
       :headers {"Content-Type" content-type
                 "Content-Disposition" "inline"
                 "Cache-Control" (or IMAGE_RESPONSE_CACHE_CONTROL "no-cache")}
       :body (io/input-stream (ByteArrayInputStream. decoded-bytes))})
    (catch IllegalArgumentException e
      (log-by-severity CONVERTING_ERROR e)
      {:status 400
       :body (str CONVERTING_ERROR (.getMessage e))})))

(defn parse-accept [accept-header]
  (let [accepts (-> accept-header
                    (str/split #",")
                    (->> (map #(first (str/split % #";")))
                         (map str/trim)))]
    (cond
      (> (count accepts) 1)
      {:accept-header nil :negotiation? true}

      ;; Single text/html → HTML-only request (not content negotiation)
      (and (= 1 (count accepts))
           (= (first accepts) "text/html"))
      {:accept-header "text/html" :negotiation? false}

      ;; Multiple types with text/html → Firefox quirk → negotiation
      (some #{"text/html"} accepts)
      {:accept-header nil :negotiation? true}

      (some #{"image/*"} accepts)
      {:accept-header nil :negotiation? true}

      (some #{"*/*"} accepts)
      {:accept-header nil :negotiation? true}

      (some #{"application/json"} accepts)
      {:accept-header "application/json" :negotiation? false}

      (and (= 1 (count accepts))
           (str/starts-with? (first accepts) "image/"))
      {:accept-header (first accepts) :negotiation? false}

      (= 1 (count accepts))
      {:accept-header (first accepts) :negotiation? false}

      :else {:accept-header nil :negotiation? true})))

(defn handle-image-response
  [request image-data]
  (let [raw-accept (get-in request [:headers "accept"])
        {:keys [accept-header negotiation?]} (parse-accept raw-accept)
        json-request? (= accept-header "application/json")
        html-request? (= accept-header "text/html")]

    (cond
      ;; HTML-only request → return SPA with appropriate status
      html-request?
      (rh/index-html-response request (if image-data 200 404))

      (nil? image-data)
      (status (response {:status "failure" :message "No image found"}) 404)

      json-request?
      (response image-data)

      negotiation?
      (convert-base64-to-byte-stream image-data)

      (not= (:content_type image-data) accept-header)
      (status (response {:status "failure" :message "Requested content type not supported"}) 406)

      :else (convert-base64-to-byte-stream image-data))))

(def ERROR_POST_IMAGE "Failed to upload image")
(def ERROR_INDEX_IMAGES "Failed to retrieve images")
(def GET_IMAGE_ERROR "Failed to retrieve image")
(def GET_THUMBNAIL_ERROR "Failed to retrieve thumbnail")

(defn- filter-keys-images [m]
  (select-keys m [:filename :content_type :size :thumbnail :target_id :target_type :parent_id :content]))

(defn- target-condition
  "Restricts images to the target in the path; with pool-table also to targets of the pool."
  [request {:keys [id-key pool-table]}]
  (let [{:keys [pool_id] :as path} (get-in request [:parameters :path])]
    (cond-> [:and [:= :i.target_id (get path id-key)]]
      pool-table (conj [:in :i.target_id (-> (sql/select :id)
                                             (sql/from pool-table)
                                             (sql/where [:= :inventory_pool_id pool_id]))]))))

(defn- target-exists? [tx request {:keys [id-key pool-table]}]
  (or (nil? pool-table)
      (let [{:keys [pool_id] :as path} (get-in request [:parameters :path])]
        (-> (sql/select :id)
            (sql/from pool-table)
            (sql/where [:= :id (get path id-key)]
                       [:= :inventory_pool_id pool_id])
            sql-format
            (->> (jdbc/execute-one! tx))
            some?))))

(defn upload-image
  "Stores uploaded image + thumbnail for target (model or option)."
  [request {:keys [target-type id-key response-schema] :as opts}]
  (try
    (let [target-id (get-in request [:parameters :path id-key])
          body-stream (:body request)
          allowed-file-types (config-get :api :images :allowed-file-types)
          max-size-mb (config-get :api :images :max-size-mb)
          upload-path (config-get :api :upload-dir)
          tx (:tx request)
          content-type (get-in request [:headers "content-type"])
          filename-to-save (sanitize-filename (get-in request [:headers "x-filename"]))
          content-length (some-> (get-in request [:headers "content-length"]) Long/parseLong)
          file-full-path (str upload-path filename-to-save)
          entry {:tempfile file-full-path :filename filename-to-save
                 :content_type content-type :size content-length}

          allowed-extensions allowed-file-types
          content-extension (last (clojure.string/split content-type #"/"))]

      (cond
        (not (target-exists? tx request opts))
        (not-found {:status 404 :message "Target not found"})

        (not (some #(= content-extension %) allowed-extensions))
        (bad-request {:status 400 :message "Unsupported file type"})

        (nil? content-length)
        (bad-request {:status 400 :message "File size not defined"})

        (> content-length (* max-size-mb 1024 1024))
        (bad-request {:status 400 :message "File size exceeds limit"})

        :else
        (do
          (io/copy body-stream (io/file file-full-path))
          (let [file-content-main (file-to-base64 entry)
                main-image-data (-> entry
                                    (assoc :content file-content-main
                                           :target_id target-id
                                           :target_type target-type
                                           :thumbnail false)
                                    filter-keys-images)
                main-image-result (-> (jdbc/execute-one! tx (-> (sql/insert-into :images)
                                                                (sql/values [main-image-data])
                                                                (sql/returning :*)
                                                                sql-format))
                                      (filter-map-by-schema types/image))

                thumb-data (resize-and-convert-to-base64 file-full-path)
                thumbnail-data (-> (assoc main-image-data
                                          :content (:base64 thumb-data)
                                          :size (:file-size thumb-data)
                                          :thumbnail true
                                          :parent_id (:id main-image-result))
                                   filter-keys-images)
                thumbnail-result (-> (jdbc/execute-one! tx (-> (sql/insert-into :images)
                                                               (sql/values [thumbnail-data])
                                                               (sql/returning :*)
                                                               sql-format))
                                     (filter-map-by-schema types/image))

                data (-> {:image main-image-result
                          :thumbnail thumbnail-result
                          id-key target-id}
                         (filter-map-by-schema response-schema))]
            (status (response data) 200)))))

    (catch Exception e
      (log-by-severity ERROR_POST_IMAGE e)
      (exception-handler request ERROR_POST_IMAGE e))))

(defn index-images
  "Paginated images of target (model or option)."
  [request opts]
  (try
    (let [base-query (-> (sql/select :i.id :i.filename :i.target_id :i.size :i.thumbnail :i.content_type)
                         (sql/from [:images :i])
                         (sql/where (target-condition request opts))
                         (sql/order-by [:i.thumbnail :asc] [:i.id :asc]))]
      (response (create-pagination-response request base-query nil)))
    (catch Exception e
      (log-by-severity ERROR_INDEX_IMAGES e)
      (exception-handler request ERROR_INDEX_IMAGES e))))

(defn- get-image-by-thumbnail [request opts thumbnail? error-message]
  (try
    (let [tx (:tx request)
          image-id (-> request path-params :image_id)
          query (-> (sql/select :i.*)
                    (sql/from [:images :i])
                    (sql/where [:= :i.thumbnail thumbnail?])
                    (sql/where (target-condition request opts))
                    (cond-> image-id
                      (sql/where [:or
                                  [:= :i.id image-id]
                                  [:= :i.parent_id image-id]]))
                    sql-format)
          result (jdbc/execute-one! tx query)]
      (handle-image-response request result))
    (catch Exception e
      (log-by-severity error-message e)
      (exception-handler request error-message e))))

(defn get-image [request opts]
  (get-image-by-thumbnail request opts false GET_IMAGE_ERROR))

(defn get-thumbnail [request opts]
  (get-image-by-thumbnail request opts true GET_THUMBNAIL_ERROR))

(defn delete-image [request opts]
  (let [tx (:tx request)
        {:keys [image_id]} (:path (:parameters request))
        id (to-uuid image_id)
        res (jdbc/execute-one! tx
                               (-> (sql/delete-from :images)
                                   (sql/where [:in :id (-> (sql/select :i.id)
                                                           (sql/from [:images :i])
                                                           (sql/where [:= :i.id id]
                                                                      (target-condition request opts)))])
                                   sql-format))]
    (if (= (:next.jdbc/update-count res) 1)
      (response {:status "ok" :image_id image_id})
      (bad-request {:message "Failed to delete image"}))))

;; list and detail helpers

(def ERROR_FETCH_IMAGES_BY_TARGET_IDS "Failed to fetch images by target-ids")
(def ERROR_FETCH_IMAGES_BY_COVER_IDS "Failed to fetch images by cover-ids")

(defn- fetch-images-by-target-ids [tx target-ids]
  (when (seq target-ids)
    (try
      (let [query (-> (sql/select :id :target_id :thumbnail :filename :content_type)
                      (sql/from :images)
                      (sql/where [:in :target_id target-ids])
                      (sql/order-by [:thumbnail :asc])
                      sql-format)
            images (jdbc/execute! tx query)]
        (->> images
             (group-by :target_id)
             (map (fn [[target-id imgs]]
                    [target-id (first imgs)]))
             (into {})))
      (catch Exception e
        (log-by-severity ERROR_FETCH_IMAGES_BY_TARGET_IDS e)
        (throw e)))))

(defn- fetch-images-by-cover-ids [tx cover-ids]
  (when (seq cover-ids)
    (try
      (let [cover-ids-set (set cover-ids)
            query (-> (sql/select :id :parent_id :thumbnail :filename :content_type)
                      (sql/from :images)
                      (sql/where [:or
                                  [:in :id cover-ids]
                                  [:in :parent_id cover-ids]])
                      (sql/order-by [:thumbnail :asc])
                      sql-format)
            images (jdbc/execute! tx query)]
        (reduce (fn [acc image]
                  (let [img-id (:id image)
                        parent-id (:parent_id image)]
                    (cond-> acc
                      (contains? cover-ids-set img-id)
                      (update img-id (fn [existing]
                                       (or existing image)))
                      (contains? cover-ids-set parent-id)
                      (update parent-id (fn [existing]
                                          (or existing image))))))
                {}
                images))
      (catch Exception e
        (log-by-severity ERROR_FETCH_IMAGES_BY_COVER_IDS e)
        (throw e)))))

(defn- enrich-model-with-image [model images-by-cover-id images-by-target-id]
  (let [image (cond
                (:cover_image_id model) (get images-by-cover-id (:cover_image_id model))
                :else (get images-by-target-id (:id model)))]
    (assoc model
           :image_id (some-> image :id)
           :content_type (:content_type image))))

(defn fetch-thumbnails-for-ids [tx model-cover-ids]
  (if (empty? model-cover-ids)
    []
    (let [models-with-cover (filter :cover_image_id model-cover-ids)
          models-without-cover (remove :cover_image_id model-cover-ids)

          images-by-target-id (fetch-images-by-target-ids
                               tx
                               (map :id models-without-cover))

          images-by-cover-id (fetch-images-by-cover-ids
                              tx
                              (map :cover_image_id models-with-cover))]

      (vec (map #(enrich-model-with-image % images-by-cover-id images-by-target-id)
                model-cover-ids)))))

(defn enrich-with-image-url
  "Adds :url of the image (model or option) to a list row."
  [pool-id]
  (fn [{:keys [id image_id type] :as m}]
    (let [segment (if (= "Option" type) "options" "models")]
      (assoc m :url (when image_id
                      (str "/inventory/" pool-id "/" segment "/" id
                           "/images/" image_id))))))

(defn fetch-image-attributes
  "Non-thumbnail images of a model or option incl. cover flag and url."
  [tx {:keys [table segment]} target-id pool-id]
  (let [query (-> (sql/select
                   :i.id
                   :i.filename
                   :i.content_type
                   [[:case
                     [:= :t.cover_image_id :i.id] true
                     :else false]
                    :is_cover])
                  (sql/from [table :t])
                  (sql/right-join [:images :i] [:= :i.target_id :t.id])
                  (sql/where [:and [:= :t.id target-id] [:= :i.thumbnail false]])
                  sql-format)
        with-url (fn [{:keys [id] :as row}]
                   (assoc row :url (str "/inventory/" pool-id "/" segment "/"
                                        target-id "/images/" id)))]
    (filter-and-coerce-by-spec (mapv with-url (jdbc/execute! tx query))
                               ::co/image)))
