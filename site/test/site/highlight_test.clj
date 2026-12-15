(ns site.highlight-test
  (:require
   [clojure.string :as str]
   [clojure.test :refer [are deftest is testing]]
   [site.highlight :as highlight]))

(defn- of-kind
  [kind language source]
  (into [] (comp (filter #(= kind (first %))) (map second))
        (highlight/tokens language source)))

(deftest tokens-keep-the-source-test
  (are [language source]
       (= source (str/join (map second (highlight/tokens language source))))
    "java" "return \"a // b\"; // the end\n"
    "kotlin" "val text = \"unclosed"
    "xml" "<version>8</version>"
    "json" "{\"plan\": null}"
    "bash" "make site # build it"
    "text" "anything at all"
    nil ""))

(deftest tokens-find-what-matters-test
  (testing "a comment marker inside a string is not a comment"
    (is (= ["\"a // b\""] (of-kind :string "java" "print(\"a // b\");")))
    (is (= [] (of-kind :comment "java" "print(\"a // b\");"))))
  (testing "a keyword inside a name is not a keyword"
    (is (= ["new"] (of-kind :keyword "java" "new newPlan(renewed)")))))
