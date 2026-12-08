(ns leihs.inventory.client.routes.pools.models.crud.components.fields.image-upload-field
  (:require
   ["@@/button" :refer [Button]]
   ["@@/dropzone" :refer [Dropzone DropzoneArea DropzoneFiles ErrorMessages
                          Item]]
   ["@@/radio-group" :refer [RadioGroup RadioGroupItem]]
   ["@@/table" :refer [Table TableBody TableCell TableHead TableHeader
                       TableRow]]
   ["lucide-react" :refer [Trash]]
   ["react-i18next" :refer [useTranslation]]
   [leihs.inventory.client.lib.utils :refer [cj jc]]
   [uix.core :as uix :refer [$ defui]]
   [uix.dom]))

(defn delete-by-index [index vector]
  (vec (concat (subvec vector 0 index)
               (subvec vector (inc index)))))

(defn ensure-cover
  "Marks the first image as cover when images exist and none is marked."
  [images]
  (if (or (empty? images) (some :is_cover images))
    images
    (assoc-in images [0 :is_cover] true)))

(defui ImageUploadField [{:keys [form block]}]
  (let [set-value (aget form "setValue")
        get-values (aget form "getValues")
        [t] (useTranslation)
        props (:props block)

        [images set-images!] (uix.core/use-state [])
        [error set-error!] (uix.core/use-state nil)
        cover-index (first (keep-indexed #(when (:is_cover %2) %1) images))

        handle-drop (fn [files rejections _event]
                      (if (seq rejections)
                        (set-error! rejections)
                        (set-error! nil))

                      (set-images!
                       (fn [prev]
                         (->> files
                              (map (fn [file]
                                     {:id nil
                                      :file file
                                      :is_cover false}))
                              (concat prev)
                              vec
                              ensure-cover))))

        handle-delete (fn [index]
                        (set-images!
                         #(ensure-cover (delete-by-index index %))))

        handle-cover (fn [index]
                       (set-images! #(vec (map-indexed
                                           (fn [i attrs]
                                             (assoc attrs :is_cover (= i index)))
                                           %))))]

    (uix/use-effect
     (fn []
       (let [imgs (jc (get-values "images"))]
         (when (seq imgs)
           (set-images! (ensure-cover (vec imgs))))))
     [get-values])

    (uix/use-effect
     (fn []
       (set-value "images" (cj (vec images))))
     [set-value images])

    ($ RadioGroup {:value cover-index
                   :onValueChange handle-cover}

       ($ Dropzone
          ($ DropzoneArea (merge
                           {:multiple (:multiple props)
                            :filetypes (:filetypes props)
                            :onDrop handle-drop}))

          (when error ($ ErrorMessages {:rejections error}))

          (when (seq images)
            ($ DropzoneFiles
               ($ Table
                  ($ TableHeader
                     ($ TableRow
                        ($ TableHead (t "pool.model.images.blocks.image_upload.table.description"))
                        ($ TableHead (t "pool.model.images.blocks.image_upload.table.cover_image"))
                        ($ TableHead "")))
                  ($ TableBody
                     (for [[index item] (map-indexed vector images)]
                       ($ TableRow {:key (.. (:file item) -name)}

                          ($ Item {:file (:file item)}
                             ($ TableCell
                                ($ RadioGroupItem {:value index}))
                             ($ TableCell
                                ($ :div {:class-name "flex justify-end"}
                                   ($ Button {:variant "outline"
                                              :size "icon"
                                              :type "button"
                                              :onClick (fn [] (handle-delete index))
                                              :class-name "select-none cursor-pointer"}

                                      ($ Trash {:class-name "w-4 h-4"})))))))))))))))
