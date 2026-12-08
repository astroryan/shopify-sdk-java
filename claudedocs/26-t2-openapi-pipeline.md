# 26 — T2: the OpenAPI pipeline

Written on 2026-12-09 on branch `astroryan/mc-t2-openapi`, on top of `06bf7da`. It covers design section 4.2 and
the `T2` row of section 9.1.

Result: the pipeline exists and works on Gradle 9.9.3 with OpenAPI Generator 7.28.0 and our own templates. The
fallback emitter of section 4.2 was not needed. A synthetic specification with every defect of reports 11, 12
and 13 generates, compiles for Java 17, gives byte-identical output on a second run, and its client passes 11
tests against MockWebServer. `./gradlew build integrationTest` still reports 160 unit tests (shopify 142,
starter 18) and 125 integration tests, none failed, none skipped.

Nothing here was checked against a real store or a real platform file: no platform specification is in the
repository yet. Section 9 lists what is still open.

## 1. The three points of section 4.2

| # | Point | Result |
| - | - | - |
| 1 | The plugin runs on Gradle 9.9.3 and its output compiles for Java 17 | Yes. `org.openapitools:openapi-generator-gradle-plugin:7.28.0` (the newest on the Gradle plugin portal, 2026-11-26). Its `GenerateTask` runs in a Gradle 9.9.3 build started by TestKit; the output compiles with `--release 17` and the class files have major version 61. The build ran on JDK 23.0.1. |
| 2 | A SHOPLINE-shaped input generates in acceptable time and with stable names | Yes. A generated input of 446 operations with every schema inline (4.9 MB): normalise 0.4 s, generate 1.8 s, compile 3.2 s, each as one Gradle invocation with a warm daemon. A second run gives the same 516 file names and the same bytes. |
| 3 | The templates need no post-processing | Yes. The generator's output is compiled as it is written. Nothing runs after the generator, and no formatter is involved. |

The listing of Maven Central that I read ended at 7.14.0 (2025-06); the Gradle plugin portal has 7.28.0, and
`build-logic` already lists the portal as its first repository.

## 2. How a platform module applies the plugin

```groovy
import com.fasterxml.jackson.databind.node.ObjectNode
import io.github.astroryan.commerce.buildlogic.openapi.CommonRules
import io.github.astroryan.commerce.buildlogic.openapi.NormaliserRules
import io.github.astroryan.commerce.buildlogic.openapi.Specs

plugins {
    id 'commerce.publish'
    id 'commerce.openapi-client'
}

class Cafe24Rules implements NormaliserRules {
    @Override
    void apply(ObjectNode spec) {
        CommonRules.removeHeaderParameters(spec, 'X-Cafe24-Api-Version')
        Specs.forEachOperation(spec) { String path, String method, ObjectNode operation -> /* ... */ }
        Specs.forEachSchema(spec) { ObjectNode schema -> /* ... */ }
    }
}

openApiClients {
    admin {
        spec = file('spec/admin-2026-09-01.json')              // required
        overrides = file('spec/admin-overrides.json')          // optional
        rules = new Cafe24Rules()                              // optional
        packageName = 'io.github.astroryan.commerce.cafe24.admin.v2026_09_01'
        clientName = 'Cafe24AdminApi'
    }
    front { /* a second client of the same module */ }
}
```

| What | Where |
| - | - |
| The specification | A committed file of the module, by convention under `spec/`. One OpenAPI 3 JSON document, **or a JSON array of OpenAPI documents** (fragments, one per reference page). |
| The platform's rules | A class in the module's `build.gradle` that implements `NormaliserRules`. It receives the raw document (fragments already merged) before the common rules. `Specs` has the walks over operations and schemas; `CommonRules.removeHeaderParameters` is public for platform headers. A complete example is `build-logic/src/test/resources/openapi/fixture/build.gradle`. |
| The overrides | A JSON merge patch (RFC 7386), optional. It is applied to the **normalised** document, so a correction names a schema by its normalised name (read `build/openapi/<name>/normalised.json`). |
| Tasks | `normaliseOpenApi<Name>` writes `build/openapi/<name>/normalised.json` (and the generator's configuration file). `generateOpenApi<Name>` writes `build/generated/openapi/<name>/src/main/java`. Group `openapi`. |
| Compilation | The generated directory is a source directory of the `main` source set; `compileJava`, the jar and the sources jar depend on the generate task without further wiring. |
| The module needs | `core` on its `api` configuration: the generated code uses the four types of section 6, Reactor and Jackson. |

A change of the specification, the overrides, the rules class (any change of `build.gradle`) or a template runs
the tasks again. When the normalised file comes out the same, nothing is generated again.

Tests of the pipeline: `./gradlew :build-logic:test`. They are not part of `./gradlew build` of the root build,
because `build-logic` is an included build.

## 3. Conventions of the generated code

For `packageName = P` and `clientName = C`:

| Item | Convention |
| - | - |
| `P.C` | The client: constructor `C(RestInvoker)`, one accessor per tag (`products()`, `adminOrders()` for the tag "Admin Orders"). |
| `P.api.<Tag>Api` | One final class per tag, constructor `(RestInvoker)`. |
| Methods | Two per operation: `Mono<T> <operationId>(<OperationId>Request)` and `Mono<RestResponse<T>> <operationId>WithResponse(…)`. The name is the `operationId` in camel case: `create-a-product` → `createAProduct`. An operation without parameters and body takes no argument. `T` is the type of the lowest 2xx response; `Void` when it has no body, and then the first method completes empty. |
| Request class | `<Tag>Api.<OperationId>Request`, a nested class with a builder. One field per path, query and header parameter, named in camel case (`start_date` → `startDate`), and `body` for the JSON body. `build()` throws `NullPointerException` when a path parameter is missing; nothing else is checked. |
| `P.model.*` | One final class per schema: private fields with `@JsonProperty`, getters (`getShopNo()`), a builder, `equals`, `hashCode`, `toString`, no setters. Every field is optional and boxed. Unknown JSON fields are ignored and null fields are not written, by annotations on the class, so this does not depend on the mapper's settings. |
| Enums | One enum per string enum of the specification, with the extra constant `UNKNOWN_TO_SDK` for any value the SDK does not know. `getValue()` and `toString()` give the platform's value. An enum of another type is not moved and should come out as a plain `Integer` or `BigDecimal` (not in the synthetic specification). |
| Types | `string` → `String`; `integer` → `Integer` (`int64` → `Long`); `number` → `BigDecimal`; `string` with format `number` → `BigDecimal` that is written as a JSON string (this is how a rule types money that the platform sends as a string); `date` → `LocalDate`; `date-time` → `OffsetDateTime`; array → `List<…>`; `additionalProperties` → `Map<String, …>`. |
| Query arrays | `explode: false` → one parameter with the values joined by commas; otherwise (the OpenAPI default) the parameter is repeated. |
| Paging | Not interpreted. Page parameters (`limit`, `page_info`, `previous_id`, `offset`) are ordinary request fields. SHOPLINE global's `link` header is read from the `…WithResponse` variant. The paging helpers are hand-written by the `-RT` and `-GEN` Tasks. |
| Headers | Response: all of them, in `RestResponse.headers()`. Request: only header parameters that remain after normalisation; `Authorization`, `Content-Type` and the platform's fixed headers are removed because the call pipeline adds them. |
| Errors | The generated code has no error handling and never looks at the status. A failure is the error signal of the `Mono` that the invoker returns (design 3.6). Schemas of 4xx and 5xx responses are still generated as models, which an `ErrorDecoder` may use. |
| Replay safety | Each call carries `ReplaySafety.SAFE` for `GET` and `HEAD`, `UNSAFE` otherwise. A rule or an override marks a `POST` that only reads with `"x-commerce-replay-safety": "SAFE"` on the operation. |
| Deprecation | An operation with `deprecated: true` gets `@Deprecated` on both methods. |
| Determinism | No timestamp, no absolute path, no generator version in any Java file. |

A call, as the fixture's tests write it:

```java
SyntheticApi api = new SyntheticApi(invoker);
Mono<GetProductsResponse> page = api.products().getProducts(GetProductsRequest.builder()
        .limit(50).ids(List.of("1", "2")).status(GetProductsStatus.ACTIVE).build());
Mono<RestResponse<GetProductsResponse>> withLink = api.products().getProductsWithResponse(…);
Mono<GetAProductResponse> created = api.products().createAProduct(CreateAProductRequest.builder()
        .body(CreateAProductBody.builder().product(CreateAProductBodyProduct.builder().title("Shirt").build()).build())
        .build());
```

## 4. The normaliser

Order: merge fragments → the platform's `NormaliserRules` → common rules → `overrides.json` → common rules
again. The second pass gives a hand-added operation the same treatment as any other; every rule is idempotent
(tested).

### 4.1 Common rules

| Rule | Defect it repairs | Seen in |
| - | - | - |
| **Merge fragments.** Union of `paths` and of every section of `components`; the rest comes from the first fragment. **Fails**, listing every conflict, when two fragments define the same operation or the same component name differently. | A specification assembled from many pages; the same schema name (`Order`, `Money`) in several fragments, possibly different | SHOPLINE Asia (334 fragments), Cafe24 (557) |
| **Path parameters into operations.** Parameters declared on a path are copied into each of its operations. | None by itself; it gives the next rules one place to look | — |
| **Operation IDs.** An operation without `operationId` gets one from method and path: `GET /orders/{id}` → `getOrdersById`, `POST /products/products.json` → `postProductsProducts`. **Fails** when two operations have the same ID (compared without case and separators). | Missing `operationId` | SHOPLINE Asia; hand-added operations |
| **Header parameters.** `Authorization` and `Content-Type` header parameters are removed, inline or by `$ref`, any case. | Headers of the call pipeline declared as parameters of every operation | SHOPLINE global, Cafe24 |
| **JSON bodies only.** A request body and a success response keep one media type, `application/json` (`application/json; charset=utf-8` and `application/vnd.api+json` count). **Fails** when one has content but no JSON. An error response loses non-JSON content. | A media type the generated client cannot send or read would otherwise become a method that cannot work | defensive; none of the three is known to need it |
| **Replay safety.** Sets `x-commerce-replay-safety` where it is missing. | The schema has no notion of it (design 3.3) | all three |
| **Inline schemas.** Every inline object with properties, composition, or string enum moves to `components.schemas`. Names: `<Operation>Body`, `<Operation>Response` (lowest 2xx), `<Operation>Response<code>`, `<Operation><Parameter>`, `<Parent><Property>`, with `Item` or `Value` appended for the elements of an array or map. A taken name gets 2, 3, …. | No named schemas; inline list responses; the generator would invent `InlineObject` names that change between runs | SHOPLINE global (none named), SHOPLINE Asia and Cafe24 (list responses) |
| **Merge identical schemas.** Moved schemas with the same type, format, enum values and properties become one. A schema the specification named wins; otherwise the shortest name, then alphabetical order. Descriptions, examples and `required` are not compared. Two schemas the specification named are never merged. | `Product` not shared between "get", "list" and "create" | SHOPLINE global |
| **`required` on responses.** `required` is removed from every schema that no request body or parameter reaches. It stays on request schemas as documentation; generated code never enforces it. | Requiredness that is rare, wrong or malformed | all three |
| **Overrides.** JSON merge patch on the normalised document. `null` deletes (an operation, a property). | Hand corrections; operations without a reference page (`POST /admin/orders`) | all three |
| **Sort schemas** by name. | The file would otherwise depend on discovery order | — |

### 4.2 Platform rules, shown in the fixture

These are the hooks section 4.2 names. They are implemented once, in the fixture's `build.gradle`, as the
pattern for the `-GEN` Tasks; each is about ten lines.

| Rule | Defect |
| - | - |
| A property with a plural name typed `object` with properties, in a response → array of that object | Cafe24: list response typed as object |
| A property named `…price` or `…amount` typed `number` → `string` with format `number` | Cafe24: money typed number, sent as string |
| `security` of `/front/…` operations replaced | Cafe24: Front operations declare OAuth scopes |
| The `X-Cafe24-Api-Version` header parameter removed | Cafe24: a pipeline header as a parameter |
| An enum with one value that contains spaces → split | SHOPLINE Asia: `['fixed_amount discount_percentage']` |
| `required: ["order.customer.email"]` → `email` required in the schema of `order.customer` | SHOPLINE Asia: dotted `required` names |

Defects in the synthetic specification that need no rule: flags as untyped strings (`"T"`, stay `String`); enums
that live in descriptions (stay `String`); a boolean whose example is the string `'false'` (Jackson reads both;
tested); an error schema that contradicts its example; undeclared 401, 403 and 429; response headers `link` and
`traceId`; vendor extensions (`x-scope`, `x-rate-limit`, kept and ignored); an empty `info.title`; no `servers`.

## 5. Things a `-GEN` Task should know before it starts

- **Names after merging.** `createAProduct` returns `GetAProductResponse` in the fixture, because the two
  response wrappers are identical and the shorter name stays. To get `Product`, a platform rule declares the
  schema under `components.schemas` with that name before the common rules run: a named schema wins.
- **Names of operations without an ID** are mechanical (`getOrdersById`, not `getOrder` as in the example of
  design 4.5). A rule can set better IDs; they must be set in the rules, not in the overrides, if the schema
  names should follow (the overrides come after the schemas were named).
- **A merge patch replaces arrays whole.** Changing one parameter of an operation means writing its whole
  `parameters` array. Structural repairs belong in the rules.
- **A failure names everything at once**: all conflicts, all duplicate IDs, all bodies without JSON.
- **Not handled, and silent**: `oneOf` and `anyOf` (the model comes out without fields), cookie and form
  parameters (ignored), an operation with several tags (generated once per tag), an operation without a tag
  (class `DefaultApi`). None is in the synthetic specification, because the reports do not list them. A
  multipart upload fails loudly in the JSON rule and is removed or corrected in the overrides.

## 6. The invoker interface the generated code expects

Package `io.github.astroryan.commerce.http`. This is everything the templates name; `T1a`'s types must offer
these members with these semantics. The stand-ins used by the tests are in
`build-logic/src/test/resources/openapi/fixture/src/main/java/io/github/astroryan/commerce/http/`.

```java
public interface RestInvoker {
    <T> Mono<RestResponse<T>> invoke(RestCall call, com.fasterxml.jackson.core.type.TypeReference<T> type);
}

public enum ReplaySafety { SAFE, UNSAFE }

// Any type with an accessor body(); the tests use a record.
public record RestResponse<T>(int status, Map<String, List<String>> headers, T body) {}

public final class RestCall {
    public static Builder builder(String method, String pathTemplate);   // "GET", "/products/{product_id}.json"
    public static final class Builder {                                  // the type name is not used (var)
        public Builder operation(String operationId);                    // as in the specification: "create-a-product"
        public Builder replaySafety(ReplaySafety value);
        public Builder pathParam(String name, Object value);             // never null
        public Builder queryParam(String name, Object value);            // may be null; may repeat a name
        public Builder header(String name, Object value);                // may be null
        public Builder body(Object value);                               // may be null
        public RestCall build();
    }
}
```

Semantics the generated code relies on:

1. `queryParam` and `header` with a null value add nothing.
2. A value is written with `String.valueOf` (generated enums return the platform's value from `toString()`;
   `LocalDate` and `OffsetDateTime` give ISO-8601).
3. `queryParam` called twice with one name sends the name twice.
4. The invoker replaces `{name}` in the path template and percent-encodes the value.
5. `body` is written as JSON with the SDK's mapper. The mapper needs `java.time` support (design 3.8 has it).
6. With `TypeReference<Void>` the invoker reads no body and returns `body() == null`.
7. A response that is a failure is an error signal, not a `RestResponse`.
8. `operation(...)` and `replaySafety(...)` return the builder (they are chained); the other four are called
   as statements.

If `T1a` chose other names, the lines to change are the imports and the `RestCall.builder(…)` block at the top
of `build-logic/src/main/resources/openapi/templates/api.mustache`, the import in `client.mustache`, and the
stand-ins.

## 7. Evidence

| Evidence | Where | Result |
| - | - | - |
| The three points | section 1 | all three hold |
| The synthetic specification generates | `OpenApiClientPluginFunctionalTest` (TestKit, the Gradle of this build) | 6 fragments, 9 operations + 1 from the overrides → 4 API classes, 29 models, 1 client |
| Compiles for Java 17 | same, `theSyntheticSpecificationGeneratesAndCompilesForJava17` | `--release 17`, class file major version 61 |
| Second run byte-identical | same, `aSecondRunGivesByteIdenticalOutput` | `--rerun-tasks`: same normalised file, same file names, same bytes in every file; a third run is `UP-TO-DATE` |
| A generated method against MockWebServer through an invoker returns the typed response and its headers | the fixture's `SyntheticClientTest.aMethodReturnsTheTypedResponseAndItsHeaders` | typed list, `link` and `traceId` headers, status 200, query `limit=2&ids=1%2C2&status=active`, no `Authorization` parameter |
| A list response deserialises as a list, money as `BigDecimal` | `…aListTypedAsObjectIsReadAsAListAndMoneyAsBigDecimal` | `getOrders()` is a `List` of 1; `"1100.00"` → `BigDecimal("1100.00")`; written back as the string `"1100.00"` |
| Other behaviour of the generated client | 9 more tests of the fixture | body without null fields; `UNSAFE` on writes; `Void` operations; missing path parameter fails before any request; repeated query parameter; shared classes for named schemas; derived operation ID; an operation from the overrides; Front price |
| The normaliser's rules | `SpecNormaliserTest`, 19 tests | each common rule, the three refusals, fragments, merge patch, rule order, idempotence, same bytes |
| Tests of `build-logic` | `./gradlew :build-logic:test` | 29 passed (19 + 8 + 2), 0 failed, 0 skipped; the fixture's own 11 pass inside the functional test, which asserts their count |
| The existing build | `./gradlew build integrationTest --rerun-tasks --no-build-cache` | BUILD SUCCESSFUL, 38 tasks executed; shopify 142, starter 18 unit tests; shopify 125 integration tests; 0 failed, 0 skipped |

## 8. Time and size

Each time is one Gradle invocation of one task with a warm daemon, measured once on this machine (Apple silicon,
JDK 23). The tests write the numbers to `build-logic/build/openapi-functional/*.txt`.

| Input | Operations | Normalise | Generate | Compile | `.java` files | `.java` size | Class files |
| - | - | - | - | - | - | - | - |
| Synthetic (the fixture) | 10 | 0.9 s for both | (in one invocation) | not measured | 34 | 114 KB | not measured |
| SHOPLINE-shaped, 4.9 MB, all inline | 446 | 0.4 s | 1.8 s | 3.2 s | 516 (63 API, 452 models) | 4.5 MB | 2,310, 6.7 MB |
| The same shape, 6.0 MB | 550 | 0.3 s | 2.4 s | 3.1 s | 619 (63 API, 555 models) | 5.6 MB | 2,828, 8.2 MB |

Estimate for a real 550-operation specification (Cafe24 Admin has 533): the generated input has about 30 fields
per resource and four of five operations share one resource schema. A real file has larger schemas and shares
less. I expect 2 to 4 times the size: 10 to 20 MB of Java, generation under 10 seconds, compilation under 20
seconds. This is an estimate from one synthetic shape, not a measurement; `C24-GEN` gets the real number from
its first run.

## 9. Deviations from the design

| # | Design | Done instead | Reason |
| - | - | - | - |
| 1 | Generated sources in a source set of their own (`generated`), 2.1 | A source directory of `main` | A second source set is not part of the classes that another project compiles against, of the test classpath, of the sources jar, of javadoc or of jacoco, unless each is wired by hand in every module. The purpose (do not regenerate or recompile needlessly) is met by task up-to-date checks, the build cache and incremental compilation. |
| 2 | "Only models and API classes generated (no supporting files)" | Plus one supporting file from our template: the client class with an accessor per tag | The examples of 4.4 to 4.6 call `api.products()`. Without it each `-GEN` Task writes that class by hand (63 accessors for SHOPLINE global). |
| 3 | "One request class with a builder per operation"; the example `CreateAProductRequest.builder().product(body)` | The request class is nested in its API class, and the body is one field, `body(...)` | The generator writes one file per tag from an API template; a file per operation would need a custom generator class. The body is not flattened so that one rule covers every operation. |
| 4 | `NormaliserRules`, "one small class per platform" (location not said) | A class in the platform module's `build.gradle` | The `-GEN` Tasks own `<module>/build.gradle` and `spec/**`, not `build-logic`. Nothing in `build-logic` names a platform. |
| 5 | The assemble scripts union the fragments; the normaliser "fails when two fragments define the same schema name differently" | The normaliser accepts an array of fragments and does the union and the check | One JSON document cannot hold two definitions of a name, so the check is only possible where the fragments still exist. `SA-GEN` and `C24-GEN` may commit the array of fragments as the specification; their scripts then only collect. A single assembled document also works. |
| 6 | "Apply `overrides.json` last" | Applied last, then the common rules run once more | A hand-added operation written with inline schemas and no `operationId` would otherwise reach the generator unnormalised. |
| 7 | Six common rules | Four more steps: path parameters into operations, JSON bodies only, the replay-safety mark, sorted schemas. String enums are moved to named schemas like objects. | The first and last are needed by the others; the mark is how "generated operations set the value from the schema" (3.3) and lets an override declare a reading `POST`; the JSON rule turns a silent wrong method into a build failure. |
| 8 | "Drop every `required` flag on response schemas; keep them on requests" | Dropped on every schema that no request reaches; kept on a schema that a request and a response share | With named schemas (`Order` in SHOPLINE Asia) a schema is not "a response schema" or "a request schema". |
| 9 | `build/spec/normalised.json` | `build/openapi/<name>/normalised.json` | A module has up to three clients. |
| 10 | The convention plugin (the others are `.gradle` files in `src/main/groovy`) | A Java class, `OpenApiClientPlugin`, registered under the ID `commerce.openapi-client` in `build-logic/build.gradle` | `T2` owns `build-logic/**/openapi/**`. A Java class is also tested with TestKit as it is. |
| 11 | "OpenAPI Generator's Gradle plugin" | Its `GenerateTask` type is used; the plugin ID `org.openapi.generator` is not applied | Applying it adds the tasks `openApiGenerate`, `openApiValidate` and others to every module. |
| 12 | — | The generator's own validation of the specification is off | The platforms' files are not valid in places; the normaliser is the gate. |

## 10. Not verified, and what needs a real file or a live store

Needs the real specification files (`SG-GEN`, `SA-GEN`, `C24-GEN`):

- That the real files have no construct outside this pipeline (section 5, last item). The synthetic
  specification holds the defects the reports found in 5 Cafe24 operations, 9 SHOPLINE Asia fragments and
  measurements of the SHOPLINE global file, not the files.
- Generation time and size for the real files (section 8 is an estimate).
- That the names after merging are acceptable for SHOPLINE global's 446 operations, or which schemas a rule
  should name.
- The plugin applied by a module of the root build through `includeBuild`. The tests apply it through TestKit's
  plugin classpath; no module of the root build applies it yet, and `T2` may not edit one.
- Two clients in one module (Cafe24 needs three). Task and directory names are per client; no test has two.

Needs a live store (`-LIVE` Tasks):

- Whether each platform accepts a query array as the specification says (commas or a repeated name).
- Whether Cafe24 accepts money written as a JSON string in request bodies, as it sends it in responses.
- Whether every `date-time` value parses as `OffsetDateTime`; a field that does not needs a rule that types it
  `string`.
- Whether operations typed without a response body really answer without one.
- Real enum values outside the documented lists (they become `UNKNOWN_TO_SDK`; the raw value is then lost).

Also not done: a test that a changed template regenerates (the generate task has a digest of the templates as
an input; only changes of the specification and of the rules are tested); `./gradlew javadoc` on generated code; a configuration-cache run; the jacoco coverage rule with
generated classes in `main`; CI wiring for `:build-logic:test`.

## 11. Files

```
build-logic/build.gradle                         the generator, Jackson, TestKit; registers commerce.openapi-client
build-logic/src/main/java/io/github/astroryan/commerce/buildlogic/openapi/
  OpenApiClientPlugin.java  OpenApiClientSpec.java  NormaliseSpecTask.java
  SpecNormaliser.java  CommonRules.java  SchemaHoister.java  Specs.java
  NormaliserRules.java  SpecException.java
build-logic/src/main/resources/openapi/templates/
  api.mustache  model.mustache  commercePojo.mustache  commerceEnum.mustache  client.mustache
build-logic/src/test/java/io/github/astroryan/commerce/buildlogic/openapi/
  SpecNormaliserTest.java  OpenApiClientPluginFunctionalTest.java  OpenApiClientPluginScaleTest.java
  FixtureProject.java  ScaleSpec.java
build-logic/src/test/resources/openapi/fixture/  a Gradle project: build.gradle with the rules, spec/raw.json,
                                                 spec/overrides.json, the four stand-in types, SyntheticClientTest
```

Dependencies added to `build-logic`: `org.openapitools:openapi-generator-gradle-plugin:7.28.0`,
`com.fasterxml.jackson.core:jackson-databind:2.23.0` (the version the generator already brings), and
`gradleTestKit()` for tests. They are on the build classpath only; no published module gets them.
