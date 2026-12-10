# 23 — T0: module split

Written on 2026-12-09 on branch `feature/multi-commerce-sdk`, on top of `5b27380`. Nothing is committed: the
moves are staged by `git mv`, every other change is in the working tree.

Result: the build has six modules and the included build `build-logic`. `./gradlew build` passes, the unit
tests report 160 passed and the integration tests 125 passed, none failed, none skipped. The code behaves as
before; the changes beyond package and import lines are listed in section 3.

## 1. Module tree

```
settings.gradle            root project commerce-sdk; includes the six modules and build-logic
build.gradle               comment only: the modules are configured by the convention plugins
gradle.properties          adds group=io.github.astroryan and version=2.0.0
build-logic/               included build, not published
  build.gradle             groovy-gradle-plugin; dependency-management 1.1.7, vanniktech maven-publish 0.37.0
  src/main/groovy/
    commerce.java-library.gradle   Java 17, Spring Boot 3.5.16 BOM for versions, test, integrationTest, jacoco, javadoc
    commerce.live-test.gradle      liveTest (JUnit tag "live"), skipped without credentials
    commerce.publish.gradle        io.github.astroryan:commerce-sdk-<module>:2.0.0, sources jar, empty javadoc jar
core/                      package io.github.astroryan.commerce; package-info only
  build.gradle             commerce.publish, java-test-fixtures; Reactor, Reactor Netty, Jackson, SLF4J
shopify/                   package io.github.astroryan.commerce.shopify; all existing code and tests
  build.gradle             commerce.publish, commerce.live-test; the dependencies of the old root build
  src/lombok.config
shopline-global/           package io.github.astroryan.commerce.shoplineglobal; package-info only
shopline-asia/             package io.github.astroryan.commerce.shoplineasia; package-info only
cafe24/                    package io.github.astroryan.commerce.cafe24; package-info only
spring-boot-starter/       package io.github.astroryan.commerce.starter
  build.gradle             commerce.publish; core as api, the four platform modules as compileOnly
  src/main/java/.../starter/shopify/          ShopifyAutoConfiguration, ShopifyConfiguredCondition,
                                              ShopifyProperties, ShopifyConfigFactory
  src/main/java/.../starter/webhook/          WebhookController
  src/main/java/.../starter/shoplineglobal/   ShoplineGlobalAutoConfiguration (new, no beans)
  src/main/java/.../starter/shoplineasia/     ShoplineAsiaAutoConfiguration (new, no beans)
  src/main/java/.../starter/cafe24/           Cafe24AutoConfiguration (new, no beans)
  src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
```

Dependencies between the modules: every platform module has `api project(':core')`. The starter has
`api project(':core')` and the four platform modules as `compileOnly` (and `testImplementation`). The
`shopify` tests have `testImplementation project(':spring-boot-starter')`, see section 5, item 3.

## 2. What moved where

776 tracked files moved with `git mv`; Git shows all of them as renames.

| To | Files | Rule |
| - | - | - |
| `shopify/src/main/java/io/github/astroryan/commerce/shopify/` | 652 | Everything under `src/main/java/com/shopify/sdk/`, same sub-package, except the five classes below |
| `shopify/src/test/java/io/github/astroryan/commerce/shopify/` | 49 | Everything under `src/test/java/com/shopify/sdk/`, same sub-package, except the three tests below |
| `shopify/src/test/resources/` | 63 | All test resources (fixtures, `application-test.properties`, the Mockito mock-maker file) |
| `shopify/src/lombok.config` | 1 | It names the qualifier `ShopifyObjectMapper`, which stays in `shopify` |
| `spring-boot-starter/.../starter/shopify/` | 4 | `config/ShopifyAutoConfiguration`, `ShopifyConfiguredCondition`, `ShopifyProperties`, and `ShopifyConfigFactory` because its only job is turning `ShopifyProperties` into a context |
| `spring-boot-starter/.../starter/webhook/` | 1 | `webhook/WebhookController` |
| `spring-boot-starter/src/main/resources/` | 3 | `spring.factories`, `AutoConfiguration.imports`, `application.properties.example` |
| `spring-boot-starter/src/test/java/.../starter/shopify/` | 2 | `ShopifyAutoConfigurationRegistrationTest`, `ShopifyPropertiesBindingTest`: a test moves when the class it is named after moves |
| `spring-boot-starter/src/test/java/.../starter/webhook/` | 1 | `WebhookControllerTest` |

New files (19, besides this report): eleven build files (section 1), four `package-info.java`, three auto-configuration classes, and a
copy of `mockito-extensions/org.mockito.plugins.MockMaker` in the starter's test resources.

The package rename was done by a script, as the Task allows:

- `/private/tmp/claude-501/-Users-ryankim-Workspace-etc-ryanium-proj-ryan-shopify-connector-java/7300ed6f-6310-46af-a349-f14806488be8/scratchpad/t0_rename_package.py`
- Run on `shopify`, `spring-boot-starter`, `README.md` and `TEST_SETUP.md`: 778 files scanned, 714 changed,
  1,894 lines changed. It replaces `com.shopify.sdk` only where it is not preceded by a word character or a dot
  and not followed by a word character, and gives the five moved classes their starter name first.
- 18 of the changed lines are not `package` or `import` lines. All were read; the list is in
  `t0_rename_review.txt` in the same directory. Two are string literals and both had to change (section 3,
  items 1 and 2). No Shopify header name, URL or GraphQL document contains the old package, so none changed.

## 3. Forced changes beyond package and import lines

| # | File | Change | Why |
| - | - | - | - |
| 1 | `shopify/.../config/ShopifyObjectMapperIsolationTest.java:152` | String literal `"com.shopify.sdk."` → `"io.github.astroryan.commerce.shopify."` | The test selects the SDK's beans by class-name prefix |
| 2 | `shopify/.../model/ConnectionDeserializationTest.java:37` | String literal `"com.shopify.sdk.model"` → `"io.github.astroryan.commerce.shopify.model"` | The test scans that package for model classes |
| 3 | `shopify/src/lombok.config` | `lombok.copyableAnnotations` names the qualifier by its new fully-qualified name | Without it Lombok does not copy `@ShopifyObjectMapper` to constructors and the services get the application's mapper |
| 4 | `shopify/src/test/resources/application-test.properties` | `logging.level.com.shopify.sdk` → `logging.level.io.github.astroryan.commerce` | Logger name; the new name covers `shopify` and `starter`, as the old one covered both |
| 5 | `spring-boot-starter/.../META-INF/spring/…AutoConfiguration.imports` | New class name of `ShopifyAutoConfiguration`; three lines added for the new auto-configurations | Resource path and the T0 row |
| 6 | `spring-boot-starter/.../META-INF/spring.factories` | New class name of `ShopifyAutoConfiguration` | Resource path. Spring Boot 3 does not read this key; the three new classes are not listed in it |
| 7 | The five moved main classes and three moved tests | New `package` line, and imports for classes that used to be in the same package (`ShopifyAuthContext`, `ShopifyObjectMapper`, `JacksonConfiguration`, `ConfigValidator`, `WebhookProcessor`, `WebhookEvent`, `WebhookEventType`, `WebhookHandler`) | Split across two packages |
| 8 | `shopify/.../config/JacksonConfigurationTest.java` | One import of the starter's `ShopifyAutoConfiguration` | Same |
| 9 | `shopify/.../config/JacksonConfiguration.java:12` | Javadoc `{@link ShopifyAutoConfiguration}` → `{@code ShopifyAutoConfiguration}` | The class is no longer visible from this module |
| 10 | Documentation, Javadoc and comments | 10 lines name the new package (`README.md:178`, `TEST_SETUP.md:45` and `:247`, three `{@link}` tags in the REST services, four test comments). Three method signatures in `DataPrivacyService`, `TagService` and `ValidationService` use a fully-qualified class name and were renamed like imports | Rename |
| 11 | Build: Spring Boot Gradle plugin no longer applied | The convention plugin sets `-parameters` and UTF-8 on `JavaCompile` and imports `spring-boot-dependencies:3.5.16` itself | These are the two things the plugin did for this library; `bootJar` was disabled |
| 12 | Build: javadoc jar | The hand-made `javadocJar` task with stub HTML pages is gone; the publish plugin adds an empty javadoc jar | The stub pages named the old packages and classes |
| 13 | Build: dropped from the old root build | The commented-out GitHub Packages block; the explicit `sourceSets.test.resources` (it was the default); `jar`/`bootJar` switches | They have no meaning without the Boot plugin or were inactive |
| 14 | Build: `spring-boot-configuration-processor` | Only in the starter | `ShopifyProperties` is the only `@ConfigurationProperties` class; the metadata file is generated there (`spring-configuration-metadata.json` checked) |

Not changed: configuration keys (`shopify.*`), public class names, test assertions, dependency versions. No
tracked file was deleted.

One consequence for an application, not for the tests: `WebhookController` is registered only by component
scanning (as before), and it is now in `io.github.astroryan.commerce.starter.webhook`, not under the Shopify
package. `README.md:178` and `:556` describe scanning and are now incomplete; `README.md` belongs to `REL`.

## 4. Evidence

| Check | Command | Result |
| - | - | - |
| Build | `./gradlew clean`, then `./gradlew build integrationTest generatePomFileForMavenPublication --rerun-tasks --no-build-cache` | BUILD SUCCESSFUL in 54s, 44 tasks executed |
| Unit tests | JUnit XML summed per module by `t0_count_tests.py` | `shopify` 142 passed (23 classes), `spring-boot-starter` 18 passed (3 classes), other modules no tests. Total 160, failed 0, skipped 0 |
| Integration tests | same | `shopify` 125 passed (22 classes), `spring-boot-starter` 0 (no class has the tag). Total 125, failed 0, skipped 0 |
| Jars | `./gradlew assemble`, then listing `*/build/libs` | `commerce-sdk-core-2.0.0.jar`, `commerce-sdk-shopify-2.0.0.jar`, `commerce-sdk-shopline-global-2.0.0.jar`, `commerce-sdk-shopline-asia-2.0.0.jar`, `commerce-sdk-cafe24-2.0.0.jar`, `commerce-sdk-spring-boot-starter-2.0.0.jar`, each with a `-sources.jar`; `core` also has `-test-fixtures.jar` |
| POMs | `./gradlew generatePomFileForMavenPublication`, read `<module>/build/publications/maven/pom-default.xml` | Six POMs, `io.github.astroryan`, `commerce-sdk-<module>`, `2.0.0`. `shopify` and the starter depend on `io.github.astroryan:commerce-sdk-core:2.0.0`. The starter's POM lists core, `spring-boot-autoconfigure`, `spring-web` and no platform module |
| Old package | `git grep -c 'com\.shopify\.sdk'` | Only `CHANGELOG.md` (1) and `claudedocs/01`, `02`, `03` (12) |
| Core without Spring | `./gradlew :core:dependencyInsight --dependency org.springframework --configuration runtimeClasspath` | "No dependencies matching given input were found". The report of `:core:dependencies` shows Reactor 3.7.19, Reactor Netty 1.2.18, Netty 4.1.135, Jackson 2.21.4, SLF4J 2.0.18 |
| Live tests | `./gradlew :shopify:liveTest :cafe24:liveTest` | Both SKIPPED: no credentials are configured |

No publish task was run.

## 5. Where the design was wrong or impossible, and what was done instead

1. **`JacksonConfiguration` stays in `shopify`** (7.1 sends it to the starter). It is a plain class without
   Spring, and five tests of the `shopify` module build their mapper with it. `T1a` moves it to `core.json`.
2. **`SessionCleanupSchedulingTest` and `ShopifyObjectMapperIsolationTest` stay in `shopify`** (7.3 lists the
   first under the starter). The first uses package-private members of `InMemorySessionStore`; the second needs
   `TestApplication` in the Shopify root package to component-scan the services. `JacksonConfigurationTest`
   stays with its class.
3. **The `shopify` tests depend on the starter.** The 125 integration tests start the SDK through
   `ShopifyAutoConfiguration`, which is now in the starter, and the starter compiles against `shopify`. Gradle
   accepts this because no task depends on itself (`shopify:test` → `starter:jar` → `shopify:jar`). It ends
   when `SH-AD` rewrites the Shopify tests.
4. **The starter's sub-packages are fixed by the imports file.** Section 9.2 gives each `-AD` Task
   `starter/<platform>/`, so the four class names in the imports file are
   `…starter.shopify.ShopifyAutoConfiguration`, `…starter.shoplineglobal.ShoplineGlobalAutoConfiguration`,
   `…starter.shoplineasia.ShoplineAsiaAutoConfiguration`, `…starter.cafe24.Cafe24AutoConfiguration`. The later
   Tasks must keep these names. `WebhookController` is in `…starter.webhook`, which belongs to `ST`.
5. **The three new auto-configurations test for a class that does not exist yet**: `@ConditionalOnClass(name =
   "io.github.astroryan.commerce.shoplineglobal.ShoplineGlobal")`, `….shoplineasia.ShoplineAsia`,
   `….cafe24.Cafe24`, the entry classes of section 2.3. The `-RT` Tasks must create the entry classes under
   exactly these names.
6. **`ShopifyAutoConfiguration` has no `@ConditionalOnClass`.** It was not added, because the Task forbids
   behaviour changes. With `shopify` as `compileOnly`, an application that has the starter, sets `shopify.*`
   and lacks `commerce-sdk-shopify` fails with `NoClassDefFoundError`. `ST` or `SH-AD` should add the guard.
7. **Evidence "`publishToMavenLocal` produces six artifacts"** was replaced by the jars and the generated POMs,
   as the Task says.
8. **No dependency was removed** (7.2 lets `T0` and `T1a` decide by compiling). No main class imports
   `graphql.*`, `okhttp3.*`, `org.bouncycastle.*`, `org.apache.commons.lang3.*` or `jakarta.validation.*`;
   `spring-boot-starter-web` is needed only by `WebhookController`, which is now in the starter. All of them
   are still declared in `shopify/build.gradle`, so that an application gets the same classpath as before.
   Removing them is one line each for `T1a`.
9. **`core` already declares its third-party dependencies** (2.1) and the test-fixtures dependencies JUnit and
   AssertJ, because `T1b` works in `core` and does not own `core/build.gradle`. The test fixtures are excluded
   from publication: published, they put JUnit and AssertJ into the core's POM as optional dependencies.
10. **The core's POM imports the `spring-boot-dependencies` BOM** in `dependencyManagement`, as the old POM
    did. It supplies versions only; the dependency list and the runtime classpath have no Spring artifact.
11. **`build-logic/build.gradle` has no owner after `T0`**, and `T2` (OpenAPI Generator) and `SH-GEN` (GraphQL
    generator) each need to add a dependency to it. It already has JUnit for their tests. The coordinator should
    name one owner or let both append one line.

## 6. Working rules: where this Task did not follow them

- `git mv` does not create parent directories and `Write` creates a directory only together with a file. The
  six empty target directories were created by a second script that only calls `os.makedirs`:
  `t0_make_dirs.py` in the scratchpad directory above.
- During the first reading of the code a few shell commands used `cat`, `grep`, `sort` and a loop. They only
  read files.

## 7. Not verified

- Publishing: no publish task was run, so signing, the empty javadoc jar and the upload are untested. The
  javadoc jar is built only by the publish tasks, not by `assemble`.
- `liveTest` was run only without credentials (skipped). No test has the tag `live` yet.
- `./gradlew javadoc` was not run.
- The workflows under `.github/`, `scripts/deploy-maven-central.sh`, `PUBLISHING.md`, `README.md` and
  `TEST_SETUP.md` still describe one module and the artifact `shopify-spring-sdk` (for example
  `build/reports/tests/test/` in `ci.yml`). They belong to `REL` and were not edited, except for the package
  name in `README.md` and `TEST_SETUP.md`.
- An application that consumes the published jars was not built; the POMs were read, not resolved.
- The baseline counts at `5b27380` (160 and 125) were taken from the Task and not measured again.
- Left on disk and not tracked by Git: the empty directories `src/main/java/com/shopify` and
  `src/test/java/com/shopify`, and the old root `build/` and `bin/`. They can be deleted.
