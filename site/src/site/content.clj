(ns site.content
  "Reads the guides of docs/ as data: pages, sections, blocks and tables."
  (:require
   [babashka.fs :as fs]
   [clojure.string :as str]
   [nextjournal.markdown :as md]))

(def repository-url
  "Where the source of the library lives."
  "https://github.com/AF2B/Result")

(def ^:private index-file "README.md")

(def ^:private block-types
  "Nodes whose children are separate cells, rows, items or blocks: their texts
  are joined with a space, so that two cells never read as one word."
  #{:doc :table :table-head :table-body :table-row
    :bullet-list :numbered-list :list-item :blockquote})

(defn text
  "Returns the plain text of a Markdown node or of a seq of them.
  - node: a node, as `nextjournal.markdown/parse` gives it"
  [node]
  (cond
    (sequential? node) (str/join (map text node))
    (= :softbreak (:type node)) " "
    (:text node) (:text node)
    :else (str/join (if (contains? block-types (:type node)) " " "")
                    (map text (:content node)))))

(defn dedent
  "Removes the indentation that every line of a quoted source shares.
  - source: the code"
  [source]
  (let [lines (str/split-lines source)
        indents (->> lines
                     (remove str/blank?)
                     (map #(count (re-find #"^ *" %))))
        shared (if (seq indents) (apply min indents) 0)]
    (str/join "\n" (map #(subs % (min shared (count %))) lines))))

(defn- heading?
  [level node]
  (and (= :heading (:type node))
       (= level (:heading-level node))))

(defn table-rows
  "Returns the body rows of a table node, each a vector of cell nodes.
  - table: a node of type :table"
  [table]
  (->> (:content table)
       (filter #(= :table-body (:type %)))
       (mapcat :content)
       (mapv (comp vec :content))))

(defn tables
  "Returns every table of a page, in order.
  - page: a page of `read-site`"
  [page]
  (filterv #(= :table (:type %)) (:content page)))

(defn link
  "Returns the first link inside a node, or nil.
  - node: a Markdown node"
  [node]
  (first (filter #(= :link (:type %)) (tree-seq :content :content node))))

(defn block
  "Returns the text of the first code block of a page that matches.
  - page: a page of `read-site`
  - info: the start of the line that opens the block, such as \"text output\"
  - marker: text inside the block
  Returns {:ok text}, or {:error {:type :content/missing-block ...}}."
  [page info marker]
  (if-let [found (->> (:content page)
                      (filter #(= :code (:type %)))
                      (filter #(str/starts-with? (str (:info %)) info))
                      (map text)
                      (filter #(str/includes? % marker))
                      first)]
    {:ok (dedent (str/trim-newline found))}
    {:error {:type :content/missing-block
             :slug (:slug page)
             :info info
             :marker marker}}))

(defn- file->slug
  [file]
  (str/replace (fs/file-name file) #"\.md$" ""))

(defn- read-page
  [docs {:keys [file summary section]}]
  (let [{:keys [content]} (md/parse (slurp (fs/file docs file)))]
    {:slug (file->slug file)
     :file (str "docs/" file)
     :title (text (first (filter #(heading? 1 %) content)))
     :summary summary
     :section section
     :content (vec (remove #(heading? 1 %) content))}))

(defn- index-entries
  "Reads the sections and the tables of the index as the order of the guides."
  [docs]
  (loop [nodes (:content (md/parse (slurp (fs/file docs index-file))))
         section nil
         entries []]
    (if-let [node (first nodes)]
      (recur (rest nodes)
             (if (heading? 2 node) (text node) section)
             (if (= :table (:type node))
               (into entries
                     (map (fn [[guide summary]]
                            {:file (get-in (link guide) [:attrs :href])
                             :summary (text summary)
                             :section section}))
                     (table-rows node))
               entries))
      entries)))

(defn- released-version
  [pom]
  (second (re-find #"<api\.baseline>(\d+)</api\.baseline>" (slurp pom))))

(defn read-site
  "Reads everything the site shows.
  - root: the root directory of the repository
  Returns {:version, :pages}, with the pages in the order of docs/README.md."
  [root]
  (let [docs (fs/file root "docs")]
    {:version (released-version (fs/file root "pom.xml"))
     :pages (mapv #(read-page docs %) (index-entries docs))}))

(defn by-section
  "Groups the pages by section, in order.
  - pages: the pages of `read-site`
  Returns a seq of [section pages]."
  [pages]
  (map (juxt (comp :section first) identity)
       (partition-by :section pages)))

(defn unlisted-guides
  "Returns the guides of docs/ that docs/README.md does not list.
  - root: the root directory of the repository
  - pages: the pages of `read-site`"
  [root pages]
  (let [listed (into #{index-file} (map #(fs/file-name (:file %))) pages)]
    (->> (fs/glob (fs/file root "docs") "*.md")
         (map fs/file-name)
         (remove listed)
         sort
         vec)))

(defn search-entries
  "Splits a page into one search entry per heading.
  - page: a page of `read-site`
  Returns maps of :slug, :title, :anchor, :heading and :text."
  [{:keys [slug title summary content]}]
  (let [entry {:slug slug :title title}]
    (->> content
         (reduce (fn [entries node]
                   (if (= :heading (:type node))
                     (conj entries (assoc entry
                                          :anchor (get-in node [:attrs :id])
                                          :heading (text node)
                                          :text ""))
                     (update-in entries [(dec (count entries)) :text]
                                str " " (text node))))
                 [(assoc entry :anchor "" :heading title :text summary)])
         (mapv #(update % :text (fn [body]
                                  (str/trim (str/replace body #"\s+" " "))))))))
