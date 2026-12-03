# 다비 행성 런처

다비 행성 서버(마인크래프트 1.21.4, Fabric) 전용 실행기. 모드·리소스팩·쉐이더를 자동으로 받아 준다.

- 바탕: 사이렌 런처(`claude/build-launcher`, 0978e4a) → 린코 → 무한의 탑 → 차카데미 런처 → 공개 Helios Launcher (dscalzi/HeliosLauncher, MIT). `LICENSE.txt`, `THIRD-PARTY-NOTICES.md` 참고.
- 배포 목록: `claude/dabi-launcher-distro` 브랜치의 `distribution.json` (주소는 `app/assets/js/distromanager.js`).
- 런처 업데이트 목록: 같은 브랜치의 `launcher/latest.yml` (새 판이 있으면 초록 알림).
- 저장 폴더: `%APPDATA%\.dabi-launcher`, 로그인 정보 `%APPDATA%\Dabi Launcher` (다른 런처와 따로).
- 게임을 켜면 다비 행성 입구(프록시)로 바로 접속한다.

## 빌드 (호스팅)
node 22 + 차카데미 런처 빌드에 쓰던 `node_modules` 를 그대로 쓴다.

```
node tools/patch-helios-retry.cjs
node node_modules/electron-builder/cli.js --win nsis --x64 --publish never
```

결과: `dist/Dabi-Launcher-setup-<버전>.exe`
