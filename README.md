# 펜리르 테스트 런처 배포 정보 (distribution)

런처가 읽는 주소: `https://raw.githubusercontent.com/zzunwoooo/chacademi_Result/refs/heads/claude/fenrir-launcher-distro/distribution.json`

- 우리 모드 올리기: `mods/` 의 옛 `fenrir-test-*.jar` 를 지우고 새 jar 를 넣음 → `perl tools/build_distro.pl` → 커밋/푸시
- 서버 주소: `tools/fenrir.json` 의 `address`
- 처음 한 번만 까는 파일: `files/options.txt`, `files/servers.dat`
- 런처 소스: `claude/fenrir-launcher` 브랜치
