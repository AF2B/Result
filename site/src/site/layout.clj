(ns site.layout
  "The frame that every page shares: head, header, navigation and footer."
  (:require
   [hiccup2.core :as hiccup]
   [site.content :as content]
   [site.markdown :as markdown]))

(def wordmark
  "The logo of every Borba product; a blue period follows it."
  "BORBA")

(def base-url
  "Where the site is published."
  "https://af2b.github.io/Result/")

(def product
  "The name of the library, for titles and the footer."
  "Result")

(def ^:private javadoc-url "https://javadoc.io/doc/io.github.af2b/result")

(defn- header
  [root]
  [:header.site-header
   [:div.wrap
    [:a.logo {:href (if (= "" root) "./" root)
              :aria-label (str wordmark ", home")}
     wordmark [:span.dot "."]]
    [:nav.main-nav {:aria-label "Main"}
     [:a {:href (str root "getting-started/")} "Guides"]
     [:a {:href (str root "modules/")} "Modules"]
     [:a {:href javadoc-url} "Javadoc"]
     [:a {:href content/repository-url} "GitHub"]]
    [:div.search {:data-root root :hidden true}
     [:input#search {:type "search"
                     :placeholder "Search the guides"
                     :aria-label "Search the guides"
                     :aria-controls "search-results"
                     :autocomplete "off"}]
     [:ol#search-results {:hidden true}]]]])

(defn- footer
  [version]
  [:footer.site-footer
   [:div.wrap
    [:span.status "● v" version " on Maven Central"]
    [:a {:href (str content/repository-url "/blob/main/CHANGELOG.md")}
     "Changelog"]
    [:a {:href (str content/repository-url "/blob/main/CONTRIBUTING.md")}
     "Contributing"]
    [:a {:href (str content/repository-url "/blob/main/LICENSE")} "MIT"]
    [:span product " by Borba"]]])

(defn document
  "Returns the HTML of a page.
  - options: :title, :description, :path (from the root of the site), :root
    (the way back to it), :version and :kind, the class of the body
  - body: the Hiccup of the page, between header and footer"
  [{:keys [title description path root version kind]} & body]
  (str
   "<!doctype html>\n"
   (hiccup/html
    {:mode :html}
    [:html {:lang "en"}
     [:head
      [:meta {:charset "utf-8"}]
      [:meta {:name "viewport" :content "width=device-width, initial-scale=1"}]
      [:title title]
      [:meta {:name "description" :content description}]
      [:meta {:name "theme-color" :content "#000510"}]
      [:meta {:property "og:title" :content title}]
      [:meta {:property "og:description" :content description}]
      [:meta {:property "og:type" :content "website"}]
      [:meta {:property "og:url" :content (str base-url path)}]
      [:link {:rel "canonical" :href (str base-url path)}]
      [:link {:rel "icon" :type "image/svg+xml" :href (str root "mark.svg")}]
      [:link {:rel "preload" :as "font" :type "font/woff2" :crossorigin ""
              :href (str root "fonts/Inter.woff2")}]
      [:link {:rel "stylesheet" :href (str root "tokens.css")}]
      [:link {:rel "stylesheet" :href (str root "site.css")}]
      [:script {:src (str root "site.js") :defer true}]]
     [:body {:class kind}
      [:a.skip {:href "#main"} "Skip to content"]
      (header root)
      body
      (footer version)]])))

(defn- guide-links
  [root current pages]
  (for [[section guides] (content/by-section pages)]
    [:section
     [:h2 section]
     [:ul
      (for [{:keys [slug title]} guides]
        [:li [:a (cond-> {:href (str root slug "/")}
                   (= slug current) (assoc :aria-current "page"))
              title]])]]))

(defn- page-contents
  "Links to the headings of a page, when there are enough to need them."
  [nodes]
  (let [headings (filter #(and (= :heading (:type %))
                               (= 2 (:heading-level %)))
                         nodes)]
    (when (next headings)
      [:nav.contents {:aria-label "On this page"}
       [:h2 "On this page"]
       [:ul
        (for [heading headings]
          [:li [:a {:href (str "#" (get-in heading [:attrs :id]))}
                (content/text heading)]])]])))

(defn- neighbor
  [root rel caption {:keys [slug title]}]
  [:a {:class (name rel) :rel (name rel) :href (str root slug "/")}
   [:span caption] title])

(defn guide
  "Returns the HTML of a guide.
  - site: the result of `site.content/read-site`
  - page: one of its pages
  - previous: the guide before it, or nil
  - following: the guide after it, or nil"
  [{:keys [version pages]} page previous following]
  (let [root "../"
        {:keys [slug title summary file]} page]
    (document
     {:title (str title " | " product)
      :description (str title ": " summary ".")
      :path (str slug "/")
      :root root
      :version version
      :kind "guide"}
     [:div.wrap.columns
      [:details.guides {:open true}
       [:summary "All guides"]
       [:nav {:aria-label "Guides"} (guide-links root slug pages)]]
      [:main#main
       [:article
        [:h1 title]
        (markdown/hiccup root (:content page))]
       [:nav.neighbors {:aria-label "Previous and next guide"}
        (when previous (neighbor root :prev "Previous" previous))
        (when following (neighbor root :next "Next" following))]
       [:p.edit
        [:a {:href (str content/repository-url "/edit/main/" file)}
         "Improve this page on GitHub"]]]
      (page-contents (:content page))])))
