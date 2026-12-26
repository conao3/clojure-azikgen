(ns azikgen.core-test
  (:require
   [azikgen.core :as sut]
   [clojure.data.json :as json]
   [clojure.test :as t]))

(t/deftest generate-test
  (t/testing "Empty rule sets leave the initial table unchanged"
    (t/is (= {} (sut/generate nil)))
    (t/is (= {"a" "あ"} (sut/generate {"a" "あ"} []))))
  (t/testing "Later rules replace entries; macros can read the initial table"
    (t/is (= {"ka" "カ", "kz" "カん", "nn" "ん"}
             (sut/generate
              {"ka" "か", "nn" "ん"}
              [{:type "raw-rule" :matrix {:ka "カ"}}
               {:type "dependent-macro-rule" :macro {:z "ann"} :pre ["k"]}]))))
  (t/testing "Bad documents and steps have useful diagnostics"
    (t/is (thrown-with-msg? clojure.lang.ExceptionInfo #"Expected a YAML sequence"
                            (sut/generate {:type "raw-rule"})))
    (t/is (thrown-with-msg? clojure.lang.ExceptionInfo #"Rule 1: Expected a rule mapping"
                            (sut/generate [nil])))
    (t/is (thrown-with-msg? clojure.lang.ExceptionInfo #"Rule 2: Unknown rule type: \"not-a-rule\""
                            (sut/generate [{:type "raw-rule"} {:type "not-a-rule"}])))
    (t/is (thrown-with-msg? clojure.lang.ExceptionInfo #"Rule 1: matrix must be a mapping"
                            (sut/generate [{:type "raw-rule" :matrix ["x"]}])))
    (t/is (thrown-with-msg? clojure.lang.ExceptionInfo #"Rule 1: pre must be a sequence"
                            (sut/generate [{:type "dependent-macro-rule" :pre "k"}])))))

(t/deftest handler-matrix-rule-test
  (t/is (= {} (sut/handler-matrix-rule nil)))

  (t/is (= {"a" "あ"
            "i" "い"
            "u" "う"
            "e" "え"
            "o" "お"
            "ka" "か"
            "ki" "き"
            "ku" "く"
            "ke" "け"
            "ko" "こ"}
           (sut/handler-matrix-rule
            {:type "matrix-rule"
             :base ["a" "i" "u" "e" "o"]
             :matrix {"" ["あ" "い" "う" "え" "お"]
                      "k" ["か" "き" "く" "け" "こ"]}})))
  (t/is (= {"ya" "や" "yu" "ゆ"}
           (sut/handler-matrix-rule {:base ["a" "i" "u"]
                                     :matrix {:y ["や" nil "ゆ"]}})))
  (doseq [row [["か"] ["か" "き" "く"] "かき"]]
    (t/is (thrown-with-msg? clojure.lang.ExceptionInfo #"Matrix row \"k\" must have 2 entries"
                            (sut/handler-matrix-rule {:base ["a" "i"] :matrix {:k row}})))))

(t/deftest handler-postfix-rule-test
  (t/is (= {} (sut/handler-postfix-rule nil)))

  (t/is (= {"kya" "きゃ"
            "kyi" "きぃ"
            "kyu" "きゅ"
            "kye" "きぇ"
            "kyo" "きょ"
            "sya" "しゃ"
            "syi" "しぃ"
            "syu" "しゅ"
            "sye" "しぇ"
            "syo" "しょ"}
           (sut/handler-postfix-rule
            {:type "postfix-rule"
             :postfix {:a "ゃ" :i "ぃ" :e "ぇ" :u "ゅ" :o "ょ"}
             :matrix {:ky "き" :sy "し"}}))))

(t/deftest handler-raw-rule-test
  (t/is (= {} (sut/handler-raw-rule nil)))

  (t/is (= {"fu" "ふ"}
           (sut/handler-raw-rule {:type "raw-rule"
                                  :matrix {:fu "ふ"}}))))

(t/deftest handler-dependent-macro-rule-test
  (t/is (= {} (sut/handler-dependent-macro-rule nil nil)))
  (t/is (= {} (sut/handler-dependent-macro-rule {} {:pre [] :macro {:z "a"}})))
  (t/testing "Later macros can use a new key width introduced by an earlier step"
    (t/is (= "A" (get (sut/generate {"a" "A"}
                                    [{:type "dependent-macro-rule" :pre ["a"] :macro {:b ""}}
                                     {:type "dependent-macro-rule" :pre ["a"] :macro {:c "b"}}])
                      "ac"))))

  (t/is (= {"kz" "かん"
            "kn" "かん"
            "kk" "きん"
            "kj" "くん"
            "kd" "けん"
            "kl" "こん"
            "sz" "さん"
            "sn" "さん"
            "sk" "しん"
            "sj" "すん"
            "sd" "せん"
            "sl" "そん"}
           (sut/handler-dependent-macro-rule
            {"ka" "か"
             "ki" "き"
             "ku" "く"
             "ke" "け"
             "ko" "こ"
             "sa" "さ"
             "si" "し"
             "su" "す"
             "se" "せ"
             "so" "そ"
             "nn" "ん"}
            {:type "dependent-macro-rule"
             :macro {:z "ann" :n "ann" :k "inn" :j "unn" :d "enn" :l "onn"}
             :pre ["k", "s"]}))))

(t/deftest apply-rule-test
  (let [rules {"a" "あ"
               "i" "い"
               "ka" "か"}]
    (t/is (= ["あ"]
             (sut/apply-rule rules "a")))

    (t/is (= ["か" "い"]
             (sut/apply-rule rules "kai")))

    (t/is (nil? (sut/apply-rule rules "")))
    (t/is (thrown-with-msg? clojure.lang.ExceptionInfo #"Cannot interpret o"
                            (sut/apply-rule rules "o"))))
  (t/testing "Use the shortest prefix only if the remainder can be decoded"
    (t/is (= ["あ" "び"] (sut/apply-rule {"a" "あ", "bi" "び", "abi" "長"} "abi")))
    (t/is (= ["長"] (sut/apply-rule {"a" "あ", "abi" "長"} "abi")))
    (t/is (= ["長い"] (sut/apply-rule {"long-key" "長い"} "long-key"))))
  (t/testing "Long expansions are stack-safe and empty rule keys cannot loop"
    (t/is (= 10000 (count (sut/apply-rule {"" "ignored", "a" "あ"} (apply str (repeat 10000 "a"))))))
    (t/is (thrown-with-msg? clojure.lang.ExceptionInfo #"Cannot interpret b"
                            (sut/apply-rule {"" "ignored"} "b")))))

(t/deftest cli-test
  (t/testing "Single-file output stays sorted and preserves literal YAML mapping keys"
    (let [output (with-out-str (sut/-main "test/fixtures/base.yml"))
          expected (sorted-map "12" "じゅうに", "a" "あ", "ab" "あぶ", "ba" "ば",
                               "x/y" "や", "z" "ず")]
      (t/is (= expected (json/read-str output)))
      (t/is (= (str (json/json-str expected) "\n") output))))
  (t/testing "A later source can expand macros using earlier sources and override them"
    (let [overlay (str "- type: dependent-macro-rule\n"
                       "  pre: [a]\n"
                       "  macro: {k: b}\n"
                       "- type: raw-rule\n"
                       "  matrix: {z: ぜ}\n")
          base "test/fixtures/base.yml"]
      (t/is (= {"12" "じゅうに", "a" "あ", "ab" "あぶ", "ak" "あぶ", "ba" "ば",
                "x/y" "や", "z" "ぜ"}
               (json/read-str (with-in-str overlay (with-out-str (sut/-main base "-"))))))
      (t/is (= "ず" (get (json/read-str
                           (with-in-str "- type: raw-rule\n  matrix: {z: ぜ}\n"
                             (with-out-str (sut/-main "-" base))))
                         "z")))))
  (t/testing "Empty standard input prints an empty table without closing the reader"
    (let [closed? (atom false)
          reader (proxy [java.io.StringReader] [""] (close [] (reset! closed? true)))]
      (t/is (= "{}\n" (binding [*in* reader] (with-out-str (sut/-main "-")))))
      (t/is (not @closed?))))
  (t/testing "Invalid invocations and inputs report what went wrong"
    (t/is (re-find #"Usage: azikgen" (with-out-str (sut/-main "--help"))))
    (t/is (thrown-with-msg? clojure.lang.ExceptionInfo #"No YAML input"
                            (sut/-main)))
    (t/is (thrown-with-msg? clojure.lang.ExceptionInfo #"only be specified once"
                            (sut/-main "-" "-")))
    (t/is (thrown-with-msg? clojure.lang.ExceptionInfo #"test/fixtures/missing.yml:"
                            (sut/-main "test/fixtures/missing.yml")))
    (t/is (thrown-with-msg? clojure.lang.ExceptionInfo #"test/fixtures/invalid.yml: Rule 2: Matrix row"
                            (sut/-main "test/fixtures/invalid.yml")))
    (t/is (thrown-with-msg? clojure.lang.ExceptionInfo #"(?s)^stdin:.*"
                            (with-in-str "- {broken: [" (sut/-main "-"))))))

(t/deftest output-string-test
  (doseq [rule ["{type: raw-rule, matrix: {a: false}}"
                "{type: raw-rule, matrix: {a: null}}"
                "{type: matrix-rule, base: [a], matrix: {k: [123]}}"]]
    (t/is (thrown-with-msg? clojure.lang.ExceptionInfo #"stdin: Rule 1: Output values must be strings"
                            (with-in-str (str "- " rule) (with-out-str (sut/-main "-"))))))
  (t/is (= {"x/y" "false" "ka" "123"}
           (json/read-str
            (with-in-str (str "- {type: raw-rule, matrix: {x/y: 'false'}}\n"
                              "- {type: matrix-rule, base: [a, i], matrix: {k: ['123', null]}}\n")
              (with-out-str (sut/-main "-")))))))

(t/deftest input-sequence-scalar-test
  (t/testing "YAML booleans, numbers and nulls are rejected as input sequences"
    (doseq [scalar ["no" "010" "null"]
            rule ["{type: matrix-rule, base: [%s], matrix: {k: [か]}}"
                  "{type: dependent-macro-rule, pre: [%s], macro: {z: ann}}"
                  "{type: dependent-macro-rule, pre: [], macro: {z: %s}}"
                  "{type: dependent-macro-rule, pre: [k], macro: {z: %s}}"]]
      (t/is (thrown-with-msg? clojure.lang.ExceptionInfo #"Rule 1: Input sequences must be strings"
                              (with-in-str (str "- " (format rule scalar))
                                (with-out-str (sut/-main "-")))))))
  (t/testing "Quoted scalars are literal input sequences"
    (t/is (= {"no" "の", "ka" "か", "kno" "かの"}
             (json/read-str
              (with-in-str (str "- {type: raw-rule, matrix: {\"no\": の}}\n"
                                "- {type: matrix-rule, base: [a], matrix: {k: [か]}}\n"
                                "- {type: dependent-macro-rule, pre: [k], macro: {\"no\": \"ano\"}}\n")
                (with-out-str (sut/-main "-"))))))))

(t/deftest azik-sample-test
  (let [table (json/read-str (with-out-str (sut/-main "sample/azik.yml")))]
    (t/is (= {"q" "ん"
              "xi" "し", "xk" "しん", "xe" "しぇ"
              "ci" "ち", "ck" "ちん", "ce" "ちぇ"
              "nz" "なん", "zc" "ざ", "zv" "ざい", "zx" "ぜい"}
             (select-keys table ["q" "xi" "xk" "xe" "ci" "ck" "ce" "nz" "zc" "zv" "zx"])))))
