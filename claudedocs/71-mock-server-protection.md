# 71 — Mock servers and the requests of a foreign process (Task `MOCK`)

2026-12-10, branch `feature/multi-commerce-sdk`, on `d53fd03`. It closes finding 7 of
`70-release-preparation.md` ("every mock server answers a request from any local process with a queued
answer") for the one sender that is known. Test code, test fixtures and two build scripts of test projects
changed; no file under a `src/main`.

## 1. The sender

`/Users/ryankim/.npm/_npx/216f9f7f9928524d/node_modules/@jetbrains/mcp-proxy/dist/src/index.js`
(`@jetbrains/mcp-proxy` 1.8.0), read in full:

| Question | Answer from the source |
| - | - |
| Which host | `process.env.HOST ?? "127.0.0.1"` (line 7) |
| Which ports | `for (let port = 63342; port <= 63352; port++)` (line 91): eleven ports, in order, until one answers with a 2xx status. With `IDE_PORT` set it asks that port only (lines 73 to 83) |
| Which request | `fetch(`${endpoint}/mcp/list_tools`)` with `endpoint = http://127.0.0.1:<port>/api` (lines 43, 92): `GET /api/mcp/list_tools`, by Node's `fetch`, whose `User-Agent` is `node` |
| How often | Once at start, then `setInterval(updateIDEEndpoint, 10_000)` (line 241): every ten seconds per process. A cycle first asks the endpoint that answered last time, if there is one (line 86), and scans all eleven ports when that fails |

**It is the sender.** What was recorded on the mock servers is this request exactly: `GET /api/mcp/list_tools`,
`User-Agent: node`, on 63344 and 63347 (report 70), both inside 63342 to 63352. Five such processes were
running during this Task (`pgrep`: PIDs 15420, 24387, 51789, 60925, 87229, one per agent session whose
configuration has `"jetbrains": npx -y @jetbrains/mcp-proxy`, without `IDE_PORT`). No IDE answers on this
machine, so each scans all eleven ports every ten seconds: one request per port every two seconds, the
"about every two seconds" of report 70 (17 requests in 31 s). What I did not do is tie a single request to
a process ID; the identification rests on the path, the ports, the `User-Agent` and the rate.

One detail makes it worse than a scan: a mock server that answers the proxy with a queued `200` is taken
for an IDE and asked again first in the next cycle.

## 2. The failure, made on purpose

Before any change, with one line of `MockShopify` changed for the run (`server.start(63347)`) and changed back:

```
./gradlew :shopify:test --tests ShopifyReplayTest
16 tests completed, 14 failed            BUILD FAILED in 7m 8s
```

Of the twelve failures whose lines I kept, seven are `ReadTimeoutException` and five a failed assertion on a
count or a body. The servers' own records in that run (`MockShopify port 63347: the server counted …
requests in … ms`): 22 to 27 requests on each of the fourteen servers that lived 30 s, 3 and 6 on the two
that lived 14 and 23 ms, and 314 foreign requests in all, every one `GET /api/mcp/list_tools` with
`User-Agent` `node` (293 the first of their connection, 21 on a connection used before). That is about 0.75
a second, between the scan alone (0.5) and a scan plus the extra question to a port that once answered (1.0).
So on a port of the range a test that waits practically always fails; the intermittent failure was only as
rare as the kernel giving out such a port. The reports of that run were not kept (the next build replaced
them); the numbers above were read from them before.

After the change the same line does not start a server: `start(63347)` on a server from `LocalServers`
throws (`LocalServersTest.aMockServerCannotBeStartedOnAPortOfTheTestsChoice`), and `new MockWebServer()` in a
test fails `LocalServerStartsTest` (section 5).

## 3. What was chosen: (a), no server on a port the proxy asks

The source confirms what (a) needs: a fixed range of eleven ports, and every server start could be brought
through one helper. (b), a server that tells the SDK's requests from others, was not added:

- (a) is complete for this sender and changes one expression per place (`new MockWebServer()` becomes
  `LocalServers.mockWebServer()`); no call of `enqueue`, `takeRequest` or `getRequestCount` changed, no
  assertion changed.
- (b) needs a wrapper around a server whose queue dispatcher is final, a change of every direct call in
  the tests, and a mark that separates the SDK's requests from others, which I did not have to choose: the
  fixture project of `build-logic`, for one, calls its server through an invoker of its own and not through
  the SDK's transport.
- What (a) does not cover is named in section 7.

### How

`core/src/testFixtures/java/io/github/astroryan/commerce/testing/LocalServers.java`:

- `LocalServers.mockWebServer()` returns a `MockWebServer`, not started, with a `ServerSocketFactory` of
  ours. When the server starts, the factory hands it a socket that already listens on a port outside
  63342 to 63352; the server's own `bind` is then checked (port 0, same address) and otherwise does nothing.
  Starting such a server on a port of the test's choice throws.
- `LocalServers.listen()` returns a listening `ServerSocket` on `127.0.0.1`, for the one test that is its own
  server (`TransportResendTest`).
- A socket that the kernel bound to a port of the range is **kept open** until a port outside is found, and
  closed then. Nothing is probed, closed and bound again, so there is no moment in which another process
  could take the chosen port, and the kernel cannot offer the refused port twice.
- The range is two constants with the place in the proxy's source they come from.

`MockWebServer` 5.5.1 has `setServerSocketFactory`, asks the factory for an unbound socket when it starts and
binds it itself. I did not read its source or documentation for this; that it works with this version is
shown by the tests below and by every converted test (a server that did not listen where it says would
fail all of them).

## 4. Every place that starts a server

Found with `git grep -n -E 'new MockWebServer|new ServerSocket|HttpServer\.create|ServerSocketChannel|WireMock|bindNow|RANDOM_PORT'`
over all Java, Groovy and Gradle files. 18 mock servers in 17 files, and one plain socket:

| Module | Place | Now |
| - | - | - |
| `core` (contract kit) | `MockContractBackend.client` (used by the contract tests of all four platforms and by `core`) | `LocalServers.mockWebServer()` |
| `core` | `ApiCallExecutorTest`, `GraphQlInvokerTest`, `ReactorNettyHttpTransportTest`, `RestInvokerTest` | `LocalServers.mockWebServer()` |
| `core` | `RedirectTest` (two servers) | `LocalServers.mockWebServer()` twice |
| `core` | `TransportResendTest.ScriptedServer` (`new ServerSocket(0, 50, 127.0.0.1)`) | `LocalServers.listen()` |
| `shopify` | `MockShopify` (the only start in the module; its diagnostics are unchanged) | `LocalServers.mockWebServer()` |
| `shopline-global` | `MockStoreTest` | `LocalServers.mockWebServer()` |
| `shopline-asia` | `ShoplineAsiaAdapterTest`, `ShoplineAsiaTest`, `ShoplineAsiaAuthTest`, `ShoplineAsiaStorefrontTest` | `LocalServers.mockWebServer()` |
| `cafe24` | `Cafe24AdapterTest`, `Cafe24Test`, `Cafe24AuthTest`, `Cafe24TokenRotationTest` | `LocalServers.mockWebServer()` |
| `build-logic/openapi-client-test` | `GeneratedClientOnCoreTest` | `LocalServers.mockWebServer()`; its `build.gradle` now has `testImplementation testFixtures(project(':core'))` |
| `build-logic` (TestKit fixture project) | `src/test/resources/openapi/fixture/…/SyntheticClientTest` | `LocalServers.mockWebServer()` of a **copy** of the file in that project |
| `spring-boot-starter` | none: MockMvc, no listening server | — |
| `build-logic` (own tests) | none: Gradle TestKit, no server | — |

The copy: the fixture project is copied to `build-logic/build/openapi-functional/` and built on its own by
TestKit, with stand-ins for the core's types; it cannot depend on the core's test fixtures. It has the same
file under the same package, and a test holds the two equal (below).

## 5. The checks

`core/src/test/java/io/github/astroryan/commerce/testing/`:

| Test | Holds |
| - | - |
| `LocalServersTest.aMockServerWhoseFirstPortsAreRefusedServesOnTheNextOne` | With the first three ports the kernel offers declared refused: the server serves on the fourth, answers a real request with its queued answer, counts one request, and nothing listens on the three refused ports afterwards |
| `LocalServersTest.aPlainSocketWhoseFirstPortsAreRefusedListensOnTheNextOne` | The same for `listen()`, with a connection accepted |
| `LocalServersTest.thePortsTheJetBrainsMcpProxyAsksAreTheOnesRefused` | 63342 to 63352 refused, 63341 and 63353 not |
| `LocalServersTest.theServersOfTheTestsAreOutsideThatRange` | A server and a socket from the public methods |
| `LocalServersTest.aMockServerCannotBeStartedOnAPortOfTheTestsChoice` | `start(63347)` throws |
| `LocalServerStartsTest.noTestStartsAServerWithoutLocalServers` | Reads every Java file under a `src/test` or `src/testFixtures` of the repository (all modules, the contract kit, both projects of `build-logic`) and fails, with file and line, on `new MockWebServer(`, `new ServerSocket(`, `ServerSocketChannel.open(`, `HttpServer.create(`, `HttpsServer.create(`, `.bindNow(`, `new WireMockServer(`, `setServerSocketFactory(` outside the two `LocalServers.java` |
| `LocalServerStartsTest.theCopyForTheProjectThatIsBuiltOnItsOwnIsTheSameFile` | The copy in the fixture project equals the file in the core's test fixtures |

Because that test reads the sources of other modules, `core/build.gradle` declares them as inputs of the
core's `test` task; without that, Gradle would call the task up to date after a change in another module.

**Fails before, passes after.** With the refusal switched off for one run (`listen` returning the first
socket whatever its port), `./gradlew :core:test --tests LocalServersTest`: "5 tests completed, 2 failed",
the two refusal tests, at their first assertion; with the code as committed: all pass.
With `new MockWebServer()` put back in `MockShopify` for one run, `./gradlew :core:test` (which ran again
because a test source of `shopify` had changed): "350 tests completed, 1 failed",
`LocalServerStartsTest.noTestStartsAServerWithoutLocalServers`, naming
`shopify/src/test/java/io/github/astroryan/commerce/shopify/MockShopify.java:31`.

## 6. The builds

`./gradlew clean build integrationTest` once, with the change: BUILD SUCCESSFUL in 1m 49s.

Then `./gradlew build integrationTest --rerun-tasks` 15 times, one at a time, at `e676ff4`, with the five
proxies running. Script:
`/private/tmp/claude-501/-Users-ryankim-Workspace-etc-ryanium-proj-ryan-shopify-connector-java/3e2e248b-8e53-413f-b14d-917926d91157/scratchpad/stress/stress.py`
(logs and `summary.jsonl` in `runs/` beside it). It stops at the first failure and copies the log, every
`test-results` and `reports` directory and the newest daemon logs aside first; a build whose daemon
disappears is recorded, kept and made again once.

**15 of 15 passed; no test failed in any run.** 1103 tests and 8 skipped in each. No mock server recorded a
foreign request (the script searches every result file for `/api/mcp/list_tools`; only the Shopify servers
print such a record, so for the other modules this says nothing).

| Run | Result |
| - | - |
| 1 to 7, 9, 10, 13, 15 | Passed, 104 to 125 s |
| 8 | **The daemon disappeared** after 45 s, during the modules' tests: "Gradle build daemon disappeared unexpectedly (it may have been killed or may have crashed)", no test failure in the results written until then. The known event of this machine; evidence in `runs/failure-08/`. Made again at once (`08-again`): passed, 125 s |
| 11, 12, 14 | Passed, but slow: 205 s, 1130 s and 637 s. **Cause not established**: the script keeps no per-test times of a passing run, and the next run replaced the reports. No test failed and no timeout was reached. The runs before and after took the usual two minutes, so I take it for the machine (other work, or sleep) and not for the change, without proof. `LocalServers` adds no waiting: it resolves `localhost` as `MockWebServer.start()` did before |

Test counts, from the result files of a run:

| Module | Before (`d53fd03`) | After | Skipped |
| - | - | - | - |
| `core` | 343 | 350 (+5 `LocalServersTest`, +2 `LocalServerStartsTest`) | 2 |
| `shopify` | 170 | 170 | 2 |
| `shopline-global` | 151 | 151 | 2 |
| `shopline-asia` | 161 | 161 | 2 |
| `cafe24` | 125 | 125 | 0 |
| `spring-boot-starter` | 66 | 66 | 0 |
| `build-logic` | 40, and 27 in its fixture projects (16 GraphQL, 11 OpenAPI) | 40, and 27 | 0 |
| `openapi-client-test` | 13 | 13 | 0 |
| **Sum** | **1096** | **1103** | **8** |

The "before" column is the count of report 70, not counted again here. No count is lower; no test was
changed in what it asserts, skipped or deleted, and no timeout or retry was touched.

What 15 green runs prove and what they do not: the failure came about once in 5 to 25 builds, so 15 runs
without it are likely but not certain even without a fix. The proof is sections 2 and 5: on a port of the
range the tests fail nearly always, and a server from `LocalServers` cannot be on one.

## 7. Still open, and what was declined

- **Only this sender is excluded.** Another program that sends requests to other local ports would still
  take a queued answer. If one appears, the range in `LocalServers` is the place for a second range, and
  (b) is the general answer; the diagnostics of `MockShopify` would name it. The mock servers of the other
  modules do not print the requests a test did not take; I did not add that.
- **A proxy started with `IDE_PORT` or `HOST`** asks one other port or another address. None of the five
  running ones is.
- **A proxy that changes its range** in a later version: the constants are from version 1.8.0.
- The test that reads the sources matches text. A server started by a class not on its list (another mock
  server library, Netty's `ServerBootstrap`) is not found; the list holds what this repository uses and the
  usual others.
- The daemon's disappearance, findings 8 and 11 of report 70: untouched.
- Declined: stopping or reconfiguring the proxy (not allowed, and the tests must hold with it running);
  (b), for the reasons of section 3; a timeout or a retry anywhere.
- Seen on the way and not this Task's: the command line of the running agent sessions carries an access
  token of the Supabase MCP server in clear text (`--mcp-config … --access-token …`), readable by any
  process of this user through `ps`. The value is not repeated here.

## 8. Commits

| Commit | Content |
| - | - |
| `e676ff4` | `LocalServers` and its copy, the 19 converted starts, the two test classes, the inputs of `:core:test`, the dependency of `openapi-client-test` |
| the last | This report and the rule in `TEST_SETUP.md` |
