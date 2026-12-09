# Provenance of the SHOPLINE global schema files

Taken on 2026-12-09 for API version `v20260901`. The owner decided to store the platform's published API
descriptions in the repository as the generation source (`claudedocs/22-owner-decisions.md`, decision 1); the
platform's terms were not read.

| File | What it is | Source URL | MD5 of the gzip file (the registry's tag) | SHA-256 of the stored file | Bytes |
| - | - | - | - | - | - |
| `openapi-v20260901.json` | Admin REST, OpenAPI 3.0.0, 321 paths, 446 operations | `https://s2cdn.myshopline.com/openapi/docs/prod/ec20/mcp/@shoplineos/shopline-developer-mcp/openapi-v20260901.json.gz` | `4f966b505b14eb6bfc3e6c589bbb4348` | `0ea960700392cc8197c0518c7c191740f3ccd0e617efac7a548a3a116b40c7d1` | 4,813,887 |
| `storefront-v20260901.json` | Storefront GraphQL, introspection result (`data.__schema`) | `https://s2cdn.myshopline.com/openapi/docs/prod/ec20/mcp/@shoplineos/shopline-developer-mcp/storefront-v20260901.json.gz` | `5844f78c82fafaa9726753eac6e2fb7f` | `9a5b249edc55554b3456de1fd734cce8160c839f63d5b0867c0632205dcf8423` | 363,933 |
| `sources.json` | The same facts, written by the script | — | — | — | — |

Both files are stored exactly as published (the gzip file unpacked, no byte changed). Every repair is a rule in
`../build.gradle` (`ShoplineGlobalRules`) and is applied when the build normalises the file.

## How they were obtained

SHOPLINE's developer MCP package (`@shoplineos/shopline-developer-mcp`, documented at
`https://developer.shopline.com/docs/apps/development-tool/shopline-developer-mcp`) reads the registry

    https://dev-mcp.myshopline.com/dev/resources.json?agent=@shoplineos/shopline-developer-mcp

which has, for `openapi` and `storefront`, a `latest` version (`v20260901` for both on 2026-12-09), a `url` per
version and a `tag` per version. The tag is the MD5 of the gzip file; the script checks it. The registry lists
eight versions, `v20250301` to `v20270301`. It has no Admin GraphQL entry: that API has no published schema.
The URLs are not documented as a public contract (`claudedocs/11-research-shopline.md`, section 12, item 3).

The storefront tag is the same for `v20260301`, `v20260601`, `v20260901`, `v20261201` and `v20270301`: SHOPLINE
serves one Storefront schema for those five versions.

## How to rebuild

    python3 -I shopline-global/spec/tools/fetch_specs.py <cache-directory> [version]

Three requests (the registry and the two files), one after the other with a pause; each response is kept in the
cache directory, so a second run uses no network. The script stops at a response that is not 200 and at an MD5
that is not the registry's tag. A build never runs it and never uses the network.

A rebuild that changes `openapi-v20260901.json` means SHOPLINE republished the version: read the diff of
`build/openapi/admin/normalised.json` before committing. For another version, pass it as the second argument and
change the file name, the package name and `ShoplineGlobal.API_VERSION` together.

## What the OpenAPI file lacks, and where it is repaired

| Defect (measured in the stored file) | Repaired by |
| - | - |
| No `components.schemas`: all 3,843 object schemas are inline | common rule (schemas are moved and identical ones merged: 1,020 remain) |
| `Authorization` and `Content-Type` declared as header parameters of all 446 operations | common rule |
| `servers` on every operation, no top-level one; 444 are `/admin/openapi/v20260901`, 2 (tag "Payments APP API") are `/payments_apps/openapi/v20260901` | `ShoplineGlobalRules`: the server's path is put in front of the operation's path |
| 3 operations name a path parameter differently from the variable in the path: `DELETE /orders/{id}.json` (`order_id`), `GET` and `DELETE /customers/{customer_id}/addresses/{address_id}.json` (`id`) | `ShoplineGlobalRules`: the parameter takes the name in the path |
| 1 query parameter without a schema: `sorts` of `GET /orders/abandoned_orders.json` | `ShoplineGlobalRules`: typed `string` |
| `"type": "map"` on 22 properties | `ShoplineGlobalRules`: an object with free keys |
| `"format": "float64"` and `"float32"` on 155 numbers | `ShoplineGlobalRules`: the format is removed |
| The same 401 and 429 body on every operation, without a name | `ShoplineGlobalRules`: named `ErrorResponse` |
| `required` on few schemas and not trustworthy | common rule (kept on requests as documentation only) |
| Empty `info.title`; 65 tags; no enum, no `oneOf`, no date format anywhere: dates, IDs and money are plain strings | not repaired; generated fields are `String` |

## What the Storefront file lacks

The file is the generation source of the Storefront client (`graphQlClients.storefront` in `../build.gradle`:
239 object types, 1 interface, 3 unions, 56 enums, 46 input types, 13 scalars; 61 queries and 52 mutations).
Nothing in it is repaired; two gaps matter to whoever reads it with another tool:

| Gap (measured in the stored file) | Effect |
| - | - |
| `__schema.directives` is absent | The generator does not read it. graphql-java's converter needs the key: `GeneratedStorefrontValidationTest` adds an empty list in memory |
| 23 type references have a `name` and no `kind` (`{"name": "PageInfo"}`; 9 `pageInfo` fields, 14 arguments of input types) | The generator reads a reference by its name. The test fills the kind from the type the name declares, in memory, and asserts the number 23 |
| No interface for the error objects of mutation payloads (`CartUserError`, `CheckoutUserError`, `CustomerUserError`, … are 8 unrelated object types) | The plugin's `userErrorInterface` is not set: a refused mutation is not an exception, the caller reads the errors of the payload |
| No idempotency directive or argument | Every mutation is not replay-safe |
| Custom scalars `Date`, `Decimal`, `Double`, `HTML`, `URI`, `URL`, `UUID`, `UnsignedInt64` without a described format | `Decimal` and `Double` are read as `BigDecimal`, the others as `String` |

## Documentation pages read for the hand-written runtime

Read once on 2026-12-09 as Markdown (`<page URL>.md`), all marked `doc_version: v20260901`:

- `https://developer.shopline.com/docs/apps/api-instructions-for-use/generate-and-verify-signatures`
- `https://developer.shopline.com/docs/apps/api-instructions-for-use/app-authorization`
- `https://developer.shopline.com/docs/apps/api-instructions-for-use/webhooks/overview`
- `https://developer.shopline.com/docs/apps/api-instructions-for-use/rest-admin-api/flow-control`
- `https://developer.shopline.com/docs/apps/api-instructions-for-use/http-status-code`
- `https://developer.shopline.com/docs/apps/api-instructions-for-use/paging-mechanism`
- `https://developer.shopline.com/docs/apps/api-instructions-for-use/graph-ql-admin-api/overview`
- 13 webhook topic pages under `https://developer.shopline.com/docs/webhook/` (`order/order-created`,
  `order/order-updated`, `order/order-paid-successfully`, `order/order-cancelled`, `order/order-fully-shipped`,
  `product/product-created`, `product/product-updated`, `product/product-deleted`, `customers/customer-add`,
  `customers/customer-editing`, `customers/customer-delete`, `product/inventory-level-update`,
  `application/app-installation-status-changed`), for the "Event Identification" of each
- `https://developer.shopline.com/llms.txt`, the index of all pages
- `https://developer.shopline.com/docs/apps/api-instructions-for-use/storefront-api/overview` (phase B: the
  Storefront endpoint `/storefront/graph/{version}/graphql.json` and its bearer token)
