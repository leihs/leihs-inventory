(ns leihs.inventory.server.resources.pool.options.option.main
  (:require
   [clojure.set]
   [honey.sql :refer [format] :as sq :rename {format sql-format}]
   [honey.sql.helpers :as sql]
   [leihs.inventory.server.middlewares.debug :refer [log-by-severity]]
   [leihs.inventory.server.middlewares.exception-handler :refer [exception-handler]]
   [leihs.inventory.server.resources.pool.cast-helper :refer [parse-to-bigdecimal-or-nil]]
   [leihs.inventory.server.resources.pool.common :refer [is-option-deletable?]]
   [leihs.inventory.server.resources.pool.images.shared :refer [fetch-image-attributes]]
   [leihs.inventory.server.resources.pool.options.option.types :as type]
   [leihs.inventory.server.utils.filter-keys :refer [filter-map-by-spec]]
   [leihs.inventory.server.utils.transform :refer [blank-strings-to-nil to-uuid]]
   [next.jdbc :as jdbc]
   [ring.util.response :refer [not-found response]]))

(def DELETE_OPTION_ERROR "Failed to delete option")
(def FETCH_OPTION_ERROR "Failed to fetch option")
(def UPDATE_OPTION_ERROR "Failed to update option")

(defn get-resource [request]
  (try
    (let [tx (get-in request [:tx])
          option-id (to-uuid (get-in request [:path-params :option_id]))
          pool-id (to-uuid (get-in request [:path-params :pool_id]))
          query (-> (sql/select :o.*)
                    (sql/from [:options :o])
                    (sql/where [:= :o.id option-id])
                    (sql/where [:= :o.inventory_pool_id [:cast pool-id :uuid]])
                    sql-format)
          result (jdbc/execute-one! tx query)]

      (if result
        (response (-> result
                      (assoc :is_deletable (is-option-deletable? tx option-id)
                             :images (fetch-image-attributes
                                      tx {:table :options :segment "options"}
                                      option-id pool-id))
                      (filter-map-by-spec ::type/get-response-option)))
        (not-found {:message FETCH_OPTION_ERROR})))
    (catch Exception e
      (log-by-severity FETCH_OPTION_ERROR e)
      (exception-handler request FETCH_OPTION_ERROR e))))

(defn put-resource [request]
  (try
    (let [option-id (to-uuid (get-in request [:path-params :option_id]))
          pool-id (to-uuid (get-in request [:path-params :pool_id]))
          multipart (get-in request [:parameters :body])
          tx (:tx request)
          price (parse-to-bigdecimal-or-nil (:price multipart))
          option-data (-> multipart
                          blank-strings-to-nil
                          (assoc :price price))
          query (-> (sql/update :options)
                    (sql/set option-data)
                    (sql/where [:= :id option-id]
                               [:= :inventory_pool_id pool-id])
                    (sql/returning :*)
                    sql-format)
          updated-model (jdbc/execute-one! tx query)]

      (if updated-model
        (response (-> updated-model
                      (filter-map-by-spec ::type/get-response-option)))
        (not-found {:message UPDATE_OPTION_ERROR})))
    (catch Exception e
      (log-by-severity UPDATE_OPTION_ERROR e)
      (exception-handler request UPDATE_OPTION_ERROR e))))

(defn delete-resource [request]
  (try
    (let [option-id (to-uuid (get-in request [:path-params :option_id]))
          pool-id (to-uuid (get-in request [:path-params :pool_id]))
          tx (:tx request)
          query (-> (sql/delete-from :options)
                    (sql/where [:= :id option-id]
                               [:= :inventory_pool_id pool-id])
                    (sql/returning :*)
                    sql-format)]
      (if-let [deleted-option (jdbc/execute-one! tx query)]
        (do
          (jdbc/execute! tx (-> (sql/delete-from :images)
                                (sql/where [:= :target_id option-id])
                                sql-format))
          (response (-> deleted-option
                        (filter-map-by-spec ::type/get-response-option))))
        (not-found {:message DELETE_OPTION_ERROR})))
    (catch Exception e
      (log-by-severity DELETE_OPTION_ERROR e)
      (exception-handler request DELETE_OPTION_ERROR e))))

(defn patch-resource [request]
  (let [option-id (to-uuid (get-in request [:path-params :option_id]))
        pool-id (to-uuid (get-in request [:path-params :pool_id]))
        tx (:tx request)
        image-id (-> request :body-params :is_cover to-uuid)
        image (jdbc/execute-one! tx (-> (sql/select :id)
                                        (sql/from :images)
                                        (sql/where [:= :id image-id]
                                                   [:= :target_id option-id])
                                        sql-format))]
    (if-let [updated (when image
                       (jdbc/execute-one! tx (-> (sql/update :options)
                                                 (sql/set {:cover_image_id image-id})
                                                 (sql/where [:= :id option-id]
                                                            [:= :inventory_pool_id pool-id])
                                                 (sql/returning :id :cover_image_id)
                                                 sql-format)))]
      (response updated)
      (not-found {:message UPDATE_OPTION_ERROR}))))
