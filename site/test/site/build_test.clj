(ns site.build-test
  (:require
   [clojure.string :as str]
   [clojure.test :refer [deftest is testing]]
   [nextjournal.markdown :as md]
   [site.build :as build]
   [site.content :as content]
   [site.home :as home]
   [site.layout :as layout]
   [site.markdown :as markdown]))

(def ^:private repository-root "..")

(def ^:private built (delay (build/files repository-root)))

(defn- html-files
  []
  (filter #(str/ends-with? (key %) ".html") (:ok @built)))

(def ^:private logo
  (str ">" layout/wordmark "<span class=\"dot\">.</span></a>"))

(defn- header-of
  [html]
  (re-find #"(?s)<header.*?</header>" html))

(defn- ids
  [html]
  (map second (re-seq #"\sid=\"([^\"]+)\"" html)))

(defn- links
  [html]
  (map second (re-seq #"<a[^>]*?\shref=\"([^\"]+)\"" html)))

(defn- target-of
  "Resolves a link of the site to [file anchor], or nil when it leaves it."
  [file href]
  (when-not (re-find #"^[a-z]+:" href)
    (let [[path anchor] (str/split href #"#" 2)
          directory (str/replace file #"[^/]*$" "")
          resolved (cond
                     (= "" path) file
                     (str/starts-with? path "../") (subs path (count "../"))
                     :else (str directory (str/replace path #"^\./" "")))]
      [(if (or (= "" resolved) (str/ends-with? resolved "/"))
         (str resolved "index.html")
         resolved)
       anchor])))

(deftest builds-without-errors-test
  (is (nil? (:errors @built))))

(deftest logo-test
  (testing "every page shows the wordmark in its header, linked to the home"
    (doseq [[file html] (html-files)]
      (is (str/includes? (header-of html) logo) file)))
  (testing "whatever the page is called"
    (let [html (layout/document {:title "Another product"
                                 :root "../"
                                 :path "other/"}
                                [:main])]
      (is (str/includes? (header-of html) logo))
      (is (not (str/includes? (header-of html) "Another product"))))))

(deftest links-test
  (let [pages (into {} (html-files))
        ids-by-file (update-vals pages (comp set ids))]
    (doseq [[file html] pages
            href (links html)
            :let [[target anchor :as internal] (target-of file href)]
            :when internal]
      (testing (str file " links to " href)
        (is (contains? pages target))
        (when anchor
          (is (contains? (get ids-by-file target) anchor)))))))

(deftest ids-are-unique-test
  (doseq [[file html] (html-files)]
    (is (apply distinct? (ids html)) file)))

(deftest guides-test
  (let [{:keys [pages]} (content/read-site repository-root)]
    (testing "each guide of docs/ is on the site"
      (is (= [] (content/unlisted-guides repository-root pages)))
      (is (every? #(contains? (:ok @built) (str (:slug %) "/index.html"))
                  pages)))
    (testing "a guide without a title or a summary is a mistake"
      (is (every? (comp seq :title) pages))
      (is (every? (comp seq :summary) pages)))
    (testing "a missing guide names each block the home page lost"
      (let [without-json (remove #(= "spring-boot" (:slug %)) pages)]
        (is (= #{"@PostMapping" "\"plan\": \"GOLD\"" "\"violations\""}
               (into #{} (map :marker)
                     (:errors (home/read-blocks without-json)))))))))

(deftest resolve-link-test
  (is (= "../json/#nulls" (markdown/resolve-link "../" "json.md#nulls")))
  (is (= "https://github.com/AF2B/Result/blob/main/SECURITY.md"
         (markdown/resolve-link "../" "../SECURITY.md")))
  (is (= "https://openjdk.org" (markdown/resolve-link "" "https://openjdk.org")))
  (is (= "#here" (markdown/resolve-link "../" "#here"))))

(deftest text-separates-blocks-test
  (testing "cells, rows and list items are separate words"
    (is (= "a b c d"
           (content/text (md/parse "| a | b |\n|---|---|\n| c | d |"))))
    (is (= "one two"
           (content/text (md/parse "- one\n- two")))))
  (testing "inline code and emphasis stay inside their sentence"
    (is (= "use partition here"
           (content/text (md/parse "use `partition` here"))))
    (is (= "toPartition"
           (content/text (md/parse "`to`**Partition**"))))))

