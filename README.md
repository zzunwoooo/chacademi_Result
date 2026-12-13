# 다비 좀비 서바이벌 런처 배포 목록

런처(`claude/zomboid-launcher`)가 읽는 `distribution.json` 과 전용 파일. 서버 = 저쪽 211.53.196.235:25870 (ZSurvival 홍보 촬영 서버), 자동 접속.

- `mods/` 전용 모드 (`<이름>-<버전>.jar`, 이름에 `+` 금지). 지금은 `zsurvival-client` (쿼터뷰 카메라·소리 표시·공황 연출)
- `files/` 설정 원본 (options.txt = 한국어, 쉐이더 옵션, client-defaults.json = 판마다 한 번 쉐이더 켜기). `files/h/` 는 스크립트가 만드는 해시 이름 사본
- `tools/base-siren.json` 바탕 목록 (사이렌 런처 1.21.11 목록 사본: Fabric·Fabric API·Sodium·Iris·한글 패치·Continuity·쉐이더는 원래 배포 주소 그대로)
- `server-icon.png` 서버 아이콘

## 바꿀 때
1. `mods/` 의 jar 를 새 것으로 (새 것 먼저 복사 → 옛 것 삭제) 또는 `files/` 수정
2. `perl tools/build_zs.pl` → `distribution.json` 다시 만들기
3. 커밋·푸시 (raw 주소 반영까지 몇 분)
