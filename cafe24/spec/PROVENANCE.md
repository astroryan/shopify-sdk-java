# Provenance of the Cafe24 specification files

| File | API | Operations |
| - | - | - |
| `admin-2026-09-01.json` | Admin API, base `https://{mall_id}.cafe24api.com/api/v2/admin` | 533 |
| `front-2026-09-01.json` | Front API, base `https://{mall_id}.cafe24api.com/api/v2` | 18 |
| `customer-2026-09-01.json` | Customer API (OIDC), base `https://{mall_id}.cafe24api.com/api/v2` | 6 |

`extract-report.md` has the counts, the SHA-256 of each file and the pages that failed (none).

## Source

- Cafe24 publishes no specification file. The files are assembled from Cafe24's public API reference,
  `https://apidocs.cafe24.com/en/docs/` (English, the unversioned "latest" tree, which is API version
  **2026-09-01**; the previous version is under `/en/docs/2026-06-01/` and was not read).
- Page list: `https://apidocs.cafe24.com/en/sitemap.xml`, the URLs `/en/docs/admin/{slug}` (534),
  `/en/docs/front/{slug}` (19) and `/en/docs/oidc/{slug}` (7). One page of each group is the
  introduction and holds no operation.
- Read on **2026-12-09**, once: 551 sequential requests with a pause of 0.5 s (the sitemap, one page,
  the site's two script bundles `runtime~main.67e2b0da.js` and `main.2a7d2593.js`, and one script chunk
  per endpoint page). No request failed.
- The terms of the reference site and of the API were not read. The owner decided to collect and store
  the description anyway (`claudedocs/22-owner-decisions.md`, decision 1).

## How a file is made

Every endpoint page is a Docusaurus page of the plugin `docusaurus-openapi-docs`. Its script chunk has the
front matter field `api`: base64 of a zlib-deflated JSON document that is one complete OpenAPI operation
(`operationId`, `tags`, `parameters`, `requestBody`, `responses` with schemas and one example each,
`security`, and Cafe24's `x-` extensions). The static HTML of a page names only the two bundles, so the
chunk of a page is found through them: the main bundle maps each route to a chunk name, the runtime bundle
maps chunk names to the content hash in the file name.

`tools/extract.py` decodes each operation and writes it under `paths[path][method]` of one OpenAPI 3
document per API, with keys sorted. Nothing in an operation is changed. Left out, because it is not part
of an OpenAPI operation or repeats it: `method`, `path`, `servers` and `securitySchemes` (moved to the
document), `info`, `extensions` (a copy of the `x-` values), `x-codeSamples` (one cURL sample),
`jsonRequestBodyExample` (generated from the schema; the real example stays in `requestBody`), and
`postman`, whose `name` is kept as the operation's `summary` because the page title is nowhere else.

The files are the documentation as it is, defects included. The repairs are in `Cafe24Rules` in
`../build.gradle` and run at build time; the result is `build/openapi/<client>/normalised.json`.

## Rebuild

```
python3 -I cafe24/spec/tools/extract.py --cache <a directory outside the repository>
```

It needs Python 3 and the network, and nothing else. A rerun with the same cache directory sends no
request and writes the same bytes. `--offline` fails instead of fetching; `--limit N` is a trial run.
The script stops at the first HTTP error. The Gradle build never runs it.

For a new API version: change `VERSION` in the script (and the page paths if the version is no longer the
unversioned tree), rebuild, rename the files, and change the file and package names in `../build.gradle`
and `Cafe24Authorizer.API_VERSION`. Compile errors then show every break.

## Contract fixtures

```
python3 -I cafe24/spec/tools/contract_fixtures.py
```

writes `../src/test/resources/contract/<scenario>/` (the requests the adapter is expected to send, the
responses the mock mall gives, and `source.txt`) from the examples in `admin-2026-09-01.json`. It needs no
network. Each response is the reference's example of the operation with the changes its `source.txt`
names; no response was recorded from a mall. After a rebuild of the specification, run it again and read
the diff: a changed example changes a fixture.

## Known limits of the source

- The published reference is a filtered view: the changelog names operations without a page
  (`POST /admin/orders`, `GET /admin/items`, `GET /admin/items/count`). They are not in the files; add them
  through an `overrides` file once a mall confirms them.
- Declared types and examples disagree in about a thousand places (see `Cafe24Rules`).
- The Front operations declare OAuth scopes; the API is called with the Front API key.
