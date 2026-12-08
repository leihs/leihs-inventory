(ns leihs.inventory.server.resources.pool.models.model.images.main
  (:require
   [leihs.inventory.server.resources.pool.images.shared :refer [index-images
                                                                upload-image]]
   [leihs.inventory.server.resources.pool.models.model.images.types :as types]))

(def ^:private target-opts {:id-key :model_id})

(defn post-resource [request]
  (upload-image request (assoc target-opts
                               :target-type "Model"
                               :response-schema types/post-response)))

(defn index-resources [request]
  (index-images request target-opts))
