# GPG 키 설정 가이드

## 1. GPG 키 생성

### 새 키 생성
```bash
gpg --full-generate-key
```

설정 과정:
1. **키 종류**: (1) RSA and RSA 선택
2. **키 크기**: 4096 비트 권장
3. **유효기간**: 0 (무제한) 또는 2y (2년)
4. **사용자 정보**:
   - 실명 입력
   - 이메일 주소 (GitHub 이메일과 동일 권장)
5. **Passphrase**: 강력한 비밀번호 설정 (꼭 기억!)

## 2. 키 정보 확인

### Key ID 확인
```bash
# 8자리 SHORT 형식 (Maven Central용)
gpg --list-secret-keys --keyid-format SHORT

# 출력 예시:
# sec   rsa4096/12345678 2024-01-01 [SC]
#                ^^^^^^^^ 이 8자리가 Key ID

# 16자리 LONG 형식
gpg --list-secret-keys --keyid-format LONG
```

### 키 세부정보 확인
```bash
# 특정 키의 상세 정보
gpg --edit-key YOUR_KEY_ID
> showpref
> quit
```

## 3. 공개키 배포

### 키 서버에 업로드
```bash
# Ubuntu 키서버 (가장 안정적)
gpg --keyserver hkps://keyserver.ubuntu.com --send-keys YOUR_KEY_ID

# OpenPGP 키서버
gpg --keyserver hkps://keys.openpgp.org --send-keys YOUR_KEY_ID

# 업로드 확인
gpg --keyserver hkps://keyserver.ubuntu.com --search-keys YOUR_EMAIL
```

## 4. GitHub Secrets 설정

### GPG_PRIVATE_KEY 생성
```bash
# Linux
gpg --armor --export-secret-keys YOUR_KEY_ID | base64 -w 0 > gpg-private-key.txt

# macOS
gpg --armor --export-secret-keys YOUR_KEY_ID | base64 > gpg-private-key.txt

# 파일 내용을 복사하여 GitHub Secret에 추가
cat gpg-private-key.txt

# 보안을 위해 파일 삭제
rm gpg-private-key.txt
```

### GitHub에 추가할 Secrets
1. `GPG_KEY_ID`: 8자리 키 ID (예: 12345678)
2. `GPG_PASSPHRASE`: 키 생성 시 설정한 비밀번호
3. `GPG_PRIVATE_KEY`: 위에서 생성한 base64 문자열
4. `OSSRH_USERNAME`: Sonatype 사용자명
5. `OSSRH_PASSWORD`: Sonatype 비밀번호

## 5. 문제 해결

### Passphrase를 잊어버린 경우
```bash
# 새 키를 생성해야 합니다
gpg --full-generate-key

# 이전 키 삭제 (선택사항)
gpg --delete-secret-keys OLD_KEY_ID
gpg --delete-keys OLD_KEY_ID
```

### 키 백업
```bash
# 개인키 백업
gpg --export-secret-keys YOUR_KEY_ID > private-key-backup.gpg

# 공개키 백업
gpg --export YOUR_KEY_ID > public-key-backup.gpg

# 복원
gpg --import private-key-backup.gpg
gpg --import public-key-backup.gpg
```

### 키 신뢰도 설정
```bash
gpg --edit-key YOUR_KEY_ID
> trust
> 5 (ultimate trust)
> quit
```

## 6. 로컬 테스트

### 서명 테스트
```bash
# 테스트 파일 생성
echo "test" > test.txt

# 서명
gpg --detach-sign --armor test.txt

# 서명 검증
gpg --verify test.txt.asc test.txt

# 정리
rm test.txt test.txt.asc
```

## 보안 주의사항

1. **Passphrase는 절대 공유하지 마세요**
2. **개인키는 안전한 곳에 백업**
3. **공개 저장소에 개인키를 커밋하지 마세요**
4. **정기적으로 키 갱신 고려**

## 참고 링크

- [GnuPG 공식 문서](https://gnupg.org/documentation/)
- [Maven Central GPG 요구사항](https://central.sonatype.org/publish/requirements/gpg/)
- [GitHub Encrypted Secrets](https://docs.github.com/en/actions/security-guides/encrypted-secrets)