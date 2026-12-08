#!/bin/bash

# Maven Central 배포 스크립트 (Central Portal, vanniktech maven publish 플러그인)
# 사용법: ./scripts/deploy-maven-central.sh release|snapshot
#
# build.gradle 의 version 과 인자가 맞아야 실행됩니다.
#   release  : version 이 -SNAPSHOT 으로 끝나지 않아야 함
#   snapshot : version 이 -SNAPSHOT 으로 끝나야 함
#
# 필요한 환경 변수 (비밀 값은 명령줄 인자로 넘기지 않습니다):
#   MAVEN_CENTRAL_USERNAME  Central Portal User Token 의 username
#   MAVEN_CENTRAL_PASSWORD  Central Portal User Token 의 password
#   GPG_SIGNING_KEY         ASCII-armored 개인키 (gpg --armor --export-secret-keys <KEY_ID> 의 출력)
#   GPG_PASSPHRASE          개인키 비밀번호
#   GPG_KEY_ID              (선택) 서명에 쓸 키 ID. 키 파일에 키가 여러 개일 때만 필요
#
# 스크립트는 이 값들을 플러그인이 읽는 ORG_GRADLE_PROJECT_ 환경 변수로 Gradle 에 전달합니다.

set -eu

usage() {
    echo "사용법: $0 release|snapshot" >&2
    exit 2
}

fail() {
    echo "❌ $1" >&2
    exit 1
}

[ "$#" -eq 1 ] || usage
DEPLOY_TYPE=$1

cd "$(dirname "$0")/.."

VERSION=$(sed -n "s/^version = '\(.*\)'.*$/\1/p" build.gradle | head -n 1)
[ -n "$VERSION" ] || fail "build.gradle 에서 version 을 찾지 못했습니다."

case "$DEPLOY_TYPE" in
    release)
        case "$VERSION" in
            *-SNAPSHOT) fail "release 를 요청했지만 build.gradle 의 version 은 '$VERSION' 입니다. -SNAPSHOT 을 뗀 뒤 다시 실행하세요." ;;
        esac
        ;;
    snapshot)
        case "$VERSION" in
            *-SNAPSHOT) ;;
            *) fail "snapshot 을 요청했지만 build.gradle 의 version 은 '$VERSION' 입니다. version 이 -SNAPSHOT 으로 끝나야 합니다." ;;
        esac
        ;;
    *)
        usage
        ;;
esac

MISSING=""
[ -n "${MAVEN_CENTRAL_USERNAME:-}" ] || MISSING="$MISSING MAVEN_CENTRAL_USERNAME"
[ -n "${MAVEN_CENTRAL_PASSWORD:-}" ] || MISSING="$MISSING MAVEN_CENTRAL_PASSWORD"
[ -n "${GPG_SIGNING_KEY:-}" ] || MISSING="$MISSING GPG_SIGNING_KEY"
[ -n "${GPG_PASSPHRASE:-}" ] || MISSING="$MISSING GPG_PASSPHRASE"
if [ -n "$MISSING" ]; then
    fail "환경 변수가 설정되지 않았습니다:$MISSING (설명은 이 스크립트 머리말과 MAVEN_CENTRAL_SETUP.md 참고)"
fi

echo "🚀 Maven Central 배포 시작"
echo "📦 Group: io.github.astroryan"
echo "📦 Artifact: shopify-spring-sdk"
echo "📦 Version: $VERSION"
echo "📦 Type: $DEPLOY_TYPE"
echo ""

echo "🧪 테스트 실행 중..."
./gradlew clean test
echo "✅ 테스트 통과"

# 플러그인이 문서화한 이름. 환경 변수로만 전달하므로 값이 프로세스 목록이나 셸 기록에 남지 않습니다.
export ORG_GRADLE_PROJECT_mavenCentralUsername="$MAVEN_CENTRAL_USERNAME"
export ORG_GRADLE_PROJECT_mavenCentralPassword="$MAVEN_CENTRAL_PASSWORD"
export ORG_GRADLE_PROJECT_signingInMemoryKey="$GPG_SIGNING_KEY"
export ORG_GRADLE_PROJECT_signingInMemoryKeyPassword="$GPG_PASSPHRASE"
if [ -n "${GPG_KEY_ID:-}" ]; then
    export ORG_GRADLE_PROJECT_signingInMemoryKeyId="$GPG_KEY_ID"
fi

echo "📤 Central Portal 로 배포 중..."
./gradlew publishToMavenCentral

echo "✅ 업로드 성공!"
echo ""
echo "📋 다음 단계:"
if [ "$DEPLOY_TYPE" = "snapshot" ]; then
    echo "   SNAPSHOT 버전이 Central Portal 스냅샷 저장소에 배포되었습니다."
    echo "   저장소: https://central.sonatype.com/repository/maven-snapshots/"
else
    echo "   1. https://central.sonatype.com/publishing/deployments 에 로그인"
    echo "   2. 업로드된 deployment 의 검증(Validated) 완료 확인"
    echo "   3. 'Publish' 버튼 클릭"
    echo "   4. Maven Central 동기화 대기"
    echo "   5. 확인: https://central.sonatype.com/artifact/io.github.astroryan/shopify-spring-sdk"
fi
