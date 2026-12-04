(ns leihs.inventory.server.resources.pool.options.option.images.main
  (:require
   [leihs.inventory.server.resources.pool.models.model.images.main :refer [index-images
                                                                           upload-image]]
   [leihs.inventory.server.resources.pool.options.option.images.types :as types]))

(defn post-resource [request]
  (upload-image request {:target-type "Option"
                         :id-key :option_id
                         :response-schema types/post-response}))

(defn index-resources [request]
  (index-images request :option_id))
