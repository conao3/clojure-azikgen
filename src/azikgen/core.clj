(ns azikgen.core
  (:require
   [clj-yaml.core :as yaml]
   [clojure.data.json :as json]
   [clojure.java.io :as io]
   [clojure.tools.logging :as log])
  (:gen-class))

(defn- key-widths [rules]
  (->> (keys rules) (filter string?) (map count) (filter pos?) distinct sort))

(defn- decode [rules widths inpt]
  (when (seq inpt)
    (let [end (count inpt)
          ;; Reachable suffixes hold a sequence of output tokens; nil means
          ;; there is no match. The empty suffix is reachable.
          decoded (loop [start (dec end), suffixes [()]]
                    (if (neg? start)
                      (peek suffixes)
                      (let [match (some (fn [width]
                                          (let [next-start (+ start width)]
                                            (when-let [suffix (nth suffixes (- end next-start))]
                                              (when-let [token (get rules (subs inpt start next-start))]
                                                (cons token suffix)))))
                                        (take-while #(<= % (- end start)) widths))]
                        (recur (dec start) (conj suffixes match)))))]
      (or decoded
          (throw (ex-info (format "Cannot interpret %s using current rule set" inpt)
                          {:input inpt}))))))

(defn apply-rule
  "Decode input using the shortest prefix that permits a complete match.
  Return nil for empty input and throw when no combination matches."
  [rules inpt]
  (decode rules (key-widths rules) inpt))

(defn- mapping-key [key]
  (if (or (string? key) (keyword? key) (symbol? key))
    (name key)
    (throw (ex-info (format "Mapping keys must be strings, got %s" (pr-str key))
                    {:key key}))))

(defn- input-sequence [value]
  (if (string? value)
    value
    (throw (ex-info (format "Input sequences must be strings, got %s (quote YAML scalars)" (pr-str value))
                    {:value value}))))

(defn- output-string [value]
  (if (string? value)
    value
    (throw (ex-info (format "Output values must be strings, got %s (quote YAML scalars)" (pr-str value))
                    {:value value}))))

(defn handler-matrix-rule [step]
  (let [base (mapv input-sequence (:base step))
        width (count base)]
    (->> (mapcat (fn [[key row]]
                   (let [prefix (mapping-key key)]
                     (when-not (and (sequential? row) (= width (count row)))
                       (throw (ex-info (format "Matrix row %s must have %d entries (use null for gaps)"
                                               (pr-str prefix) width)
                                       {:row prefix :expected-width width})))
                     (keep (fn [[b v]] (when (some? v) [(str prefix b) (output-string v)]))
                           (map vector base row))))
                 (:matrix step))
         (into {}))))

(defn handler-postfix-rule [step]
  (->> (for [[kk kv] (:matrix step)
             [pk pv] (:postfix step)]
         [(str (mapping-key kk) (mapping-key pk)) (str kv pv)])
       (into {})))

(defn handler-raw-rule [step]
  (into {} (map (fn [[k v]] [(mapping-key k) (output-string v)])) (:matrix step)))

(defn handler-dependent-macro-rule [rules step]
  (let [macros (update-vals (:macro step) input-sequence)
        widths (key-widths rules)]
    (into {}
          (for [p (map input-sequence (:pre step))
                [mk mv] macros]
            (let [suffix (mapping-key mk)
                  expansion (str p mv)
                  applied (try
                            (decode rules widths expansion)
                            (catch clojure.lang.ExceptionInfo e
                              (log/warn (ex-message e))
                              nil))]
              (when applied
                [(str p suffix) (apply str applied)]))))))

(defn- validate-fields [step fields]
  (doseq [[field pred description] fields
          :let [value (get step field)]
          :when (and (some? value) (not (pred value)))]
    (throw (ex-info (format "%s must be %s" (name field) description)
                    {:field field}))))

(defn generate-1 [rules step]
  (when-not (map? step)
    (throw (ex-info "Expected a rule mapping" {})))
  (merge
   rules
   (case (:type step)
     "matrix-rule" (do
                     (validate-fields step [[:base sequential? "a sequence"]
                                            [:matrix map? "a mapping"]])
                     (handler-matrix-rule step))
     "postfix-rule" (do
                      (validate-fields step [[:postfix map? "a mapping"]
                                             [:matrix map? "a mapping"]])
                      (handler-postfix-rule step))
     "raw-rule" (do
                  (validate-fields step [[:matrix map? "a mapping"]])
                  (handler-raw-rule step))
     "dependent-macro-rule" (do
                              (validate-fields step [[:pre sequential? "a sequence"]
                                                     [:macro map? "a mapping"]])
                              (handler-dependent-macro-rule rules step))
     (throw (ex-info (format "Unknown rule type: %s" (pr-str (:type step)))
                     {:type (:type step)})))))

(defn generate
  "Apply rules in order, starting with an optional mapping table.
  Later rules replace earlier values for the same key."
  ([steps]
   (generate {} steps))
  ([rules steps]
   (when-not (or (nil? steps) (sequential? steps))
     (throw (ex-info "Expected a YAML sequence of rules" {})))
   (reduce (fn [table [index step]]
             (try
               (generate-1 table step)
               (catch clojure.lang.ExceptionInfo e
                 (throw (ex-info (format "Rule %d: %s" index (ex-message e))
                                 (assoc (ex-data e) :rule-index index)
                                 e)))))
           (or rules {})
           (map-indexed (fn [index step] [(inc index) step]) steps))))

(defn- read-steps [reader]
  (let [steps (yaml/parse-stream reader :keywords false)]
    ;; Only field names become keywords. Nested mapping keys are literal input
    ;; sequences; keywordizing a key like a/b could discard the a/ part.
    (if (sequential? steps)
      (map (fn [step]
             (if (map? step)
               (update-keys step #(if (string? %) (keyword %) %))
               step))
           steps)
      steps)))

(defn- generate-source [rules source]
  (try
    (if (= "-" source)
      (generate rules (read-steps *in*))
      (with-open [reader (io/reader source :encoding "UTF-8")]
        (generate rules (read-steps reader))))
    (catch Exception e
      (throw (ex-info (format "%s: %s" (if (= "-" source) "stdin" source) (ex-message e))
                      (assoc (ex-data e) :source source)
                      e)))))

(def ^:private usage
  "Usage: azikgen YAML-FILE [YAML-FILE ...]\nUse - to read one rule set from standard input.")

(defn -main
  "Generate a sorted JSON mapping table from YAML files or standard input."
  [& args]
  (cond
    (#{["--help"] ["-h"]} (vec args)) (println usage)
    (empty? args) (throw (ex-info (str "No YAML input provided.\n" usage) {}))
    (< 1 (count (filter #{"-"} args))) (throw (ex-info "Standard input may only be specified once" {}))
    :else (->> args
               (reduce generate-source {})
               (into (sorted-map))
               json/json-str
               println)))
