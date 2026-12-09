# 22 — Owner decisions on the multi-platform design

Recorded by the coordinator on 2026-12-09. These settle the questions of `20-design-multi-commerce.md`, section 10.1.
Where this file and the design differ, this file wins.

| # | Question | Decision |
| - | - | - |
| — | Is the design approved? | Yes. Implementation starts with `T0`. |
| 1 | Spec sources for SHOPLINE global, SHOPLINE Asia and Cafe24 | Collect and proceed: the specs assembled from the reference pages, and the SHOPLINE global OpenAPI file, are stored in the repository and used for generation. The terms of the three platforms were not read; the owner accepted that. `SG-GEN`, `SA-GEN` and `C24-GEN` are not blocked. Each spec is committed with its provenance (source URLs, date) and the script that rebuilds it. |
| 2 | Names | Accepted as designed: `io.github.astroryan:commerce-sdk-*`, root package `io.github.astroryan.commerce`, version `2.0.0`, modules `core`, `shopify`, `shopline-global`, `shopline-asia`, `cafe24`, `spring-boot-starter`. |
| 3 to 13 | The other questions | The recommendation in the design stands for each, until the owner says otherwise. |

## Decisions of 2026-12-09 on `51-owner-questions.md`

The owner accepted the recommendation of every one of the 15 questions.

| # | Question | Decision |
| - | - | - |
| 1 | Does cancel refund? | (b) Never refund unless asked: `CancelOrder.refund`, unset = no refund, the explicit "no" is sent where the platform has a switch. |
| 2 | Unfiltered order list | (c) Newest first where the platform can sort, everything is kept, and the Cafe24 app can name the mall's opening date so the walk stops there. |
| 3 | Closed orders and the `status` filter | (b) on SHOPLINE global, not (c) on Cafe24. **Waits for live item SG-9.** |
| 4 | Exception for a value the platform cannot take | (b) `UnsupportedCapabilityException` only for a whole operation or a filter; a value of a request is a `ValidationException` with the field. |
| 5 | Shopify and a price in another currency | (b) Shopify reads the shop's currency once per store and refuses another one. |
| 6 | Another shop of a Cafe24 mall on ID-only operations | (b) `cafe24.adapter(shopNo)`: a client bound to one shop. |
| 7 | `notifyCustomer` unset | (b) Unset = no message; the SHOPLINE Asia welcome message is off unless an extension field asks for it. |
| 8 | `Order.total` and a line's `total` | (a) What the customer owes or paid now. **Decided after live items SG-13 and C-14**; no code change before them. |
| 9 | Product with several variants by a sequence of writes | (a) Leave it: refused before any request. |
| 10 | A read below a missing parent | (a) `get` of one resource is empty; a list or the levels below a missing parent fail with `NOT_FOUND`. |
| 11 | Time zone of a SHOPLINE Asia store | (b) `null` unless the application configures a zone; the kit allows `null`. |
| 12 | Stock per warehouse on SHOPLINE Asia | (b) Build it **after the live check**; nothing now. |
| 13 | `page` on SHOPLINE Asia | (b) for the webhook list now; for products and warehouses **after live item SA-11**. |
| 14 | Requests the caller does not see | (a) Accept them, documented in the Javadoc. |
| 15 | The 14 small decisions | The recommendation of each row. |

## Decisions of 2026-12-09 on the code review `60-codex-review.md`

- All 21 findings are fixed (2 critical, 9 high, 9 medium, 1 low). The release automation finding is done by the release Task; the tracked `.claude/settings.json` is removed by the coordinator before the branch is merged.
- Store currency (this refines decision 5 above): the currency an adapter read from the store is trusted for a short time only (five minutes) and read again before the first write with a price after that. This applies to all four platforms.

## Decisions of 2026-12-10 on the re-review `62-codex-rereview.md`

- All 12 new findings are fixed (1 critical, 4 high, 5 medium, 2 low).
- SHOPLINE Asia installation events out of order: the time of the last accepted event is stored with the credential, and an older event is ignored; a revocation leaves a marker so that a repeated older create does not restore the credential. The `TokenStore` contract may change for this. Asking the platform for the installation state on every event was not chosen.

Standing facts:

- Platforms: Shopify, SHOPLINE global (`*.myshopline.com`), SHOPLINE Asia (`*.shoplineapp.com`), Cafe24. The owner chose to support both SHOPLINE platforms.
- Verification is by documentation, committed schemas and mock servers. Real stores and test malls are expected around 2026-12-11; the `-LIVE` Tasks wait for them.
- Nothing is published or pushed without the owner asking.
