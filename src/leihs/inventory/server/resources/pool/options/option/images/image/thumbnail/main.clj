(ns leihs.inventory.server.resources.pool.options.option.images.image.thumbnail.main
  (:require
   [leihs.inventory.server.resources.pool.models.model.images.image.thumbnail.main :as thumbnail]))

(defn get-resource [request]
  (thumbnail/get-resource request))
