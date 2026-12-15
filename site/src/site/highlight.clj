(ns site.highlight
  "Splits source code into the few token kinds the design system colors."
  (:require
   [clojure.string :as str]))

(def ^:private java-keywords
  #{"assert" "boolean" "break" "byte" "case" "catch" "char" "class" "continue"
    "default" "do" "double" "else" "enum" "extends" "final" "finally" "float"
    "for" "if" "implements" "import" "instanceof" "int" "interface" "long"
    "new" "null" "package" "permits" "private" "protected" "public" "record"
    "return" "sealed" "short" "static" "super" "switch" "this" "throw"
    "throws" "true" "try" "false" "var" "void" "when" "while" "yield"})

(def ^:private kotlin-keywords
  #{"class" "else" "false" "for" "fun" "if" "import" "in" "is" "null" "object"
    "override" "return" "suspend" "true" "val" "var" "when" "while"})

(def ^:private keywords-by-language
  {"java" java-keywords
   "kotlin" kotlin-keywords
   "json" #{"true" "false" "null"}
   "bash" #{}})

(def ^:private code-token
  "A comment, a string, a word or any other character, one group each."
  #"(//[^\n]*|/\*[\s\S]*?\*/)|(\"(?:\\.|[^\"\\\n])*\")|(@?[A-Za-z_][A-Za-z0-9_]*)|([\s\S])")

(def ^:private xml-token
  "A comment, the text between two tags, or any other character."
  #"(<!--[\s\S]*?-->)|((?<=>)[^<>\n]+(?=</))|([\s\S])")

(defn- classify-code
  [keywords [_ comment-text string-text word other]]
  (cond
    comment-text [:comment comment-text]
    string-text [:string string-text]
    word [(if (contains? keywords word) :keyword :plain) word]
    :else [:plain other]))

(defn- classify-xml
  [[_ comment-text value other]]
  (cond
    comment-text [:comment comment-text]
    value [:string value]
    :else [:plain other]))

(defn- merge-neighbors
  "Joins tokens of one kind that follow each other."
  [tokens]
  (mapv (fn [group] [(ffirst group) (str/join (map second group))])
        (partition-by first tokens)))

(defn tokens
  "Splits source code into tokens.
  - language: the language of the block, such as \"java\"
  - source: the code
  Returns a vector of [kind text], where kind is :comment, :string, :keyword or
  :plain. The texts joined give the source back. A language without rules is
  one :plain token."
  [language source]
  (merge-neighbors
   (cond
     (= "xml" language)
     (map classify-xml (re-seq xml-token source))

     (contains? keywords-by-language language)
     (let [keywords (get keywords-by-language language)]
       (map #(classify-code keywords %) (re-seq code-token source)))

     :else
     [[:plain source]])))
