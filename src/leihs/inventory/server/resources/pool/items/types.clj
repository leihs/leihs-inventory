(ns leihs.inventory.server.resources.pool.items.types
  (:require
   [clojure.string :as clj-str]
   [leihs.inventory.server.constants :refer [PROPERTIES_PREFIX]]
   [leihs.inventory.server.resources.types :refer [pagination]]
   [leihs.inventory.server.utils.schema :refer [Date NonBlankStr Price]]
   [schema.core :as s]))

(s/defschema path-params {:pool_id s/Uuid})

(def ^:private allowed-query-params
  #{:fields :ids :model_id :only_items :parent_id :search :search_term
    :for_package :filter_q
    :borrowable :broken :in_stock :incomplete :inventory_pool_id :owned :retired
    :before_last_check
    :page :size})

(s/defschema query-params
  (s/constrained
   {(s/optional-key :fields) s/Str
    (s/optional-key :ids) [s/Uuid]
    (s/optional-key :model_id) s/Uuid
    (s/optional-key :only_items) s/Bool
    (s/optional-key :parent_id) s/Uuid
    (s/optional-key :search) s/Str
    (s/optional-key :search_term) s/Str
    (s/optional-key :for_package) s/Bool

    (s/optional-key :filter_q) s/Str

    ;; item filters
    (s/optional-key :borrowable) s/Bool
    (s/optional-key :broken) s/Bool
    (s/optional-key :in_stock) s/Bool
    (s/optional-key :incomplete) s/Bool
    (s/optional-key :inventory_pool_id) s/Uuid
    (s/optional-key :owned) s/Bool
    (s/optional-key :retired) s/Bool
    (s/optional-key :before_last_check) Date

    (s/optional-key :page) s/Int
    (s/optional-key :size) s/Int}
   #(every? allowed-query-params (keys %))
   'known-query-params-only))

(def required-columns #{:inventory_code
                        :model_id
                        :owner_id
                        :room_id})

(def nullable-columns
  #{:inventory_pool_id
    :supplier_id
    :parent_id
    :serial_number
    :invoice_number
    :invoice_date
    :last_check
    :retired
    :retired_reason
    :price
    :is_broken
    :is_incomplete
    :is_borrowable
    :status_note
    :needs_permission
    :is_inventory_relevant
    :responsible
    :insurance_number
    :note
    :name
    :user_name
    :shelf
    :item_version
    :properties})

(def columns (concat #{:id
                       :created_at
                       :updated_at}
                     required-columns
                     nullable-columns))

(def properties
  {(s/constrained s/Keyword
                  #(clj-str/starts-with? (name %) PROPERTIES_PREFIX)) s/Any})

;; Keep batch-create `ids=` review/export URLs under common ~8KB proxy limits (~41B/id).
(def ^:private max-batch-create-count 190)
(def BatchCreateCount
  (s/constrained s/Int
                 #(and (pos-int? %) (<= % max-batch-create-count))
                 'batch-create-count-1-to-190))

(def post-request
  (merge {:model_id s/Uuid
          :owner_id s/Uuid}
         {(s/optional-key :room_id) s/Uuid
          (s/optional-key :inventory_code) NonBlankStr
          (s/optional-key :count) BatchCreateCount
          (s/optional-key :insurance_number) (s/maybe s/Str)
          (s/optional-key :inventory_pool_id) (s/maybe s/Uuid)
          (s/optional-key :invoice_date) (s/maybe Date)
          (s/optional-key :invoice_number) (s/maybe s/Str)
          (s/optional-key :is_borrowable) s/Bool
          (s/optional-key :is_broken) s/Bool
          (s/optional-key :is_incomplete) s/Bool
          (s/optional-key :is_inventory_relevant) s/Bool
          (s/optional-key :item_ids) [s/Uuid]
          (s/optional-key :item_version) (s/maybe s/Str)
          (s/optional-key :last_check) (s/maybe Date)
          (s/optional-key :name) (s/maybe s/Str)
          (s/optional-key :needs_permission) s/Bool
          (s/optional-key :note) (s/maybe s/Str)
          (s/optional-key :parent_id) (s/maybe s/Uuid)
          (s/optional-key :price) (s/maybe Price)
          (s/optional-key :responsible) (s/maybe s/Str)
          (s/optional-key :retired_reason) (s/maybe s/Str)
          (s/optional-key :retired) s/Bool
          (s/optional-key :serial_number) (s/maybe s/Str)
          (s/optional-key :shelf) (s/maybe s/Str)
          (s/optional-key :status_note) (s/maybe s/Str)
          (s/optional-key :supplier_id) (s/maybe s/Uuid)
          (s/optional-key :type) (s/enum "item" "package" "license")
          (s/optional-key :user_name) (s/maybe s/Str)
          (s/optional-key :on_conflict) {(s/optional-key :serial_number) s/Str
                                         (s/optional-key :inventory_code) s/Str}}
         properties))

(def post-response-item
  (merge {:id s/Uuid
          :inventory_code s/Str
          :model_id s/Uuid
          :owner_id s/Uuid
          :room_id s/Uuid
          :insurance_number (s/maybe s/Str)
          :inventory_pool_id s/Uuid
          :invoice_date (s/maybe s/Str)
          :invoice_number (s/maybe s/Str)
          :is_borrowable s/Bool
          :is_broken s/Bool
          :is_incomplete s/Bool
          :is_inventory_relevant s/Bool
          (s/optional-key :item_ids) [s/Uuid]
          :item_version (s/maybe s/Str)
          :last_check (s/maybe s/Str)
          :name (s/maybe s/Str)
          :needs_permission s/Bool
          :note (s/maybe s/Str)
          :parent_id (s/maybe s/Uuid)
          :price (s/maybe s/Str)
          :responsible (s/maybe s/Str)
          :retired_reason (s/maybe s/Str)
          :retired s/Bool
          :serial_number (s/maybe s/Str)
          :shelf (s/maybe s/Str)
          :status_note (s/maybe s/Str)
          :supplier_id (s/maybe s/Uuid)
          :user_name (s/maybe s/Str)
          :created_at java.util.Date
          :updated_at java.util.Date}
         properties))

(def post-response
  (s/->Either [[post-response-item] post-response-item]))

(s/defschema index-item
  (merge
   {(s/optional-key :building_code) (s/maybe s/Str)
    (s/optional-key :building_name) (s/maybe s/Str)
    (s/optional-key :cover_image_id) (s/maybe s/Str)
    (s/optional-key :id) s/Uuid
    (s/optional-key :image_id) (s/maybe s/Uuid)
    (s/optional-key :insurance_number) (s/maybe s/Str)
    (s/optional-key :inventory_code) s/Str
    (s/optional-key :inventory_pool_id) s/Uuid
    (s/optional-key :inventory_pool_name) (s/maybe s/Str)
    (s/optional-key :invoice_date) (s/maybe java.util.Date)
    (s/optional-key :invoice_number) (s/maybe s/Str)
    (s/optional-key :is_borrowable) (s/maybe s/Bool)
    (s/optional-key :is_broken) (s/maybe s/Bool)
    (s/optional-key :is_incomplete) (s/maybe s/Bool)
    (s/optional-key :is_inventory_relevant) (s/maybe s/Bool)
    (s/optional-key :is_package) s/Bool
    (s/optional-key :item_version) (s/maybe s/Str)
    (s/optional-key :last_check) (s/maybe java.util.Date)
    (s/optional-key :model_id) s/Uuid
    (s/optional-key :model_name) (s/maybe s/Str)
    (s/optional-key :name) (s/maybe s/Str)
    (s/optional-key :needs_permission) (s/maybe s/Bool)
    (s/optional-key :note) (s/maybe s/Str)
    (s/optional-key :owner_id) s/Uuid
    (s/optional-key :package_items) (s/maybe s/Int)
    (s/optional-key :parent_id) (s/maybe s/Uuid)
    (s/optional-key :price) (s/maybe s/Num)
    (s/optional-key :reservation_contract_id) (s/maybe s/Uuid)
    (s/optional-key :reservation_end_date) (s/maybe s/Str)
    (s/optional-key :reservation_user_id) (s/maybe s/Uuid)
    (s/optional-key :reservation_user_name) (s/maybe s/Str)
    (s/optional-key :responsible) (s/maybe s/Str)
    (s/optional-key :retired_reason) (s/maybe s/Str)
    (s/optional-key :retired) (s/maybe java.util.Date)
    (s/optional-key :room_description) (s/maybe s/Str)
    (s/optional-key :room_id) s/Uuid
    (s/optional-key :room_name) (s/maybe s/Str)
    (s/optional-key :serial_number) (s/maybe s/Str)
    (s/optional-key :shelf) (s/maybe s/Str)
    (s/optional-key :status_note) (s/maybe s/Str)
    (s/optional-key :supplier_id) (s/maybe s/Uuid)
    (s/optional-key :url) (s/maybe s/Str)
    (s/optional-key :user_name) (s/maybe s/Str)
    (s/optional-key :content_type) (s/maybe s/Str)

    (s/optional-key :created_at) java.util.Date
    (s/optional-key :updated_at) java.util.Date}
   properties))

(def get-items-response
  (s/->Either [[index-item] {:data [index-item] :pagination pagination}]))
