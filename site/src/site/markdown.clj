(ns site.markdown
  "Turns the Markdown of a guide into Hiccup."
  (:require
   [clojure.string :as str]
   [nextjournal.markdown :as md]
   [site.content :as content]
   [site.highlight :as highlight]))

(def ^:private label-by-language
  {"java" "Java"
   "kotlin" "Kotlin"
   "xml" "XML"
   "json" "JSON"
   "bash" "Shell"
   "text" "Text"})

(defn- label-of
  "Names a block by what the reader does with it, or else by its language."
  [language info source]
  (cond
    (= "text output" info) "Output"
    (str/includes? source "<dependency>") "Maven"
    (str/includes? source "implementation(\"") "Gradle"
    (str/starts-with? source "error:") "Compiler"
    :else (get label-by-language language language)))

(defn- quoted-file
  [info]
  (second (re-find #"from=(\S+)" (str info))))

(defn code-tokens
  "Returns the spans of highlighted code.
  - language: the language of the block
  - source: the code"
  [language source]
  (for [[kind token] (highlight/tokens language source)]
    (if (= :plain kind)
      token
      [:span {:class (name kind)} token])))

(defn code-figure
  "Returns a block of code with its label; the script of the site adds the copy
  button.
  - options: :language, :source and :label; :file links the quoted file"
  [{:keys [language source label file]}]
  [:figure.code {:data-kind (str/lower-case label)}
   [:figcaption
    (if file
      [:a {:href (str content/repository-url "/blob/main/" file)}
       (last (str/split file #"/"))]
      [:span label])]
   [:pre {:tabindex "0"}
    [:code (code-tokens language source)]]])

(defn- render-code
  [_context {:keys [info language] :as node}]
  (let [source (content/dedent (str/trim-newline (content/text node)))]
    (code-figure {:language language
                  :source source
                  :label (label-of language info source)
                  :file (quoted-file info)})))

(defn resolve-link
  "Returns the address on the site of a link written for GitHub.
  - root: the relative path from the page to the root of the site
  - href: the address in the Markdown file"
  [root href]
  (let [[_ guide anchor] (re-matches #"([a-z0-9-]+)\.md(#.*)?" href)]
    (cond
      guide (str root guide "/" anchor)
      (str/starts-with? href "../") (str content/repository-url "/blob/main/"
                                         (subs href (count "../")))
      :else href)))

(defn- render-heading
  [context {:keys [attrs heading-level] :as node}]
  (let [id (:id attrs)]
    [(keyword (str "h" heading-level)) {:id id}
     [:a.anchor {:href (str "#" id)}
      (md/into-hiccup [:span] context node)]]))

(defn- renderers
  [root]
  (assoc md/default-hiccup-renderers
         :code render-code
         :heading render-heading
         :link (fn [context {:keys [attrs] :as node}]
                 (md/into-hiccup [:a {:href (resolve-link root (:href attrs))}]
                                 context
                                 node))
         :table (fn [context node]
                  [:div.table {:tabindex "0"}
                   (md/into-hiccup [:table] context node)])))

(defn hiccup
  "Returns the Hiccup of Markdown nodes.
  - root: the relative path from the page to the root of the site
  - nodes: nodes of `site.content`"
  [root nodes]
  (md/->hiccup (renderers root) {:type :doc :content (vec nodes)}))

(defn inline
  "Returns the Hiccup of the content of one node, without its own element.
  - root: the relative path from the page to the root of the site
  - node: a node such as a table cell"
  [root node]
  (map #(md/->hiccup (renderers root) %) (:content node)))
