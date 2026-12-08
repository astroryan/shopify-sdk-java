# Maven Central 배포 설정 가이드

이 프로젝트는 새로운 Maven Central Portal API를 사용하여 배포합니다. (OSSRH는 2025년 6월 30일 종료)

## 사전 준비사항

### 1. Maven Central Portal 계정 및 User Token 생성
1. [Maven Central Portal](https://central.sonatype.com/)에서 계정 생성
2. Namespace `io.github.astroryan` 등록 및 승인 (완료됨 - ID: 8d31d227-69c3-4e1e-b603-628b7051d949)
3. Account → View Account → User Token 생성
4. Username과 Password 저장 (토큰 형태로 제공됨)

### 2. GPG 키 생성 및 설정

```bash
# GPG 키 생성
gpg --gen-key

# 키 ID 확인
gpg --list-secret-keys --keyid-format LONG

# 공개키를 키 서버에 업로드
gpg --keyserver keyserver.ubuntu.com --send-keys YOUR_KEY_ID
```

### 3. GitHub Secrets 설정

Repository Settings > Secrets에 다음 추가:

- `MAVEN_CENTRAL_USERNAME`: Maven Central Portal User Token의 username
- `MAVEN_CENTRAL_PASSWORD`: Maven Central Portal User Token의 password
- `GPG_KEY_ID`: GPG 키 ID (8자리)
- `GPG_PASSPHRASE`: GPG 키 비밀번호
- `GPG_PRIVATE_KEY`: ASCII-armored 개인키를 Base64 인코딩한 값 (워크플로가 디코딩해서 플러그인에 전달)
  ```bash
  gpg --armor --export-secret-keys YOUR_KEY_ID | base64
  ```

워크플로는 이 값들을 플러그인이 읽는 환경 변수로 Gradle에 전달합니다:
`ORG_GRADLE_PROJECT_mavenCentralUsername`, `ORG_GRADLE_PROJECT_mavenCentralPassword`,
`ORG_GRADLE_PROJECT_signingInMemoryKey`, `ORG_GRADLE_PROJECT_signingInMemoryKeyId`,
`ORG_GRADLE_PROJECT_signingInMemoryKeyPassword`.

## 배포 방법

릴리즈인지 스냅샷인지는 `build.gradle`의 `version`이 결정합니다 (`-SNAPSHOT`으로 끝나면 스냅샷).
Gradle 태스크는 `publishToMavenCentral`(업로드; 릴리즈는 Portal에서 "Publish"를 눌러야 공개됨)과
`publishAndReleaseToMavenCentral`(업로드 후 자동 공개)입니다. OSSRH/S01 태스크는 없습니다.

### 릴리즈 배포
```bash
# GitHub Actions > Publish to Maven Central 실행
# Release type: release
# Version: 1.2.0
```

### 스냅샷 배포
```bash
# GitHub Actions > Publish to Maven Central 실행
# Release type: snapshot
# Version: 1.2.1
```

### 로컬에서 배포 (scripts/deploy-maven-central.sh)

비밀 값은 환경 변수로만 전달합니다. `-P` 같은 명령줄 인자로 넘기지 마세요.

```bash
export MAVEN_CENTRAL_USERNAME=...   # User Token의 username
export MAVEN_CENTRAL_PASSWORD=...   # User Token의 password
export GPG_SIGNING_KEY="$(gpg --armor --export-secret-keys YOUR_KEY_ID)"
export GPG_PASSPHRASE=...
# export GPG_KEY_ID=...             # 선택

./scripts/deploy-maven-central.sh snapshot   # version이 -SNAPSHOT으로 끝나야 함
./scripts/deploy-maven-central.sh release    # version이 -SNAPSHOT으로 끝나지 않아야 함
```

- 인자가 `build.gradle`의 `version`과 맞지 않으면 실행을 거부합니다. 스크립트는 version을 바꾸지 않습니다.
- 필요한 환경 변수가 없으면 그 이름을 알려주고 종료합니다.
- 릴리즈는 업로드까지만 합니다. 검증이 끝나면
  [Deployments](https://central.sonatype.com/publishing/deployments)에서 "Publish"를 누릅니다.

## 의존성 추가 방법

### Maven
```xml
<dependency>
    <groupId>io.github.astroryan</groupId>
    <artifactId>shopify-spring-sdk</artifactId>
    <version>1.2.0</version>
</dependency>
```

### Gradle
```gradle
implementation 'io.github.astroryan:shopify-spring-sdk:1.2.0'
```

## 배포 확인

- Maven Central Portal: [https://central.sonatype.com/](https://central.sonatype.com/)
- 배포된 아티팩트: [https://central.sonatype.com/search?q=io.github.astroryan](https://central.sonatype.com/search?q=io.github.astroryan)

## 주의사항

1. **groupId 변경**: `com.shopify` → `io.github.astroryan`
   - Maven Central은 도메인 소유권 검증 필요
   - GitHub 사용자명 기반 groupId 사용

2. **첫 배포 후**: 
   - Maven Central Portal의 Deployments에서 배포 상태 확인
   - 검증은 자동. 공개는 `publishAndReleaseToMavenCentral`이면 자동, `publishToMavenCentral`이면 "Publish"를 눌러야 함

3. **User Token 보안**:
   - Token은 한 번만 표시되므로 안전하게 보관
   - GitHub Secrets에 저장 권장

4. **Vanniktech Maven Publish Plugin**:
   - 새로운 Central Portal API를 지원하는 플러그인 사용
   - 자동 릴리즈 및 서명 기능 포함
   - OSSRH 대신 Central Portal 직접 연동
   - GitHub Packages 설정은 `build.gradle`에서 주석 처리되어 있어 해당 태스크는 없음 (PUBLISHING.md 참고)