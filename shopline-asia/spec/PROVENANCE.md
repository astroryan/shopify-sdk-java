# Provenance of the SHOPLINE Asia specification files

SHOPLINE Asia (stores at `*.shoplineapp.com`) publishes no OpenAPI file. Its reference site embeds one
OpenAPI 3.0.0 fragment in every reference page. The two files here are those fragments, joined by a script.
The owner decided on 2026-12-09 to collect them from the public documentation and to store them in the
repository as the generation source (`claudedocs/22-owner-decisions.md`, decision 1; the platform's terms
were not read).

| | |
| - | - |
| Source index | https://open-api.docs.shoplineapp.com/llms.txt |
| Source pages | `https://open-api.docs.shoplineapp.com/reference/<slug>.md` for each of the 335 reference links of the index; the slug of each operation is its `x-shopline-page` in the files |
| Taken on | 2026-12-09 |
| How | `tools/collect.py`: 336 requests (the index and 335 pages), one at a time with a pause of 0.7 s, every answer HTTP 200 |
| Platform version | The API has no versions (`/v1` only). Documentation build `2.353.5` (`info.version` of every Open API fragment). The pages were last updated between 2026-01-28 and 2026-12-03 |
| `openapi.json` | The index section "API Reference: SHOPLINE Open API": 319 pages, 319 operations, 179 named schemas. Server `https://open.shopline.io/v1` |
| `storefront.json` | The index section "API Reference: SHOPLINE Storefront API": 16 pages, 15 operations. 7 are on `https://{handle}.shoplineapp.com/storefront-api/v1`; 8 (storefront tokens and storefront OAuth applications) are on `https://open.shopline.io/v1` and carry their own `servers`. The sixteenth page (`carts-1`) is an overview without a definition |
| Checksums | SHA-256 of both files, in `assemble-report.md` |
| Changed by hand | Nothing. Corrections are in `../build.gradle` (`ShoplineAsiaRules`), the two `*operation-ids.json` and `overrides.json`, and are applied when the clients are generated |

## Files

| File | Written by | What it is |
| - | - | - |
| `openapi.json`, `storefront.json` | `tools/assemble.py` | The union of the fragments: `paths` sorted by path, `components` sorted by name, everything else as the pages have it. Each operation has `x-shopline-page`. |
| `assemble-report.md` | `tools/assemble.py` | Pages read, fragments parsed, fragments not usable, conflicts, operations per tag, checksums |
| `operation-ids.json`, `storefront-operation-ids.json` | by hand | The name of every operation (the fragments have no `operationId`) |
| `overrides.json` | by hand | A JSON merge patch on the normalised Open API document |
| `tools/collect.py`, `tools/assemble.py` | by hand | The rebuild scripts (Python 3, standard library only) |
| `tools/javascript_numbers.py` | by hand | Not part of the specification: writes `../src/test/resources/webhook/javascript-numbers.tsv`, what a JavaScript engine (`node` on the PATH) writes for 2,588 binary64 numbers. The webhook signature is over the text a JavaScript receiver computes, and `ShoplineAsiaCanonicalJsonTest` compares the SDK's number text with this file. Written on 2026-12-10 with node v25.2.1 (V8 14.1.146.11); no network |

## Rebuilding

A build never uses the network: it reads the committed files. To take the documentation again:

```sh
# 1. Collect the pages into an empty directory outside the repository (about 6 minutes; uses the network).
python3 -I shopline-asia/spec/tools/collect.py /tmp/shopline-asia-pages
# 2. Assemble (no network). It prints the differences to the committed files and rewrites them.
python3 -I shopline-asia/spec/tools/assemble.py /tmp/shopline-asia-pages
# 3. Review `git diff shopline-asia/spec`, name new operations in operation-ids.json, update this file
#    (date, documentation build, counts), then build.
./gradlew :shopline-asia:build
```

- `collect.py` keeps what it has fetched: a second run on the same directory makes no request. It stops at
  the first answer that is not HTTP 200. For a fresh copy use an empty directory.
- `assemble.py` on unchanged pages writes the same bytes (checked on 2026-12-09: a second run printed "no
  difference to the file that was there" for both files and `git status` stayed clean).
- Two fragments that define the same operation or the same component differently are a conflict:
  `assemble.py` lists them in `assemble-report.md`, writes no specification file and exits with status 1. On
  2026-12-09 there was none: every schema name (`Order`, `Money`, `Product` …) has one definition in all the
  pages that use it.
- An operation that is new in the documentation has no name yet, and one that left it still has one: the
  build then fails and lists them, so that `operation-ids.json` is corrected by a person.
- Because the API has no versions, a re-crawl is the only way to see a change. Breaking changes are announced
  on https://open-api.docs.shoplineapp.com/docs/coming-soon with a date; that page is not part of the files.
