# Publishing

How commerce-sdk is published to Maven Central. This file replaces the former Maven Central and GPG
setup guides.

## What is published

Six artifacts, always together and with one version (`version` in `gradle.properties`):

| Artifact | Module directory | Depends on (in its POM) |
| - | - | - |
| `io.github.astroryan:commerce-sdk-core` | `core/` | Reactor, Reactor Netty, Jackson, SLF4J API |
| `io.github.astroryan:commerce-sdk-shopify` | `shopify/` | `commerce-sdk-core`, JJWT |
| `io.github.astroryan:commerce-sdk-shopline-global` | `shopline-global/` | `commerce-sdk-core` |
| `io.github.astroryan:commerce-sdk-shopline-asia` | `shopline-asia/` | `commerce-sdk-core` |
| `io.github.astroryan:commerce-sdk-cafe24` | `cafe24/` | `commerce-sdk-core` |
| `io.github.astroryan:commerce-sdk-spring-boot-starter` | `spring-boot-starter/` | `commerce-sdk-core`, `spring-boot-autoconfigure`, `spring-web` |

- Each artifact has a jar, a sources jar, a Javadoc jar, a POM and Gradle module metadata. The jar and
  the sources jar of a platform module contain the generated native clients as well as the hand-written code.
- The starter names no platform module in its POM: an application adds the platform modules it uses.
- Not published: `build-logic` (the Gradle conventions and the two client generators), the module
  `openapi-client-test`, the schema files under `<module>/spec/`, and the contract kit (the test fixtures of
  `core`). No BOM is published; all six artifacts have the same version.
- The publication is configured in one place, the convention plugin
  `build-logic/src/main/groovy/commerce.publish.gradle`, with the
  [vanniktech maven publish plugin](https://vanniktech.github.io/gradle-maven-publish-plugin/central/).
  Uploads go to the Central Portal. OSSRH and GitHub Packages are not used.

## Checking the artifacts without publishing

```bash
./gradlew verifyRelease
```

builds the jar, sources jar, Javadoc jar, POM and module metadata of every published module, uploads
nothing, and fails when

- a publication is not `io.github.astroryan:commerce-sdk-<module>:<version>` or lacks one of the three jars;
- a POM lacks what Maven Central requires (name, description, URL, licence, developer, SCM) or names a
  dependency without a version;
- a jar holds a class outside `io.github.astroryan.commerce`, a schema file, a test fixture or a file
  that looks like credentials.

It prints the coordinates, artifacts, top-level jar entries and POM dependencies of each module. CI runs it
on every push.

## Gradle tasks that publish

| Task | What it does |
| - | - |
| `./gradlew publishToMavenLocal` | Installs the six artifacts into `~/.m2`. Uploads nothing; needs no credentials. |
| `./gradlew publishToMavenCentral` | Uploads all six. A version ending in `-SNAPSHOT` goes to the Central Portal snapshot repository. Any other version becomes one deployment that waits for "Publish" at <https://central.sonatype.com/publishing/deployments>. |
| `./gradlew publishAndReleaseToMavenCentral` | Uploads a release version and releases it when its validation ends. **A release cannot be withdrawn or replaced.** |

Add `-Pversion=2.0.0-SNAPSHOT` to publish a snapshot of the committed version without editing
`gradle.properties`. Run the publishing tasks with `--no-configuration-cache`.

## Credentials

Nothing secret is in the repository, and a build, a test run and `publishToMavenLocal` need no credentials.
The publishing tasks read these Gradle properties:

| Gradle property | Value |
| - | - |
| `mavenCentralUsername` | The username of a Central Portal user token |
| `mavenCentralPassword` | The password of that user token |
| `signingInMemoryKey` | The ASCII-armored private key (`gpg --armor --export-secret-keys <KEY_ID>`) |
| `signingInMemoryKeyPassword` | The passphrase of the key |
| `signingInMemoryKeyId` | Optional: the key ID, when the export holds more than one key |

Set them as environment variables with the prefix `ORG_GRADLE_PROJECT_` (for example
`ORG_GRADLE_PROJECT_mavenCentralUsername`), or in `~/.gradle/gradle.properties` in your home directory.
Never pass them as `-P` arguments (they would be visible in the process list and the shell history) and
never put them into a file of this repository.

Artifacts are signed when `signingInMemoryKey` (or `signing.secretKeyRingFile` for a key ring file) is
set, and not otherwise. Maven Central refuses an unsigned release, so a release upload without a key fails
at the Portal's validation, not silently.

## One-time setup

### Central Portal

1. Sign in at <https://central.sonatype.com/>. The namespace `io.github.astroryan` must be listed as
   verified under "Namespaces" for the account that publishes.
2. For snapshots: enable snapshots for the namespace (the menu of the namespace, "Enable SNAPSHOTs").
3. Create a user token ("Account", "Generate User Token"). Its username and password are the two
   `mavenCentral…` values. The token is shown once.

### Signing key

```bash
gpg --full-generate-key                                   # RSA 4096; remember the passphrase
gpg --list-secret-keys --keyid-format LONG                # the key ID
gpg --keyserver hkps://keyserver.ubuntu.com --send-keys <KEY_ID>
gpg --keyserver hkps://keys.openpgp.org --send-keys <KEY_ID>
```

Maven Central checks signatures against a public key server, so the public key must be uploaded before the
first release. Keep a backup of the private key (`gpg --export-secret-keys <KEY_ID>`) outside the repository.

### GitHub secrets

Repository settings, "Secrets and variables", "Actions":

| Secret | Value |
| - | - |
| `MAVEN_CENTRAL_USERNAME` | Username of the user token |
| `MAVEN_CENTRAL_PASSWORD` | Password of the user token |
| `GPG_PRIVATE_KEY` | The armored private key, Base64 encoded in one line: `gpg --armor --export-secret-keys <KEY_ID> \| base64 \| tr -d '\n'` |
| `GPG_PASSPHRASE` | The passphrase of the key |
| `GPG_KEY_ID` | Optional: the key ID (the last 8 characters) |

## Publishing from GitHub Actions

`.github/workflows/publish.yml` ("Publish to Maven Central") is started by hand ("Run workflow"). No
push, merge or tag publishes anything.

| Input | Meaning |
| - | - |
| `kind` = `snapshot` | Uploads `<version>-SNAPSHOT` of the committed version |
| `kind` = `release`, `version` | Uploads the committed version. `version` must repeat it exactly; a `-SNAPSHOT` version and a version whose tag `v<version>` exists are refused |
| `automatic_release` | Release only. Off: the deployment waits for "Publish" in the Portal. On: it is released when its validation ends |

The workflow builds and tests on JDK 17, runs `verifyRelease`, uploads, and for a release creates a
**draft** GitHub release with the tag `v<version>` whose notes are the version's section of `CHANGELOG.md`
(`.github/scripts/generate-release-notes.sh`). Publish the draft after the artifacts are public.

`.github/workflows/ci.yml` builds and tests every push to `main` and every pull request on JDK 17 and
JDK 25. It publishes nothing.

## Publishing from a workstation

```bash
export ORG_GRADLE_PROJECT_mavenCentralUsername=...
export ORG_GRADLE_PROJECT_mavenCentralPassword=...
export ORG_GRADLE_PROJECT_signingInMemoryKey="$(gpg --armor --export-secret-keys <KEY_ID>)"
export ORG_GRADLE_PROJECT_signingInMemoryKeyPassword=...

./gradlew clean build integrationTest verifyRelease
./gradlew publishToMavenCentral --no-configuration-cache          # upload; "Publish" in the Portal releases it
```

## Release checklist

1. `version` in `gradle.properties` is the version to release and does not end in `-SNAPSHOT`.
2. `CHANGELOG.md` has a section `## [<version>]`; the README's status section is true for this version.
3. `./gradlew clean build integrationTest` and `./gradlew javadoc verifyRelease` pass, and CI is green on
   JDK 17 for the commit.
4. Upload without automatic release. In the Portal, open the deployment: it must be "Validated" and list
   six components, each with `.jar`, `-sources.jar`, `-javadoc.jar`, `.pom`, `.module` and their signatures.
5. Press "Publish". The artifacts appear on Maven Central within about half an hour.
6. Publish the draft GitHub release.
7. Resolve the release from an empty project (the starter plus one platform module) before announcing it.

**The first time**, do a dry run before step 4: publish a snapshot (`kind` = `snapshot`) and resolve it from
an empty project with the repository `https://central.sonatype.com/repository/maven-snapshots/`; and run
`./gradlew publishToMavenLocal` and look at `~/.m2/repository/io/github/astroryan/`.

## Troubleshooting

- **401 or 403 from the Central Portal**: the credentials must be a user token generated at
  central.sonatype.com, not the login of the account.
- **Signature validation fails**: the public key is not on a key server yet, or `signingInMemoryKey` is
  not the ASCII-armored export of the private key. In GitHub, `GPG_PRIVATE_KEY` must be that export
  Base64 encoded.
- **A version cannot be published twice**: Maven Central releases are immutable. Raise the version.
- **A published release has a critical defect**: it cannot be withdrawn. Publish a fixed patch version
  and name the defective version in `CHANGELOG.md`.
