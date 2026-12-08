(ns leihs.inventory.server.resources.pool.images.types
  (:require
   [leihs.inventory.server.resources.types :refer [pagination]]
   [schema.core :as s]))

(def image
  {:id s/Uuid
   :target_id s/Uuid
   :content_type s/Str
   :filename s/Str
   :size (s/maybe s/Int)
   :thumbnail s/Bool})

(def get-images-response
  (s/->Either [{:data [image]
                :pagination pagination} [image]]))

(def delete-response
  {:status s/Str
   :image_id s/Uuid})

(def error-message-structure
  {:status s/Str
   :message s/Str})
