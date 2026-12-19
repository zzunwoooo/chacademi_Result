# 하루네 연대책임 다이아서버 (복난감, 2026-12-23)

- `plugin/` : 서버 플러그인 HaruneDiamond (Paper 1.21.4). 빌드에 필요한 남의 jar 는 저장소에 넣지 않음 → `plugin/libs/` 에 donation-bukkit-2.0.2.jar, Citizens-2.0.37-b3725.jar 를 넣고 `gradle build`.
- `mod/` : 클라이언트 화면 모드 harune-ui (Fabric 1.21.4). 미리보기 그림은 `mod/tools/Preview.java`.
- `art/` : 코덱스로 뽑은 아이콘·칭호 배지를 게임용으로 다듬는 도구.
- 서버: 호스팅 `C:\Chacademi\harune` (게임 25900, 리소스팩 8174).
- 런처: 소스 `claude/harune-launcher`, 배포 목록 `claude/harune-launcher-distro`, 릴리스 `harune-launcher-1.0.0`.
