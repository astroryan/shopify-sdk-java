# 21 — GraphQL generator trial (Task SH-A, first step of `SH-GEN`)

Done on 2026-12-09 in the worktree `mc-shopify`, base `8e31f2a`. Design section 4.3 asks for it.

**Decision: (a), the generator of our own in `build-logic`.** Both third-party tools generate and compile the
Admin schema within the limits, but each fails criteria that cannot be met without editing its output.

## What was run

Input for all three: the Admin GraphQL 2026-10 introspection result stored as `shopify/spec/admin-2026-10.json`
(3,708 types, 298 queries, 537 mutations; fetched for this Task with directives, input deprecation and `isOneOf`).
DGS codegen and graphql-java-generator read SDL only, so the file was converted to SDL without descriptions by a
throwaway script (25,887 lines); candidate (a) reads the JSON itself.

Each candidate ran in its own scratch Gradle project with the repository's wrapper (Gradle 9.9.3), the heap of
`gradle.properties` (`-Xmx2048m`), `options.release = 17`, on the worker's machine (JDK 23 running Gradle, macOS).
Command: `./gradlew assemble -p <project> --profile`; times are the task times of the profile report of one run,
not averages. Plugin and library downloads are not in them.

| | (a) own generator | (b) Netflix DGS codegen 8.9.0, `generateClientv2` | (c) graphql-java-generator 4.0.3, client mode |
| - | - | - | - |
| Generation task | 0.9 s | 4.0 s | 8.8 s |
| `compileJava` | 7.2 s | 21.7 s | 19.7 s |
| Generated `.java` files | 3,287 | 8,103 | 3,711 |
| Generated source | 8.6 MB | 26.6 MB | 55.8 MB |
| `.class` files | 7,322 | 15,745 | 7,442 |
| Jar | 8.1 MB | 18.7 MB | 11.2 MB |
| Ran at the first attempt | after two generator defects were fixed (below) | yes | no: it does not know the directive `@oneOf`; it ran after `directive @oneOf on INPUT_OBJECT` was added to the SDL |

(a) has fewer files than the schema has types because 203 connection types and their 203 edge types become
one generic `Connection<T>`, the two root types become the operation classes, and the 19 scalars need no class
(3,281 type classes, two operation classes, four shared classes).

## The nine criteria

| # | Criterion | (a) own | (b) DGS codegen | (c) graphql-java-generator |
| - | - | - | - | - |
| 1 | Gradle 9.9.3, no network, compiles for Java 17 | Yes | Yes | Yes, after the SDL edit |
| 2 | Within 2 GB and 5 minutes | Yes: 8 s | Yes: 26 s | Yes: 29 s |
| 3 | Unknown enum values and union or interface members are read | Yes: `UNKNOWN_TO_SDK` with `@JsonEnumDefaultValue`; `Unknown` record as `defaultImpl` | **No.** Enums are plain (`ProductStatus { ACTIVE, ARCHIVED, DRAFT, UNLISTED }`); `@JsonTypeInfo` has no `defaultImpl`, so an unknown `__typename` fails | **No.** `fromGraphQlValue` throws `IllegalArgumentException`; no `defaultImpl` |
| 4 | No runtime library beyond Jackson and the core | Yes | **No.** The client classes extend `com.netflix.graphql.dgs.client.codegen.GraphQLQuery` and use `graphql.language.*`: `graphql-dgs-codegen-shared-core` and graphql-java at run time | **No.** `graphql-java-client-runtime` with Spring, annotations of its own on every class |
| 5 | Document and variables for `GraphQlInvoker`, response read with the SDK's mapper | Yes | Partly: the document comes from the DGS serializer; the types are Jackson 2 classes | **No.** The output imports `tools.jackson.*` (Jackson 3); the SDK's mapper is Jackson 2 |
| 6 | Caller controls the selection; default is the scalar and enum fields | Yes | **No.** A projection is always written by the caller; there is no default and nothing to estimate a cost from | **No.** Requests are GraphQL strings parsed at run time |
| 7 | Inputs without null fields; `@idempotent(key:)` | Yes | Not offered for the directive | Not offered for the directive |
| 8 | Version in the package name | Yes | Yes | Yes |
| 9 | Root types without a constructor parameter per field | Yes: no root type class | Yes: no root type class | Yes: `Mutation` is one class of 797 KB with setters |

Not measured for (b) and (c): the behaviour of the criteria marked "No" at run time. They were read from the
generated sources named above; no request was built or parsed with them.

## What the trial showed about (a)

- Two defects of the first version, both found by compiling the Admin output: a connection of scalars
  (`StringConnection`) cannot use the generic `Connection<T>` with a selection, so it stays an ordinary type; and
  a payload field that returns the query root (`Job.query`) has no type to refer to, so such fields are left out.
- Records work for all types: the largest type has 154 fields (`Order`), far below the limit of 255.
- Admin field names that Java or `Object` has taken: `return` (13), `default` (6), `notify` (2). They get a
  trailing underscore in Java and keep their name in JSON.
- No interface field has another type in an implementing type, so interface accessors need no wildcard types.

## Limits of this trial

- One run per candidate on one machine; no cold-cache or JDK 17 run.
- The SDL given to (b) and (c) had no descriptions; with descriptions their output would be larger.
- (a) was measured with the generator as it was first built, before its tests existed; the final numbers for
  Admin and Storefront are in `30-shopify-native.md`.
