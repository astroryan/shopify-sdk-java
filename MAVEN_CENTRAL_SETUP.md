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
- `GPG_PRIVATE_KEY`: Base64 인코딩된 GPG 개인키
  ```bash
  gpg --export-secret-keys YOUR_KEY_ID | base64
  ```

## 배포 방법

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
   - Maven Central Portal에서 배포 상태 확인
   - 자동으로 검증 및 배포 진행
   - 배포 완료까지 약 30분 소요

3. **User Token 보안**:
   - Token은 한 번만 표시되므로 안전하게 보관
   - GitHub Secrets에 저장 권장

4. **Vanniktech Maven Publish Plugin**:
   - 새로운 Central Portal API를 지원하는 플러그인 사용
   - 자동 릴리즈 및 서명 기능 포함
   - OSSRH 대신 Central Portal 직접 연동