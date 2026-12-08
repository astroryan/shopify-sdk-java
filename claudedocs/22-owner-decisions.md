# 22 — Owner decisions on the multi-platform design

Recorded by the coordinator on 2026-12-09. These settle the questions of `20-design-multi-commerce.md`, section 10.1.
Where this file and the design differ, this file wins.

| # | Question | Decision |
| - | - | - |
| — | Is the design approved? | Yes. Implementation starts with `T0`. |
| 1 | Spec sources for SHOPLINE global, SHOPLINE Asia and Cafe24 | Collect and proceed: the specs assembled from the reference pages, and the SHOPLINE global OpenAPI file, are stored in the repository and used for generation. The terms of the three platforms were not read; the owner accepted that. `SG-GEN`, `SA-GEN` and `C24-GEN` are not blocked. Each spec is committed with its provenance (source URLs, date) and the script that rebuilds it. |
| 2 | Names | Accepted as designed: `io.github.astroryan:commerce-sdk-*`, root package `io.github.astroryan.commerce`, version `2.0.0`, modules `core`, `shopify`, `shopline-global`, `shopline-asia`, `cafe24`, `spring-boot-starter`. |
| 3 to 13 | The other questions | The recommendation in the design stands for each, until the owner says otherwise. |

Standing facts:

- Platforms: Shopify, SHOPLINE global (`*.myshopline.com`), SHOPLINE Asia (`*.shoplineapp.com`), Cafe24. The owner chose to support both SHOPLINE platforms.
- Verification is by documentation, committed schemas and mock servers. Real stores and test malls are expected around 2026-12-11; the `-LIVE` Tasks wait for them.
- Nothing is published or pushed without the owner asking.
