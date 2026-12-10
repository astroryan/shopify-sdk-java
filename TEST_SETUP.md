# Testing

How the tests of commerce-sdk are organised and run. For contributors; an application that uses the SDK
needs none of this.

## Prerequisites

- A JDK, version 17 or later. The code is compiled for Java 17 (`--release 17`) whatever JDK runs the build.
- Nothing else: Gradle comes with the wrapper (`./gradlew`), and the build needs no network after the
  dependencies are downloaded. The native clients are generated at build time from the schema files in
  `<module>/spec/`.

## The three levels

| Task | Runs | Needs |
| - | - | - |
| `./gradlew test` | Every test without a tag. HTTP tests talk to a mock server on `127.0.0.1` | Nothing |
| `./gradlew integrationTest` | The tests tagged `integration`, also against local mock servers | Nothing |
| `./gradlew liveTest` | The tests tagged `live`, against real stores. Never part of `test`, `check` or `build` | Credentials of the platform (below) |

`./gradlew build` runs `test` of every module and the tests of `build-logic` (the generators).
The whole verification is:

```bash
./gradlew clean build integrationTest
```

One module, one class, one method:

```bash
./gradlew :cafe24:test
./gradlew :core:test --tests RetryPolicyTest
./gradlew :shopify:test --tests 'ShopifyAdminClientTest.aThrottledResponseIsSentAgain'
```

Reports are in `<module>/build/reports/tests/<task>/index.html`, coverage in
`<module>/build/reports/jacoco/`.

## What is where

| Module | Tests |
| - | - |
| `core` | The call pipeline (retry, throttle, token refresh), the unified model, the extensions, the JSON mapper; the contract kit run on an in-memory fake and on a sample HTTP platform |
| `shopify`, `shopline-global`, `shopline-asia`, `cafe24` | The platform's authorization, throttle, error decoding and webhook verification; the generated clients against the stored schema; the adapter, through the contract kit |
| `spring-boot-starter` | Auto-configuration, property binding, the webhook endpoint through MockMvc; the code samples of `README.md` and `MIGRATION.md` |
| `build-logic` | The specification normaliser and the two generator plugins, with Gradle TestKit |
| `build-logic/openapi-client-test` | A client generated from a synthetic specification, compiled and run on the real core |

### The contract kit

The same scenarios run against the adapter of every platform. The kit is the test-fixtures source set of
`core` (`core/src/testFixtures/java/.../contract/`); it is not published. A platform module has

- one backend (`<Platform>MockBackend extends MockContractBackend`), which builds the platform's client
  on a mock server;
- one subclass per contract class;
- fixtures under `src/test/resources/contract/<scenario>/`: `01-request.json`, `01-response.json`,
  `02-…`, and `source.txt`, which says for every response where it comes from (`docs <URL> <date>` or
  `live <date>`). The Nth request gets the Nth response, and the requests the adapter sent are compared
  with the request files.

Eight tests of the kit are reported as skipped in a full build: `aMissingRequiredExtensionFailsBeforeAnyRequest`
for operations of a platform that require no extension. That is a JUnit assumption on the platform's own
capability table, not a disabled test.

### Rules

- Never skip, disable or weaken a test to get a green build.
- A test with a mock server builds its URL as `http://127.0.0.1:<port>`, not with `localhost`.
- A test does not create a server itself. A mock server comes from `LocalServers.mockWebServer()`, a plain
  listening socket from `LocalServers.listen()` (`io.github.astroryan.commerce.testing`, in the test fixtures
  of `core`: `testImplementation testFixtures(project(':core'))`). Such a server never gets one of the ports
  63342 to 63352, which the JetBrains MCP proxy of a coding agent or an IDE asks every ten seconds; a mock
  server on one of them hands the proxy the answer queued for the SDK, and the test fails with a read timeout
  after 30 s or counts a request too many. `LocalServerStartsTest` in `core` reads the test sources of all
  modules and fails on `new MockWebServer()`, `new ServerSocket(…)` and the like.
- Tests do not wait for wall-clock time where a clock or a scheduler can be injected.

## Tests against real stores

**No test has run against a real store yet**, and the build contains no test tagged `live`: the live
backends of the contract kit are still to be written. What exists is the task and its switch.

`./gradlew :<module>:liveTest` runs only when credentials of that platform are configured; otherwise Gradle
reports the task as skipped. Credentials are environment variables that start with
`COMMERCE_LIVE_<PLATFORM>_` (`SHOPIFY`, `SHOPLINE_GLOBAL`, `SHOPLINE_ASIA`, `CAFE24`), or the same keys in
the file `live-test.properties` in the repository root. That file is ignored by Git; never commit a store
credential. `-Pcommerce.record=true` is handed to the tests as the system property `commerce.record`, for
recording fixtures from a live run.

## Javadoc and the release artifacts

```bash
./gradlew javadoc           # all modules; a warning in hand-written code fails the build
./gradlew verifyRelease     # the six publications, checked without uploading (see PUBLISHING.md)
```

## When the full build fails now and then

Run it repeatedly and keep the evidence of the first failure before the next run removes it: copy
`<module>/build/test-results/` and `<module>/build/reports/` aside before the next `clean`. A failed test
names itself in `build/test-results/<task>/TEST-<class>.xml`.

For a read timeout after about 30 s, or a request too many, in a test with a mock server: look first for a
request that is not the SDK's. Every Shopify mock server prints at its close the requests the test did not
take, with their `User-Agent` (`MockShopify port …` in the test's error output).
