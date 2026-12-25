<p align="center"><img src="docs/assets/banner.png" alt="azikgen: Generate Japanese input mapping tables from simple YAML rules" width="880"></p>

<p align="center"><strong>Generate Japanese input mapping tables from simple YAML rules</strong></p>

<p align="center"><a href="LICENSE"><img src="https://img.shields.io/github/license/conao3/clojure-azikgen" alt="License"></a> <a href="https://github.com/conao3/clojure-azikgen/stargazers"><img src="https://img.shields.io/github/stars/conao3/clojure-azikgen?style=flat" alt="GitHub stars"></a></p>

<p align="center"><a href="#installation">Installation</a> | <a href="#usage">Usage</a> | <a href="#rule-types">Rule Types</a> | <a href="#license">License</a></p>

<h1>azikgen</h1>

A Clojure tool for generating Japanese input method mapping tables from declarative YAML configurations.

## Overview

azikgen generates romaji-to-kana conversion tables from rule-based YAML definitions. It supports multiple rule types that can be combined to create complex input mappings such as AZIK, an optimized Japanese keyboard input method.

## Requirements

- Java 11 or later
- Clojure CLI (clj)

## Installation

Clone the repository:

```sh
git clone https://github.com/conao3/clojure-azikgen.git
cd clojure-azikgen
```

## Usage

Generate a mapping table from a YAML configuration file:

```sh
clj -M -m azikgen.core sample/azik.yml
```

The output is a JSON object mapping input sequences to kana strings, sorted by input sequence:

```json
{
  "a": "あ",
  "ka": "か",
  "kp": "こう",
  "sya": "しゃ"
}
```

Pass multiple files to layer rules without editing the base file:

```sh
clj -M -m azikgen.core sample/azik.yml personal.yml
```

Files and rules are applied in the order given. If two rules produce the same input
sequence, the later rule wins. A dependent macro can use mappings from earlier
rules in the same file or from earlier files.

Use `-` once to read a rule set from standard input, either by itself or as one
of several inputs:

```sh
clj -M -m azikgen.core sample/azik.yml - < personal.yml
```

Each input is a YAML sequence of rules. An empty input adds no mappings.
Run `clj -M -m azikgen.core --help` for a usage summary.

## Rule Types

azikgen supports four rule types. Input sequences in `base`, `pre`, and
`macro` values must be strings, so quote entries that YAML would otherwise read
as a number, boolean, or null, such as `"no"`.

### matrix-rule

Defines a base vowel matrix combined with consonant prefixes. Each row must
have one entry for each item in `base`. Use `null` to skip an entry:

```yaml
- type: matrix-rule
  base: [a, i, u, e, o]
  matrix:
    k: [か, き, く, け, こ]
    s: [さ, し, す, せ, そ]
    y: [や, null, ゆ, null, よ]
```

### postfix-rule

Applies postfix characters to consonant combinations:

```yaml
- type: postfix-rule
  postfix:
    a: ゃ
    u: ゅ
    o: ょ
  matrix:
    ky: き
    sy: し
```

### raw-rule

Defines explicit key-value mappings. Quote keys that YAML would otherwise
read as a number, boolean, or null:

```yaml
- type: raw-rule
  matrix:
    fu: ふ
    nn: ん
```

### dependent-macro-rule

Creates mappings that depend on previously defined rules. For each prefix in
`pre`, the generator appends each macro value and decodes the result using
earlier mappings. It prefers the shortest matching prefix that allows the
entire input to be decoded; if no combination works, that expansion is
skipped:

```yaml
- type: dependent-macro-rule
  macro:
    n: ann
    j: unn
  pre: [k, s, t, n, h]
```

## Sample Configurations

The `sample/` directory contains example configurations:

- `azik.yml` - Full AZIK input method mappings
- `roma.yml` - Standard romaji input mappings

## Running Tests

```sh
clj -M:test
```

## License

This project is open source.
