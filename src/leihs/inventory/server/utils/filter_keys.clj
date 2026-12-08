(ns leihs.inventory.server.utils.filter-keys
  "Selects map keys by schema or spec."
  (:require
   [clojure.spec.alpha :as s]
   [taoensso.timbre :refer [debug]]))

(defn remove-nil-values
  "Removes all nil values from a map or a vector of maps."
  [x]
  (cond
    (map? x) (into {} (remove (comp nil? val) x))
    (sequential? x) (mapv remove-nil-values x)
    :else x))

;; #####################

(defn- allowed-keys-schema [schema-map]
  (map (fn [k]
         (cond
           (instance? schema.core.OptionalKey k) (:k k)
           (instance? schema.core.RequiredKey k) (:k k)
           :else k))
       (keys schema-map)))

(defn filter-map-by-schema [m spec]
  (let [keys-set (allowed-keys-schema spec)]
    (debug "selecting keys from:" m)
    (debug "using keys:" keys-set)
    (select-keys m keys-set)))

;; #####################

(defn- allowed-keys-spec [spec]
  (let [resolved-spec (clojure.spec.alpha/get-spec spec)
        spec-form (when resolved-spec (clojure.spec.alpha/form resolved-spec))]
    (cond
      (and (seq? spec-form) (= 'clojure.spec.alpha/keys (first spec-form)))
      (let [args (apply hash-map (rest spec-form))
            req-keys (map #(do (debug "req-un-key:" %) (-> % name keyword)) (get args :req-un))
            opt-keys (map #(do (debug "opt-un-key:" %) (-> % name keyword)) (get args :opt-un))]
        (debug "args:" args)
        (debug "req-keys:" req-keys)
        (debug "opt-keys:" opt-keys)
        (set (concat req-keys opt-keys)))
      (qualified-keyword? spec)
      #{(keyword (name spec))}

      :else
      #{})))

(defn filter-map-by-spec [m spec]
  (let [keys-set (allowed-keys-spec spec)]
    (debug "selecting keys from:" m "using keys:" keys-set)
    (select-keys m keys-set)))

(defn filter-and-coerce-by-spec
  "Filter by spec, remove-nil-values is optional"
  ([models spec]
   (filter-and-coerce-by-spec models spec false))

  ([models spec remove-nil-values?]
   (let [models (if remove-nil-values? (remove-nil-values models) models)]
     (mapv #(filter-map-by-spec % spec) models))))
