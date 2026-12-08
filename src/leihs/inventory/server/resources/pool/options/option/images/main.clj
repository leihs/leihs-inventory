(ns leihs.inventory.server.resources.pool.options.option.images.main
  (:require
   [leihs.inventory.server.resources.pool.images.shared :refer [index-images
                                                                upload-image]]
   [leihs.inventory.server.resources.pool.options.option.images.types :as types]))

(def ^:private target-opts {:id-key :option_id
                            :pool-table :options})

(defn post-resource [request]
  (upload-image request (assoc target-opts
                               :target-type "Option"
                               :response-schema types/post-response)))

(defn index-resources [request]
  (index-images request target-opts))
