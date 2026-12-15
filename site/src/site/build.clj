(ns site.build
  "Writes the site of the library from the guides of docs/."
  (:require
   [babashka.fs :as fs]
   [cheshire.core :as json]
   [clojure.string :as str]
   [site.content :as content]
   [site.home :as home]
   [site.layout :as layout]))

(set! *warn-on-reflection* true)

(def ^:private repository-root "..")
(def ^:private output "../target/site")
(def ^:private failure-status 1)

(defn- sitemap
  [pages]
  (str "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
       "<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n"
       (str/join (for [path (cons "" (map #(str (:slug %) "/") pages))]
                   (str "<url><loc>" layout/base-url path "</loc></url>\n")))
       "</urlset>\n"))

(defn- not-found
  [{:keys [version]}]
  (layout/document
   {:title (str "Page not found | " layout/product)
    :description "This page does not exist."
    :path "404.html"
    ;; GitHub Pages answers this page at any depth.
    :root layout/base-url
    :version version
    :kind "missing"}
   [:main#main
    [:div.wrap
     [:h1 "Page not found"]
     [:p "The address may have changed. Start from the "
      [:a {:href layout/base-url} "home page"] " or from "
      [:a {:href (str layout/base-url "getting-started/")} "Getting started"]
      "."]]]))

(defn files
  "Returns every generated file of the site.
  - root: the root directory of the repository
  Returns {:ok {path text}}, or {:errors [...]} when the guides lack something
  the site shows."
  [root]
  (let [{:keys [pages] :as site} (content/read-site root)
        {shown :ok errors :errors} (home/read-blocks pages)
        unlisted (mapv (fn [file] {:type :build/unlisted-guide :file file})
                       (content/unlisted-guides root pages))
        problems (into (vec errors) unlisted)]
    (if (seq problems)
      {:errors problems}
      {:ok (into {"index.html" (home/home site shown)
                  "404.html" (not-found site)
                  "sitemap.xml" (sitemap pages)
                  "search.json" (json/generate-string
                                 (mapcat content/search-entries pages))}
                 (map (fn [previous page following]
                        [(str (:slug page) "/index.html")
                         (layout/guide site page previous following)])
                      (cons nil pages)
                      pages
                      (concat (rest pages) [nil])))})))

(defn build
  "Writes the site into target/site, replacing what was there.
  - _options: ignored; `bb` passes the arguments of the command line"
  [_options]
  (let [{written :ok errors :errors} (files repository-root)]
    (if errors
      (do (run! #(binding [*out* *err*] (prn %)) errors)
          (System/exit failure-status))
      (do (fs/delete-tree output)
          (fs/copy-tree "static" output)
          (doseq [[path text] written
                  :let [target (fs/file output path)]]
            (fs/create-dirs (fs/parent target))
            (spit target text))
          (println "Wrote" (count written) "files to target/site.")))))
