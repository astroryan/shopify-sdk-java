#!/bin/sh

# Writes the notes of a GitHub release to standard output: the coordinates of the six artifacts and
# the section of CHANGELOG.md for the version.
# Usage: .github/scripts/generate-release-notes.sh <version> > release-notes.md

set -eu

if [ "$#" -ne 1 ]; then
    echo "usage: $0 <version>" >&2
    exit 2
fi
VERSION=$1

cd "$(dirname "$0")/../.."

# from the heading "## [<version>]" to the next heading of the same level
SECTION=$(awk -v version="$VERSION" '
    index($0, "## [" version "]") == 1 { found = 1; next }
    found && index($0, "## [") == 1 { exit }
    found { print }
' CHANGELOG.md)

if [ -z "$SECTION" ]; then
    echo "CHANGELOG.md has no section \"## [$VERSION]\"" >&2
    exit 1
fi

cat << EOF
## commerce-sdk $VERSION

| Artifact | For |
| - | - |
| \`io.github.astroryan:commerce-sdk-core:$VERSION\` | The unified API and the shared runtime (comes with every platform module) |
| \`io.github.astroryan:commerce-sdk-shopify:$VERSION\` | Shopify |
| \`io.github.astroryan:commerce-sdk-shopline-global:$VERSION\` | SHOPLINE global (\`*.myshopline.com\`) |
| \`io.github.astroryan:commerce-sdk-shopline-asia:$VERSION\` | SHOPLINE Asia (\`*.shoplineapp.com\`) |
| \`io.github.astroryan:commerce-sdk-cafe24:$VERSION\` | Cafe24 |
| \`io.github.astroryan:commerce-sdk-spring-boot-starter:$VERSION\` | Spring Boot auto-configuration and the webhook endpoint |

See the [README](https://github.com/astroryan/shopify-sdk-java/blob/v$VERSION/README.md) for which to depend on,
and [MIGRATION.md](https://github.com/astroryan/shopify-sdk-java/blob/v$VERSION/MIGRATION.md) when coming from
version 1.x of the Shopify-only SDK.

## Changes
$SECTION
EOF
