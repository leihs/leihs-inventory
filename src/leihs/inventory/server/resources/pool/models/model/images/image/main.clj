(ns leihs.inventory.server.resources.pool.models.model.images.image.main
  (:require
   [leihs.inventory.server.resources.pool.images.shared :refer [delete-image
                                                                get-image]]))

(def ^:private target-opts {:id-key :model_id})

(defn get-resource [request]
  (get-image request target-opts))

(defn delete-resource [request]
  (delete-image request target-opts))
