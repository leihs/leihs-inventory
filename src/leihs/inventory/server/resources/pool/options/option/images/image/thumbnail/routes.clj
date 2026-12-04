(ns leihs.inventory.server.resources.pool.options.option.images.image.thumbnail.routes
  (:require
   [clojure.set]
   [leihs.inventory.server.resources.pool.models.model.images.image.constants :refer [ALLOWED_IMAGE_CONTENT_TYPES]]
   [leihs.inventory.server.resources.pool.options.option.images.image.thumbnail.main :as image-thumbnail]
   [reitit.coercion.schema]
   [reitit.coercion.spec]
   [ring.middleware.accept]
   [schema.core :as s]))

(defn routes []
  ["/options/:option_id/images/:image_id/thumbnail"
   {:get {:description "Determines image thumbnail by targetID"
          :coercion reitit.coercion.schema/coercion
          :swagger {:produces (into ["application/json"] ALLOWED_IMAGE_CONTENT_TYPES)}
          :produces (into ["application/json"] ALLOWED_IMAGE_CONTENT_TYPES)
          :parameters {:path {:pool_id s/Uuid
                              :option_id s/Uuid
                              :image_id s/Uuid}}
          :handler image-thumbnail/get-resource
          :responses {200 {:description "OK"}
                      404 {:description "Not Found"}
                      406 {:description "Requested content type not supported"}
                      500 {:description "Internal Server Error"}}}}])
