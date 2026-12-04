(ns leihs.inventory.server.resources.pool.options.option.images.image.main
  (:require
   [leihs.inventory.server.resources.pool.models.model.images.image.main :as image]))

(defn get-resource [request]
  (image/get-resource request))

(defn delete-resource [request]
  (image/delete-resource request))
