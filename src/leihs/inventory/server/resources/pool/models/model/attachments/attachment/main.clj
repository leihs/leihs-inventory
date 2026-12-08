(ns leihs.inventory.server.resources.pool.models.model.attachments.attachment.main
  (:require
   [leihs.inventory.server.resources.pool.attachments.shared :refer [delete-attachment
                                                                     get-attachment]]))

(defn get-resource [request]
  (get-attachment request))

(defn delete-resource [request]
  (delete-attachment request))
