# Stage 2 independent disproof

Reviewed `f58b3ec91f957b64b2c7ee1f1ad985563fc61a5d`. Static review of pinned files and independent calculation from recorded timing pairs. No JVM rerun.

Three items survived. Two are validation bugs from audit.json and one is a measured handler optimization from 10wh.md. The CI claim was disproved as a demonstrated win. No vetoes.

## F1 (survived) Non-string outputs reach the JSON table

src/azikgen/core.clj:58,69-70,168-172

README Usage promises string values. Quoting keys does nothing to protect values. update-keys leaves raw false intact. A matrix cell of 123 passes some?, which excludes only nil. Neither merge nor sorted-map converts either value before JSON serialization. The decoder also treats false as a missing token at line 29.

Preserve null matrix gaps, quoted strings, literal keys and initial tables. Keep nil handler calls valid.

## F2 (survived) Empty prefixes bypass macro value checks

src/azikgen/core.clj:72-84,110-113

An empty product correctly generates no entries, but README Rule Types requires string macro values unconditionally. generate-1 checks only container types. With pre [] the loop never calls input-sequence on 123. With pre ["k"] the same value throws before the decode catch. input-sequence-scalar-test exercises only the latter path.

Check supplied values even with zero prefixes. Preserve empty results for valid empty steps, rule and source diagnostics, and skipping of undecodable strings.

## P1 (survived) Reuse key widths within one dependent macro step

.theo-slop/10wh.md and src/azikgen/core.clj:15-31,72-84

All 64 x 8 expansions see the same 4097 keys. Preparing widths once avoids 511 scans. At each offset the remaining length is at most the original length, so sorted positive string-key widths with the existing take-while yield identical candidates. The benchmark includes preparation and checks 512 outputs for equality. Recomputing all 12 paired ratios gives a 112.26x geometric mean, 84.30x lower 95% endpoint and 55.21x minimum.

Stress workload only. Fixed AB order and one JVM limit generalization. Keep apply-rule [rules inpt] public, preserve empty input, shortest viable match and errors, and never share widths across steps or files.

## CI1 (disproved) Maven cache as a demonstrated CI win

.theo-slop/ci-wins.md and .github/workflows/ci.yml

The single test job lacks a cache, but the 1.728354 s delta compares downloads with local file checks. It omits cache restore and save, and the ten warm JVM process timings in baseline.json lack a matched cold Actions job. No net CI speedup is established.

Leave workflow and lock files unchanged.

## Compatibility

Keep all eight public vars and both generate arities in api-surface.before.txt. The tests call handlers directly. The CLI and Nix entry point rely on azikgen.core, and cli-test layers earlier files into later macro expansions. Both sample tables use null gaps. The matrix and decoder tests cover gaps, fallback, empty keys and long input. No public removal or signature change is justified.

No sleeps or cancellation victims in the tests. Leave the 15-minute job timeout and superseded-run cancellation unchanged.
