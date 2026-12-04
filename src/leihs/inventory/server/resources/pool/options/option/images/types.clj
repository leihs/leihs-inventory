(ns leihs.inventory.server.resources.pool.options.option.images.types
  (:require
   [leihs.inventory.server.resources.pool.models.model.images.types :refer [image]]
   [schema.core :as s]))

(def post-response {:image image
                    :thumbnail image
                    :option_id s/Uuid})
