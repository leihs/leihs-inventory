(ns leihs.inventory.server.resources.pool.models.model.images.types
  (:require
   [leihs.inventory.server.resources.pool.images.types :refer [image]]
   [schema.core :as s]))

(def post-response {:image image
                    :thumbnail image
                    :model_id s/Uuid})
