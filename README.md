# 도아죠 방울술래잡기 런처 배포 정보 (distribution)

런처가 읽는 주소: `https://raw.githubusercontent.com/zzunwoooo/chacademi_Result/refs/heads/claude/belltag-launcher-distro/distribution.json`

- 서버 주소 바꾸기: `tools/belltag.json` 의 `address` 수정 → `perl tools/build_distro.pl` → 커밋/푸시 (런처 다시 빌드할 필요 없음)
- 최적화 모드: `mods/linring-opt-<버전>.jar` 를 넣고 `perl tools/build_distro.pl` (옛 판 jar 는 지울 것)
- 처음 한 번만 까는 파일: `files/options.txt`, `files/servers.dat` (서버 하나, 리소스팩 자동 허용)
- 런처 자동 업데이트 목록: `launcher/latest.yml`
- 런처 소스: `claude/belltag-launcher` 브랜치
