(ns leihs.inventory.server.resources.pool.models.model.attachments.main
  (:require
   [leihs.inventory.server.resources.pool.attachments.shared :refer [index-attachments
                                                                     upload-attachment]]))

(defn index-resources [request]
  (index-attachments request))

(defn post-resource [request]
  (upload-attachment request))
