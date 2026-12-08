(ns leihs.inventory.server.resources.pool.options.option.images.image.thumbnail.main
  (:require
   [leihs.inventory.server.resources.pool.images.shared :refer [get-thumbnail]]))

(def ^:private target-opts {:id-key :option_id
                            :pool-table :options})

(defn get-resource [request]
  (get-thumbnail request target-opts))
