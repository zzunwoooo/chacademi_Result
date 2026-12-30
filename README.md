# 나니 새해 일출 런처 배포 정보 (distribution)

런처가 읽는 주소: `https://raw.githubusercontent.com/zzunwoooo/chacademi_Result/refs/heads/claude/sunrise-launcher-distro/distribution.json`

- 우리 모드 올리기: `mods/` 의 옛 `nani-sunrise-*.jar` 를 지우고 새 jar 를 넣음 → `perl tools/build_distro.pl` → 커밋/푸시 (jar 가 없으면 도구가 멈춤, 미리보기는 `--draft`)
- 서버 주소: `tools/sunrise.json` 의 `address`
- 쉐이더 값: `files/shaderpacks/ComplementaryUnbound_r5.10.1.zip.txt` 를 고치고 다시 생성. `shaderSettingsAlways` 가 true 면 켤 때마다 이 값으로 맞춤, false 면 처음 한 번만
- 쉐이더와 공식 모드는 모드린스 주소에서 바로 받음 (`tools/modrinth.json`). 쉐이더 파일을 이 저장소에 올리지 말 것
- 처음 한 번만 까는 파일: `files/options.txt`, `files/servers.dat`, `files/config/iris.properties`
- 런처 소스: `claude/sunrise-launcher` 브랜치
