# CI execution time

## Cache Maven dependencies

The sole job in `.github/workflows/ci.yml` runs `clojure -M:test` without a dependency cache. Set `cache: maven` and `cache-dependency-path: deps.edn` under the existing setup-java action to reuse ~/.m2/repository across runs with matching dependencies. Confirm the net saving on cache hits before adoption.

The local Cloud VM measured **1.728354 seconds** of avoidable jar retrieval work in one cold/warm pair. The 30 jars on the resolved test classpath total 7,718,239 bytes. Eight concurrent workers fetched missing files with curl from Maven Central and Clojars and checked each download against deps-lock.json. The empty directory took 1.732707 s. Checking file presence and size in the populated directory took 0.004353 s. This isolates downloads and verification. It excludes POM resolution, cache transfer, JVM startup, tests and runner queue time. Actual Actions savings remain unmeasured and cache overhead could erase this gain.

## Workflow checks

The workflow cancels superseded runs by ref and limits the test job to 15 minutes. All three actions use release tags. There is one test invocation, no duplicate build, source-built tooling, Nix or Cargo work, or forced single-job setting. No workflow or lockfile changes.
