(ns site.home
  "The home page. Its code and its answers are taken from the guides, which the
  build of the library compiles and runs."
  (:require
   [clojure.string :as str]
   [site.content :as content]
   [site.layout :as layout]
   [site.markdown :as markdown]))

(def ^:private root "")

(def ^:private handled-line
  "    case Result.Err(ContractClosed(var day)) -> \"closed since \" + day;")

(def ^:private blocks
  "The code the page shows: its guide, how the block opens and text inside it."
  {:maven ["getting-started" "xml" "<dependency>"]
   :gradle ["getting-started" "kotlin" "implementation("]
   :errors ["getting-started" "java" "sealed interface EnrollError"]
   :report ["getting-started" "java" "static String report"]
   :printed ["getting-started" "text output" "M-001 joins BASIC"]
   :new-error ["getting-started" "java ignore" "record ContractClosed"]
   :compiler ["getting-started" "text" "error: the switch"]
   :form ["keeping-every-error" "java" "Result.zipAll("]
   :violations ["keeping-every-error" "text output" "rejected, bad lines"]
   :controller ["spring-boot" "java from=" "@PostMapping"]
   :request ["spring-boot" "json from=" "\"plan\": \"GOLD\""]
   :answer ["spring-boot" "json from=" "\"violations\""]})

(defn read-blocks
  "Finds the code the page shows.
  - pages: the pages of `site.content/read-site`
  Returns {:ok blocks}, or {:errors [...]} with every block that is missing."
  [pages]
  (let [page-by-slug (into {} (map (juxt :slug identity)) pages)
        found (update-vals blocks
                           (fn [[slug info marker]]
                             (content/block (get page-by-slug slug)
                                            info
                                            marker)))
        errors (into [] (keep :error) (vals found))]
    (if (seq errors)
      {:errors errors}
      {:ok (update-vals found :ok)})))

(defn- without-imports
  [source]
  (->> (str/split-lines source)
       (remove #(str/starts-with? % "import "))
       (str/join "\n")
       str/trim))

(defn- capitalize-first
  [sentence]
  (str (str/upper-case (subs sentence 0 1)) (subs sentence 1)))

(defn- code
  [language label source]
  (markdown/code-figure {:language language :label label :source source}))

(defn- step
  [id caption checked?]
  (list
   [:input {:type "radio" :name "step" :id id :checked checked?}]
   [:label {:for id} caption]))

(defn- demo
  "Shows what the compiler says before and after a new error. The steps are
  radio buttons, so they work without a script."
  [{:keys [errors report printed new-error compiler]}]
  (let [report-lines (str/split-lines report)
        [before after] (split-with #(not= "  };" %) report-lines)
        java #(markdown/code-tokens "java" %)]
    [:form.demo {:aria-label "What happens when you add an error"}
     [:div.steps
      (step "step-start" "Two errors" true)
      (step "step-add" "Add a third" false)
      (step "step-handle" "Handle it" false)]
     [:div.panes
      [:pre.source {:tabindex "0"}
       [:code
        (java (str (without-imports errors) "\n"))
        [:ins.new-error (java (str new-error "\n"))]
        (java (str "\n" (str/join "\n" before) "\n"))
        [:ins.new-case (java (str handled-line "\n"))]
        (java (str/join "\n" after))]]
      [:div.result {:aria-live "polite"}
       [:div.on-start
        [:p.verdict.passes "Compiles"]
        [:pre printed]]
       [:div.on-add
        [:p.verdict.fails "Does not compile"]
        [:pre compiler]
        [:p "The compiler points at every " [:code "switch"]
         " that has no answer for a closed contract."]]
       [:div.on-handle
        [:p.verdict.passes "Compiles"]
        [:p "Every caller now says what a closed contract means to it. "
         "Nobody had to search for them."]]]]]))

(defn- cost-bars
  "Compares rejecting an input with a result and with an exception, in the
  scale of the slower one."
  [performance]
  (let [rows (content/table-rows (first (content/tables performance)))
        cell #(content/text (nth %1 %2 nil))
        row (fn [way] (first (filter #(= way (cell % 0)) rows)))
        bars [["Result" (row "Result")]
              ["Exception" (row "exception")]]
        slowest (apply max (map #(parse-double (cell (second %) 2)) bars))]
    [:dl.bars
     (for [[way measured] bars
           :let [nanoseconds (cell measured 2)]]
       (list
        [:dt way]
        [:dd
         [:span.bar {:style (str "width:calc(100% * " nanoseconds
                                 " / " slowest ")")}]
         [:span.measure
          [:b nanoseconds " ns"] " " (cell measured 3) " bytes"]]))]))

(defn- module-list
  [modules]
  [:ul.modules
   (for [[artifact purpose] (content/table-rows
                             (first (content/tables modules)))]
     [:li
      [:h3 (markdown/inline root artifact)]
      [:p (markdown/inline root purpose)]])])

(defn- guide-list
  [pages]
  [:div.guide-sections
   (for [[section guides] (content/by-section pages)]
     [:section
      [:h3 section]
      [:ul
       (for [{:keys [slug title summary]} guides]
         [:li [:a {:href (str root slug "/")} title]
          [:span (capitalize-first summary)]])]])])

(defn home
  "Returns the HTML of the home page.
  - site: the result of `site.content/read-site`
  - shown: the blocks of `read-blocks`"
  [{:keys [version pages]} shown]
  (let [page (into {} (map (juxt :slug identity)) pages)]
    (layout/document
     {:title "Result: a typed success or failure for Java"
      :description (str "Result<T, E> for Java 21. Add a new error, and every "
                        "place that does not handle it stops compiling.")
      :path ""
      :root root
      :version version
      :kind "home"}
     [:main#main
      [:section.hero
       [:div.wrap
        [:div.opening
         [:h1 layout/product [:span.dot "."]]
         [:div
          [:p.lead "A typed success or failure for Java 21. Add a new error, "
           "and every place that does not handle it stops compiling."]
          [:p.actions
           [:a.button.primary {:href "getting-started/"} "Get started"]
           [:a.button {:href "spring-boot/"} "Use it with Spring Boot"]]]]
        (demo shown)]]
      [:section
       [:div.wrap
        [:div.split
         [:div
          [:h2 "Install"]
          [:p "Java 21 or newer. The core has no runtime dependencies."]]
         [:div.stack
          (code "xml" "Maven" (:maven shown))
          (code "kotlin" "Gradle" (:gradle shown))]]]]
      [:section
       [:div.wrap
        [:h2 "Report every mistake at once"]
        [:p.intro "A form with three bad fields, or a file with forty bad "
         "lines, gets one complete answer. "
         [:a {:href "keeping-every-error/"} "Keeping every error"]
         " builds this example."]
        [:div.pair
         (code "java" "Java" (without-imports (:form shown)))
         (code "text" "Output" (:violations shown))]]]
      [:section
       [:div.wrap
        [:h2 "Return it from a controller"]
        [:p.intro "Spring Boot answers the value of a success, and turns an "
         "error into a problem detail with its status. The "
         [:a {:href "spring-boot/"} "Spring Boot guide"]
         " builds this API."]
        [:div.pair
         (code "java" "Controller" (:controller shown))
         [:div.stack
          (code "json" "POST /members" (:request shown))
          (code "json" "400 Bad Request" (:answer shown))]]]]
      [:section
       [:div.wrap
        [:div.split
         [:div
          [:h2 "Rejecting is cheap"]
          [:p "An exception fills a stack trace. A result is one small object. "
           [:a {:href "performance/"} "See the benchmark"]
           " and the machine it ran on."]]
         (cost-bars (page "performance"))]]]
      [:section
       [:div.wrap
        [:h2 "Works with what you already use"]
        (module-list (page "modules"))]]
      [:section
       [:div.wrap
        [:h2 "Guides"]
        (guide-list pages)]]])))
