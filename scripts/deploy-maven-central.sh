#!/bin/bash

# Maven Central 배포 스크립트
# 사용법: ./scripts/deploy-maven-central.sh [release|snapshot]

set -e

DEPLOY_TYPE=${1:-snapshot}
VERSION=$(grep "version = " build.gradle | cut -d "'" -f 2)

echo "🚀 Maven Central 배포 시작"
echo "📦 Group: io.github.astroryan"
echo "📦 Artifact: shopify-spring-sdk"
echo "📦 Version: $VERSION"
echo "📦 Type: $DEPLOY_TYPE"
echo ""

# GPG 설정 확인
if [ -z "$GPG_KEY_ID" ] || [ -z "$GPG_PASSPHRASE" ]; then
    echo "❌ GPG 환경 변수가 설정되지 않았습니다."
    echo "필요한 환경 변수:"
    echo "  - GPG_KEY_ID"
    echo "  - GPG_PASSPHRASE"
    exit 1
fi

# Maven Central 자격 증명 확인
if [ -z "$MAVEN_CENTRAL_USERNAME" ] || [ -z "$MAVEN_CENTRAL_PASSWORD" ]; then
    echo "❌ Maven Central 환경 변수가 설정되지 않았습니다."
    echo "필요한 환경 변수:"
    echo "  - MAVEN_CENTRAL_USERNAME (User Token의 username)"
    echo "  - MAVEN_CENTRAL_PASSWORD (User Token의 password)"
    exit 1
fi

# 테스트 실행
echo "🧪 테스트 실행 중..."
./gradlew clean test

if [ $? -ne 0 ]; then
    echo "❌ 테스트 실패"
    exit 1
fi

echo "✅ 테스트 통과"

# 배포
echo "📤 Maven Central로 배포 중..."
# Export the signing key
GPG_SIGNING_KEY=$(gpg --armor --export-secret-keys "$GPG_KEY_ID")

./gradlew publishShopifySdkPublicationToOSSRHRepository \
    -PmavenCentralUsername="$MAVEN_CENTRAL_USERNAME" \
    -PmavenCentralPassword="$MAVEN_CENTRAL_PASSWORD" \
    -PsigningKeyId="$GPG_KEY_ID" \
    -PsigningPassword="$GPG_PASSPHRASE" \
    -PsigningKey="$GPG_SIGNING_KEY" \
    --info

if [ $? -eq 0 ]; then
    echo "✅ 배포 성공!"
    echo ""
    echo "📋 다음 단계:"
    if [[ "$VERSION" == *"SNAPSHOT"* ]]; then
        echo "   SNAPSHOT 버전이 배포되었습니다."
        echo "   확인: https://s01.oss.sonatype.org/content/repositories/snapshots/io/github/astroryan/shopify-spring-sdk/"
    else
        echo "   1. https://s01.oss.sonatype.org 에 로그인"
        echo "   2. 'Staging Repositories'에서 io.github.astroryan 찾기"
        echo "   3. 'Close' 버튼 클릭 후 검증 대기"
        echo "   4. 검증 완료 후 'Release' 버튼 클릭"
        echo "   5. Maven Central 동기화 대기 (10분-2시간)"
        echo "   6. 확인: https://central.sonatype.com/artifact/io.github.astroryan/shopify-spring-sdk"
    fi
else
    echo "❌ 배포 실패"
    exit 1
fi