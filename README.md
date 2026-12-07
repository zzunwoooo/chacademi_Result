# 데미지 공유 엔더런 런처 배포 정보 (distribution)

런처가 읽는 주소: `https://raw.githubusercontent.com/zzunwoooo/chacademi_Result/refs/heads/claude/endrun-launcher-distro/distribution.json`

- 서버 주소 바꾸기: `tools/endrun.json` 의 `address` 수정 → `perl tools/build_distro.pl` → 커밋/푸시 (런처 다시 빌드할 필요 없음)
- UI 모드 업데이트: `mods/` 의 jar 를 새 것으로 바꾸고 → `perl tools/build_distro.pl` → 커밋/푸시 (MD5 가 바뀌면 런처가 알아서 새로 받음)
- 처음 한 번만 까는 파일: `files/options.txt`, `files/servers.dat` (서버 하나, 리소스팩 자동 허용)
- 런처 자동 업데이트 목록: `launcher/latest.yml`
- 런처 소스: `claude/endrun-launcher` 브랜치
