# Provenance of the Shopify schema files

| File | API | Source | Taken | Types | Size | SHA-256 |
| - | - | - | - | - | - | - |
| `admin-2026-10.json` | Admin GraphQL API, version `2026-10` | `POST https://shopify.dev/admin-graphql-direct-proxy/2026-10` | 2026-12-09 | 3,708 (7 directives) | 7,515,341 bytes | `1598b9e1b393a95cf68e11da379c3e5b1df93c38030be684b40f492d627981a0` |
| `storefront-2026-10.json` | Storefront API, version `2026-10` | `POST https://shopify.dev/storefront-graphql-direct-proxy/2026-10` | 2026-12-09 | 421 (8 directives) | 825,077 bytes | `5cb01464f3a88bc720abfa041a17d3a801df38332bce88d4380a04e821e80c3c` |

## How they were obtained

One GraphQL introspection query per API, sent without credentials to the proxy endpoints that the API explorers
of shopify.dev use. The query asks for descriptions, deprecated fields, arguments, input fields and enum values
with their reasons, `isOneOf`, `specifiedByURL` and the directive list. Each file is the `__schema` object as the
endpoint returned it, written with one type per line so that a schema update shows as changed lines; no type,
field or description was changed. No store was involved, and the endpoints are not documented by Shopify: whether
they describe exactly what a store's `/admin/api/2026-10/graphql.json` serves has not been checked against a store.

## Rebuilding

```
python3 -I shopify/spec/tools/fetch_schema.py [--version 2026-10] [--cache DIR]
```

It sends two requests, five seconds apart, and stops at the first HTTP or GraphQL error. A new API version is
`--version 2027-01` plus the new file names and package names in `shopify/build.gradle`. Only this script uses
the network; `./gradlew build` reads the stored files.
