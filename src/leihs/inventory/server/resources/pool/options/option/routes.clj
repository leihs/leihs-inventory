(ns leihs.inventory.server.resources.pool.options.option.routes
  (:require
   [leihs.inventory.server.resources.pool.options.option.main :as option]
   [leihs.inventory.server.resources.pool.options.option.types :refer [patch-response]]
   [leihs.inventory.server.resources.pool.options.types :refer [response-option-object]]
   [reitit.coercion.schema]
   [reitit.coercion.spec :as spec]
   [ring.middleware.accept]
   [schema.core :as s]))

(defn routes []
  ["/options/:option_id"
   {:get {:accept "application/json"
          :coercion spec/coercion
          :parameters {:path {:pool_id uuid?
                              :option_id uuid?}}
          :produces ["application/json"]
          :handler option/get-resource
          :responses {200 {:description "OK"
                           :body response-option-object}
                      404 {:description "Not Found"}
                      500 {:description "Internal Server Error"}}}

    :put {:accept "application/json"
          :coercion spec/coercion
          :parameters {:path {:pool_id uuid?
                              :option_id uuid?}
                       :body :option/body}
          :produces ["application/json"]
          :handler option/put-resource
          :responses {200 {:description "OK"
                           :body response-option-object}
                      404 {:description "Not Found"}
                      500 {:description "Internal Server Error"}}}

    :patch {:accept "application/json"
            :description "Sets cover image of option"
            :coercion reitit.coercion.schema/coercion
            :produces ["application/json"]
            :parameters {:path {:pool_id s/Uuid
                                :option_id s/Uuid}
                         :body {:is_cover s/Uuid}}
            :handler option/patch-resource
            :responses {200 {:description "OK"
                             :body patch-response}
                        404 {:description "Not Found"}
                        500 {:description "Internal Server Error"}}}

    :delete {:accept "application/json"
             :coercion spec/coercion
             :parameters {:path {:pool_id uuid?
                                 :option_id uuid?}}
             :produces ["application/json"]
             :handler option/delete-resource
             :responses {200 {:description "OK"
                              :body response-option-object}
                         404 {:description "Not Found"}
                         500 {:description "Internal Server Error"}}}}])
