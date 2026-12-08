# Publishing Guide - Shopify Spring SDK

How `io.github.astroryan:shopify-spring-sdk` is published. The build publishes to **Maven Central
through the Central Portal** with the
[vanniktech maven publish plugin](https://vanniktech.github.io/gradle-maven-publish-plugin/central/)
(`mavenPublishing { publishToMavenCentral(); signAllPublications() }` in `build.gradle`).

- OSSRH (`s01.oss.sonatype.org`) is not used. There is no OSSRH or S01 task in this build.
- **GitHub Packages is not configured.** Its `publishing { repositories { ... } }` block is commented
  out in `build.gradle`, so the task `publishShopifySdkPublicationToGitHubPackagesRepository` does
  not exist. To publish there as well, that block has to be restored first (it uses a different
  `artifactId` to avoid a conflict with the Central publication).

Account, namespace and key setup are described in [MAVEN_CENTRAL_SETUP.md](MAVEN_CENTRAL_SETUP.md).

## Prerequisites

- JDK 17 or higher. Gradle comes with the wrapper (`./gradlew`); no local installation is needed.
- A Central Portal user token for the namespace `io.github.astroryan`.
- A GPG key whose public part is on a key server.

## Gradle tasks

| Task | What it does |
| - | - |
| `./gradlew publishToMavenLocal` | Installs the artifacts into `~/.m2`. Uploads nothing. |
| `./gradlew publishToMavenCentral` | Signs and uploads. A version that ends in `-SNAPSHOT` goes to the Central Portal snapshot repository. Any other version becomes a deployment that waits for a manual "Publish" at <https://central.sonatype.com/publishing/deployments>. |
| `./gradlew publishAndReleaseToMavenCentral` | Signs, uploads and releases a release version without the manual step. |
| `./gradlew publishInfo` | Prints the coordinates that would be published. |

Whether a build is a snapshot or a release is decided by `version` in `build.gradle` alone.

## Credentials

The plugin reads its credentials from Gradle properties. Pass them as environment variables, never
as `-P` arguments: command-line arguments are visible in the process list and stay in the shell
history.

| Environment variable | Value |
| - | - |
| `ORG_GRADLE_PROJECT_mavenCentralUsername` | Username of the Central Portal user token |
| `ORG_GRADLE_PROJECT_mavenCentralPassword` | Password of the Central Portal user token |
| `ORG_GRADLE_PROJECT_signingInMemoryKey` | ASCII-armored private key (`gpg --armor --export-secret-keys <KEY_ID>`) |
| `ORG_GRADLE_PROJECT_signingInMemoryKeyPassword` | Passphrase of the key |
| `ORG_GRADLE_PROJECT_signingInMemoryKeyId` | Optional: the key ID, when the export holds more than one key |

Do not put these values into `gradle.properties` of the repository or into any committed file.

## Publishing from a workstation

`scripts/deploy-maven-central.sh` runs the tests and then `./gradlew publishToMavenCentral`.

```bash
export MAVEN_CENTRAL_USERNAME=...   # user token username
export MAVEN_CENTRAL_PASSWORD=...   # user token password
export GPG_SIGNING_KEY="$(gpg --armor --export-secret-keys <KEY_ID>)"
export GPG_PASSPHRASE=...
# export GPG_KEY_ID=...             # optional

./scripts/deploy-maven-central.sh snapshot   # version must end in -SNAPSHOT
./scripts/deploy-maven-central.sh release    # version must not end in -SNAPSHOT
```

The script

- requires the argument `release` or `snapshot` and **refuses to run when it does not match the
  `version` in `build.gradle`**. It does not change the version;
- stops with the names of the missing variables when one of the four required ones is not set;
- hands the values to Gradle as the `ORG_GRADLE_PROJECT_` variables above. No secret is put on a
  command line;
- for a release, uploads only. The deployment is released by pressing "Publish" at
  <https://central.sonatype.com/publishing/deployments> after its validation.

## Publishing from GitHub Actions

The workflows read the repository secrets `MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_PASSWORD`,
`GPG_PRIVATE_KEY` (the armored key, Base64 encoded), `GPG_PASSPHRASE` and `GPG_KEY_ID`, and pass
them to Gradle as the `ORG_GRADLE_PROJECT_` variables.

| Workflow | Trigger | Gradle task |
| - | - | - |
| `publish-maven-central.yml` | Manual run with a version and `release` or `snapshot` | `publishToMavenCentral` (a release waits for "Publish" in the Portal) |
| `auto-publish-snapshot.yml` | A pull request merged into `snapshot-maven-central` | `publishToMavenCentral` |
| `auto-publish-release.yml` | A pull request merged into `release-maven-central` | `publishAndReleaseToMavenCentral` |

`ci.yml` and `release.yml` still contain steps for GitHub Packages
(`publishShopifySdkPublicationToGitHubPackagesRepository`, `./gradlew publish`). They belong to the
configuration that is commented out in `build.gradle` and are not a way to publish this build.

## Release checklist

- [ ] `version` in `build.gradle` is the version to publish ([Semantic Versioning](https://semver.org/))
- [ ] `CHANGELOG.md` has a section for the version
- [ ] `./gradlew test` and `./gradlew integrationTest` pass. Both run against a local mock server
      and need no Shopify store
- [ ] `./gradlew build` passes
- [ ] `./gradlew publishToMavenLocal` produces the jar, sources jar, javadoc jar and POM
- [ ] No secret or credential is in the code or in a committed file
- [ ] After publishing: tag the commit (`git tag v<version>`, `git push origin v<version>`)

## Verification

- Deployments and their validation: <https://central.sonatype.com/publishing/deployments>
- Released artifact: <https://central.sonatype.com/artifact/io.github.astroryan/shopify-spring-sdk>
- Snapshots: repository `https://central.sonatype.com/repository/maven-snapshots/`

```gradle
dependencies {
    implementation 'io.github.astroryan:shopify-spring-sdk:<version>'
}
```

## Troubleshooting

- **401 or 403 from the Central Portal**: the credentials must be a *user token* generated at
  central.sonatype.com, not the login of the account.
- **Signature validation fails**: the public key is not on a key server yet, or
  `signingInMemoryKey` is not the ASCII-armored export of the private key.
- **A version cannot be published twice**: Maven Central releases are immutable. Raise the version.
- **A published release has a critical defect**: it cannot be withdrawn. Publish a fixed patch
  version and name the defective version in `CHANGELOG.md`.
