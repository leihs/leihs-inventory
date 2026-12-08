(ns leihs.inventory.server.utils.upload
  (:require
   [clojure.string :as str]))

(def config
  {:api
   {:upload-dir "/tmp/"
    :images {:max-size-mb 8
             :allowed-file-types ["png" "jpg" "jpeg"]
             :thumbnail {:width-px 100
                         :height-px 100}}
    :attachments {:max-size-mb 100
                  :allowed-file-types ["pdf" "zip" "png" "rtf" "gif" "plain"]}}})

(defn config-get
  "Fetch a nested config value. E.g. (config-get :api :images :thumbnail :width-px)"
  [& ks]
  (get-in config ks))

(defn sanitize-filename [filename]
  (str/replace filename #"[^a-zA-Z0-9_.-]" "_"))
