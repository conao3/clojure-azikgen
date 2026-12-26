# Stage 1 audit

Base `15c04ed4b98036464960d79c6a805425c7462d38`. All source, development and test files and both fixtures reviewed in full. Two reproducible validation issues await independent review. No deletion candidates.

## Review coverage

No findings in these categories

- Tests that cannot fail
- Redundant wrappers
- Comments repeating code
- Dead legacy paths
- Duplicated logic
- Slow fixed sleeps

All nine tests exercise observable results, exceptions or reader state. The two CLI output checks at lines 137-138 cover parsed values and byte ordering separately. The decoder and YAML comments explain invariants. The handlers implement distinct transformations. No sleep calls occur in the suite.

## CLI reproductions

Run each YAML line separately through `clojure -M -m azikgen.core -` on standard input. Each example also runs through the same entry point with a bound input reader.

### F1 Non-string outputs reach the JSON table

`src/azikgen/core.clj` lines 58, 69-70, 168-172. The README specifies kana strings. Raw values and non-null matrix cells pass through unchanged. A false value also fails the token truth check at line 29 when used by a macro. Check output types while preserving null matrix gaps.

| YAML input | Observed stdout |
| --- | --- |
| `- {type: raw-rule, matrix: {a: false}}` | `{"a":false}` |
| `- {type: matrix-rule, base: [a], matrix: {k: [123]}}` | `{"ka":123}` |

### F2 Empty prefix lists bypass macro value validation

`src/azikgen/core.clj` lines 72-76, 110-113. The README requires string macro values. The nested loop validates each value only when a prefix exists. Validate values independently of the prefix count.

| YAML input | Observed stdout |
| --- | --- |
| `- {type: dependent-macro-rule, pre: [], macro: {z: 123}}` | `{}` |
