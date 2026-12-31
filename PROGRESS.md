# Veritas Bible 진행 기록

## 2027-01-01 - 흰 벽과 맑은 창: 중세 느낌을 걷어내고 v2.1.0 준비 (#73)

- 사용자 지적: 2.0.0이 중세·천주교 성당처럼 보임. 견본 네 화면으로 방향을 확인받고 앱 전체를 바꿈. 가지 `claude/plain-chapel`.
- 없앤 것: 뾰족한 아치, 스테인드글라스, 납선, 장미창, 돌벽. 다시 들이지 않는다.
- 새 화면 세계: 흰 회벽(`Chapel`), 참나무 틀의 네모난 창과 벽에 비친 볕(`ClearWindow`), 장 수로 나눈 창살(`Sash`), 1,189칸 통독 창(`WholeWindow`), 나무 번호판(`Carved.NumberBoard`).
- 미술: 책마다 창밖 풍경 한 장(사람·신적 존재·예배당 건물 없음). `tools/windows/bake.py`가 풍경과 빛깔을, `tools/windows/room.py`가 회벽·참나무·십자가를 굽는다. 원본은 저장소 밖 `D:\Project\_veritas-art\views`와 `room`.
- 창의 장 번호 지도(`NN.png`)를 없애고 창살을 코드로 나눔. 창 자료 15MB에서 약 7MB로 줄어듦.
- 벽 저장값(`COSMIC_NIGHT`·`SEPIA`·`LIGHT`)은 그대로. 고른 적이 없는 사람만 앱의 밝기를 따라 낮이나 저녁 벽에서 시작함(전에는 늘 밤).
- 스토어: 아이콘·피처 그래픽·스크린샷·등록 문구를 새 화면으로 바꿈.
- 통독의 지난 이레와 목표 띠도 통독 창의 풍경이 읽은 만큼 맑아지는 모양으로 바꿈.
- 기기 확인(태블릿 TB320FC): 2.0.0 시험판 위에 2.1.0을 덮어 깔아 DB 표 17개(성경 본문 31,105줄 포함)와 설정이 그대로인 것을 대조함. 세로와 가로에서 읽기(장 끝까지)·책 고르기·통독·찾기·노트·연구·설정과 벽 셋을 봄. 첫 실행 화면과 휴대전화 크기는 화면 시험의 그림으로만 확인함.
- 기기에서 보고 고친 것: 통독 창이 커서 읽은 장 수를 가리던 것, 다섯 장짜리 책의 첫 칸만 크던 것, 장 수에 따라 작은 창의 창살 색이 갈리던 것.
- 화면 넘김(태블릿, 시험판): 끊긴 프레임이 읽기 0.8%, 책 고르기 5.3%.
- 버전 `2.1.0` / versionCode `12`.

## 2026-12-31 - 예순여섯 개의 창: 화면 전면 재제작과 v2.0.0 준비 (#70)

- GitHub Issue #70 생성, 워크트리 가지 `claude/new-veritas`에서 작업.
- 미술: 책마다 창 그림 한 장(풍경·사물·빛만, 인물 얼굴과 신적 존재는 그리지 않음). `tools/windows/bake.py`가 그림의 납선을 따라 장 수만큼 유리를 나눠 `assets/windows/`에 굽는다. 원본 그림은 저장소 밖 `D:\Project\_veritas-art\windows`.
- 화면: `ui/chapel/`(돌벽 `Chapel`, 창 `GlassWindow`, 회랑 `WindowGallery`, 장미창 `RoseWindow`, 본문 짜기 `ScriptureText`)을 새로 만들고 읽기·찾기·노트·통독·설정·첫 실행·연구 화면을 그 위로 옮김.
- 아이콘: `art/icon-1024.png` 한 장에서 적응형·단색·mipmap·스토어·랜딩 아이콘을 `tools/store/icon.py`로 만듦. 예전 아이콘을 그리던 `scripts/generate_app_assets.py`는 다시 돌리면 옛 그림으로 되돌아가므로 지움.
- 글꼴: Noto Serif KR·Pretendard(둘 다 OFL)를 앱에 넣음. 저작권 표시는 설정 > 글꼴.
- 자료: DB 이름·표·스키마(v6)·SharedPreferences 이름 그대로. 읽은 장은 `veritas_bible_prefs`에 새 키로 더함(이전 버전은 장별 기록이 없어 옮길 것이 없음).
- 백업: `VB2.` 형식(AES-256-GCM, PBKDF2-HMAC-SHA256 21만 회)으로 저장. 1.8.5 형식은 파이썬으로 만든 고정 자료로 열리는지 시험함(`BackupCipherTest`).
- 성경 본문 자료(`bible.json`)는 고치지 않음. 한국어 빈 절 114개는 출처 원문과 대조하지 못해 그대로 두고 화면에서 영어 본문을 보여 줌.
- 없앤 것: 본문 자료 삭제(Purge) 단추. 하이라이트가 사라지고 연구 표시가 절에서 떨어지는데 얻는 것이 없었음.
- 연구: `StudyDetailScreen.kt` 한 파일(3천여 줄)을 본문·단계·패널로 나누고 새 화면으로 옮김. 연구 DAO의 `REPLACE`는 부모 행을 지웠다 넣으며 딸린 기록까지 지워서 `@Upsert`로 바꿈(표와 스키마는 그대로).
- 상태 보존: 읽던 자리·고른 절·쓰던 메모를 저장 상태로 옮기고, 만든 백업은 파일을 고르는 동안 ViewModel이 들고 있게 함.
- 기기 확인: 1.8.5를 시험 꼬리표로 빌드해 태블릿에 하이라이트·메모·글자 크기·낮 벽·연구(표시 셋, 잇기 하나, 답 하나)를 만든 뒤 2.0.0을 덮어 깔아, DB 표 15개(성경 본문 31,105줄 포함)가 한 줄도 다르지 않은 것을 확인함. 자료가 든 표는 일곱이고, 나머지 여덟(단락·해석·명제·개요·적용 등)은 빈 채여서 시험(`StudyMigrationTest`, `StudyBackupTest`)으로만 확인함.
- 키보드: `adjustResize`를 정하고, 글 칸이 없는 화면은 키보드를 뺀 자리(`WindowInsets.room`)로 재서 대화 상자 뒤의 창이 눌리지 않게 함.
- 보고서: 표시를 본문 순서로 놓고, 개요 깊이를 살리고, PDF에 Markdown 기호가 남지 않게 함.
- 스토어 그림: `tools/store/screenshots.py`가 화면 시험 그림에서 휴대전화 8장·태블릿 3장을 만듦. 1.x 화면 그림은 지움.
- Gradle 래퍼 9.3.1 → 9.5.1: 9.3.1은 이 PC에서 `settings.gradle.kts` 컴파일이 실패함.
- 시험 추가: `BackupCipherTest`, `BackupFileTest`, `ReadChaptersTest`, `PassageTest`, `ChapelLogicTest`(66권 장 수, 유리마다 누를 수 있는지, 벽마다 글자 대비 4.5), `ScreensTest`·`StudyScreensTest`(앱을 통째로 띄워 첫 실행부터 설정까지, 연구 아홉 단계와 본문 표시·잇기), `StudyReportTextTest`, 돌려도 자리·고른 절이 남는지, 덮어쓰지 않고 되살릴 때 뒤에 적은 연구가 남는지.
- 2027-01-01 검토 지적과 기기 확인에서 고친 것:
  - 장 끝의 '다음 장' 그림이 자리 밖으로 넘쳐 본문 끝과 '읽은 장으로 표시'를 덮던 것. `drawGlass`가 스스로 자리를 자르게 함.
  - 32절이 넘는 단락(민수기 26·33장, 신명기 4장, 여호수아 15장, 에스라 2장)에서 화면 읽기가 켜져 있으면 앱이 꺼지던 것. 한 덩어리를 24절까지로 나누고 사이는 띄우지 않음.
  - 태블릿을 돌리면 연구의 저장 전 글과 새 연구 창에서 고른 범위가 사라지던 것, 다른 탭에 다녀오면 읽던 자리가 맨 위로 가던 것.
  - 백업 파일을 쓰지 못해도 창이 닫히던 것(다 쓴 뒤에만 닫음), 백업 비밀번호가 그대로 보이던 것(가리고 눈 단추로 봄).
  - 영어만 보면서 복사하면 우리말이 복사되던 것, 가장 큰 글자에서 긴 책 이름이 낱말 가운데서 끊기던 것.
  - 표시를 빠르게 두 번 누르면 겹쳐 만들어지던 것.
- 버전 `2.0.0` / versionCode `11`. `docs/releases/v2.0.0.md`, `play_store/release_notes/v2.0.0.txt` 작성.

## 2026-12-26 - 완성도 점검 결함 수정 및 v1.8.5 릴리즈 준비 (#67)

- GitHub Issue #67 `완성도 점검 결함 수정 (v1.8.5)` 생성.
- 읽기 통계: 리더를 떠나거나 장을 바꾸기만 해도 그 장의 절 전체와 1장이 기록되던 것을 `ReadingSessionPolicy`(절당 3초, 5초 미만 제외, 같은 날 같은 장은 절 수까지만 한 번)로 바꿈. 타이머는 `repeatOnLifecycle(RESUMED)`로 화면에 보일 때만 가고, 기록은 장을 떠나기 직전·`ON_PAUSE`·탭 이탈 때 남김.
- 본문 이동: `openVerse(book, chapter, verse)` + `pendingScrollVerse`로 검색 결과·메모에서 해당 절까지 스크롤. 백업 복원 뒤 1장으로 돌아가던 것도 보던 위치 유지로 수정.
- 모두 삭제: `BibleRepository.wipeAllUserData()` 한 트랜잭션으로 메모·하이라이트·읽기 기록 삭제 + 목표 기본값. 연구 탭 자료는 대상 아님(확인 창에 명시).
- 확인 창: 메모 삭제, 성경 자료 삭제(Purge)에 추가. Purge 는 하이라이트 소실·연구 마킹 분리를 안내.
- 설정 유지: `ReaderPreferences`(글꼴 크기·본문 테마·번역 모드·마지막 책/장)를 SharedPreferences 에 저장. 탭·온보딩 단계는 `rememberSaveable`.
- 설정 화면 버전 표시를 `BuildConfig.VERSION_NAME`으로 변경(기존 `v1.0.0` 고정).
- 영어 모드: 검색·메모·통계·설정·온보딩·리더 안내 문구와 ViewModel 알림 메시지를 `LanguageManager` 키로 옮김(`LocalAppLanguage` + `tr`/`trf`). `LanguageManager` 맵은 호출마다 다시 만들지 않도록 상수로 올림. 연구 화면의 책 이름 분기도 "시스템" 언어를 `LanguageManager.isEnglish`로 따르게 함.
- 암호화 문구: 설정·온보딩·스토어 설명(`play_store/listing`)·`docs/privacy.html`을 실제 동작(메모는 앱 내장 키로 AES 암호화, 하이라이트·통계·연구 자료는 비암호화, 백업은 비밀번호 기반 AES)에 맞춤. 암호화 방식·백업 형식은 바꾸지 않음.
- 테스트 추가: `ReadingSessionPolicyTest`, `VerseItemIndexTest`, `LanguageManagerTest`(JVM), `ReaderPreferencesTest`·`BibleRepositoryTest.wipeAllUserData_*`(Robolectric).
- `app/build.gradle.kts` 버전을 `versionName 1.8.5`, `versionCode 10`으로 갱신. `docs/releases/v1.8.5.md`, `play_store/release_notes/v1.8.5.txt` 작성. `.\scripts\validate_release_version.ps1 v1.8.5` 검증 성공(`ko-KR 273/500`, `en-US 483/500`).
- 로컬 Gradle 빌드는 하지 않고 PR의 `Android CI`로 검증. 태그·GitHub Release·Play 업로드·Play Console 스토어 설명 반영은 하지 않음(머지 후 별도 진행).
- 남긴 것: 암호화 방식 자체(고정 IV·salt, PBKDF2 128회, 내장 키), `bible.json`의 한국어 빈 절 114개(실제 누락 73 + 절 번호 밀림 38 + 판본 차이 3), 연구 화면 메시지·Markdown 보고서의 한국어 고정 문구, 큰 백업의 파일 내보내기.

## 2026-12-25 - 런처 아이콘 교체 및 v1.8.4 릴리즈 준비 (#64)

- GitHub Issue #64 `런처 아이콘 교체 및 v1.8.4 릴리즈 준비` 생성.
- 새 아이콘 원본 `art/icon-1024.png`·`art/icon-512.png` 추가. 적응형 아이콘을 전경 `drawable-nodpi/ic_launcher_art.webp` + 배경색 `@color/ic_launcher_art_bg`(`#151E56`)로 바꾸고, mipmap 5개 밀도의 `ic_launcher`·`ic_launcher_round` WebP를 같은 그림으로 다시 만듦.
- 테마 아이콘(단색) 레이어 `drawable-nodpi/ic_launcher_art_mono.webp` 추가: 새 그림의 밝기를 불투명도로 옮긴 것으로, 전경과 위치·크기가 같음. 예전 단색 레이어는 예전 전경 PNG를 그대로 가리켜 안전 영역을 넘는 덩어리로 보였음.
- 더 쓰는 곳이 없는 `drawable/ic_launcher_foreground.png`·`ic_launcher_background.png` 삭제.
- GitHub Pages 랜딩 페이지 아이콘 `docs/assets/veritas-icon.png`(512×512 PNG)을 새 그림으로 교체. Play Console 등록용 `play_store/assets/`는 그대로 둠(등록정보의 아이콘을 바꿀 때 함께 교체).
- `scripts/generate_app_assets.py`는 예전 아이콘을 그리는 스크립트라 다시 실행하면 mipmap 비트맵이 예전 그림으로 돌아감(이번 작업에서는 고치지 않음).
- `app/build.gradle.kts` 버전을 `versionName 1.8.4`, `versionCode 9`로 갱신.
- `docs/releases/v1.8.4.md`, `play_store/release_notes/v1.8.4.txt` 작성: 새 아이콘과 v1.8.3 이후 릴리즈되지 않은 #62 수정을 담음. `.\scripts\validate_release_version.ps1 v1.8.4` 검증 성공(`ko-KR 265/500`, `en-US 486/500`).
- 로컬 Gradle 빌드는 하지 않고 PR의 `Android CI`(단위 테스트 + 디버그 빌드)로 검증. 태그·GitHub Release·Play 업로드는 PR 머지 후 별도 진행.

## 2026-12-03 - 데이터 손실·검색·본문 이동 결함 수정 (#62)

- GitHub Issue #62 생성.
- 성경 가져오기: 일부만 들어간 DB도 감지해 빠진 절만 이어서 채우도록 수정(기존 절·하이라이트·절 id 보존), 동시 실행은 Mutex로 직렬화.
- 백업 복원: 전체를 `withTransaction`으로 묶어 손상 백업이면 롤백(기존 메모·하이라이트·기록 유지).
- 검색: LIKE 특수문자(`%`, `_`, `\`) 이스케이프.
- 검색 결과·메모의 본문 이동이 항상 1장으로 가던 경합 수정(`selectBook(book, chapter)`).
- PR용 최소 CI `.github/workflows/android-ci.yml` 추가(testDebugUnitTest + assembleDebug, JDK 21).
- 회귀 테스트: `BibleDataLogicTest`(JVM), `BibleRepositoryTest`(Robolectric).

## 2026-11-27 - Play 업로드 CI 워크플로 추가

- GitHub Issue #60 `Play 업로드 CI 워크플로 추가` 생성.
- `.github/workflows/play-release.yml` 추가: 태그 `v*` push·수동 실행(version, dry_run) → 메타데이터 검증 → 단위 시험 → `bundleRelease` → 업로드 인증서 SHA-256 확인 → alpha 업로드 → internal 같은 versionCode 지정 → 트랙 조회.
- `tools/play-publish.ps1`: 전역 `play-publish` 스킬 스크립트 복사본(리눅스 keytool 경로 대응).
- GitHub 환경 `play`(승인자 jeiel85, `main`·`v*`만)와 환경 Secrets 5개 등록. 업로드 키는 `.keystore/veritas-bible-upload.jks` 하나(GitHub v1.8.3 APK 서명과 같은 인증서)임을 확인.
- `gradlew` 실행 권한(100755) 커밋, README에 "Play 배포" 절 추가(수동 Play Console 업로드는 CI를 못 쓸 때만).

## 2026-06-15 - v1.8.3 컴파일 검증 및 새 버전 릴리즈 준비

- GitHub Issue #58 `v1.8.3 컴파일 검증 및 새 버전 릴리즈 준비` 생성.
- 연구 상세 본문 구조 연결선 수정분(`StudyDetailScreen.kt`)에 대해 `.\gradlew.bat assembleDebug --no-daemon --stacktrace` 실행, 빌드 성공 확인.
- `app/build.gradle.kts` 버전 정보를 `versionName 1.8.3`, `versionCode 8`로 갱신.
- GitHub Release 본문 `docs/releases/v1.8.3.md`와 Play Console 릴리즈 노트 `play_store/release_notes/v1.8.3.txt` 작성.
- `.\scripts\validate_release_version.ps1 v1.8.3` 실행, Play Console 노트 길이(`ko-KR 168/500`, `en-US 329/500`) 및 릴리즈 문서 정합성 검증 성공.
- `.\scripts\export_play_console_assets.ps1 v1.8.3` 실행, release AAB 빌드 및 바탕화면 `Build` 폴더 내보내기 성공.
- 바탕화면 생성 파일: `veritas-bible-v1.8.3-vc8.aab`, `veritas-bible-v1.8.3-vc8-release-notes.txt`.
- release bundle manifest에서 `package=com.veritasbible.app`, `versionCode=8`, `versionName=1.8.3` 확인.
- 최초 `v1.8.3` 태그 GitHub Actions는 release APK 서명 단계에서 빈 `ANDROID_RELEASE_KEY_ALIAS` secret이 기본 alias `upload`를 덮어써 실패. `build.gradle.kts`가 blank 환경변수를 무시하도록 수정.

## 2026-05-25 — v1.6.0 새 버전 릴리즈 검증 및 배포 자산 내보내기

- GitHub Issue #58 `v1.6.0 새 버전 릴리즈 검증 및 배포 자산 내보내기` 생성 (로컬 기록).
- `.keystore/release.env` 내 하드코딩된 키스토어 경로(`veritas-bible` -> `veritas-bible-android`) 수정.
- `.\scripts\validate_release_version.ps1 v1.6.0` 실행하여 `app/build.gradle.kts`와 `docs/releases/v1.6.0.md`, `play_store/release_notes/v1.6.0.txt` 정합성 검증 완료.
- `.\scripts\export_play_console_assets.ps1 v1.6.0` 실행하여 정식 릴리즈 AAB(`veritas-bible-v1.6.0.aab`) 빌드 및 바탕화면 루트 내보내기 성공.
- 바탕화면 생성 파일: `veritas-bible-v1.6.0.aab`, `veritas-bible-v1.6.0-release-notes.txt`.
- Git 릴리즈 태그 `v1.6.0` 로컬 생성 및 푸시.

## 2026-05-24 — GitHub Pages 랜딩 페이지 및 저장소 메타 정비


- GitHub Issue #57 `GitHub Pages 랜딩 페이지 및 스토어 등록 자료 정비` 생성.
- `docs/index.html` 신규 작성: Veritas Bible의 오프라인 한·영 성경, 로컬 개인정보 정책, 귀납적 성경연구 워크벤치 정체성을 보여주는 GitHub Pages 랜딩 페이지.
- `docs/assets/` 신규 구성: 랜딩 페이지용 앱 아이콘, 피처 그래픽, 실제 기기 스크린샷 4장 복사.
- 기존 `docs/privacy.html` 및 `play_store/PRIVACY_POLICY.md`가 이미 존재하여 개인정보 처리 방침 신규 작성은 생략하고 랜딩 페이지/README에서 연결.
- Play Store 등록용 기존 애셋 확인: `play_store_icon_512.png`(512×512), `feature_graphic_1024x500.png`(1024×500).
- `README.md` 전면 개편: 앱 소개, 핵심 기능, 기술 스택, GitHub Pages/Privacy 링크, Play Store 등록 자료, 릴리즈 절차를 정리.
- GitHub Pages 설정 확인: `main` 브랜치 `/docs`, URL `https://jeiel85.github.io/veritas-bible-android/`.
- GitHub 저장소 설명, 홈페이지 URL, 토픽(android/kotlin/jetpack-compose/material3/bible/bible-study/offline-first/room/sqlite/privacy-first) 갱신.
- `docs/index.html`, `docs/privacy.html` 로컬 참조 파일 정적 검증 통과.

## 2026-05-22

- GitHub Issue #52 `리뉴얼 프로젝트 기능 및 UI 이관` 생성.
- `D:\Project\veritas-bible-renew` 프로젝트를 기준으로 기존 Flutter 앱 구조를 Android/Kotlin Compose 프로젝트 구조로 전환.
- 기존 `lib`, `assets`, `ios`, `web`, `linux`, `macos`, `windows`, Flutter 관련 설정 파일을 제거하고 리뉴얼 프로젝트의 `app`, `gradle`, Gradle 설정, Android 리소스 및 Kotlin 소스 전체를 이관.
- 빌드 산출물인 `.build-outputs/app-debug.apk`는 저장소에 포함하지 않음.
- 명령줄 빌드 재현을 위해 Gradle Wrapper를 추가하고 Android Gradle Plugin 9.1.1 요구사항에 맞춰 Gradle 9.3.1을 사용하도록 설정.
- `debug.keystore`가 없는 환경에서도 debug 빌드가 가능하도록, 파일이 있을 때만 커스텀 debug signing 설정을 적용하도록 조정.
- GitHub Issue #53 `새 버전 생성 흐름 정비` 생성.
- Nightseed Survivor의 릴리즈 방식과 동일하게 `docs/releases/vX.Y.Z.md`, `play_store/release_notes/vX.Y.Z.txt`, 태그 기반 GitHub Release 자동화, 버전 검증 스크립트 흐름을 Android 네이티브 프로젝트에 맞춰 도입.
- 검증 성공: `.\scripts\validate_release_version.ps1 v1.0.0`, `.\gradlew.bat assembleDebug`, `.\gradlew.bat testDebugUnitTest`.
- GitHub Issue #54 `릴리즈 산출물 바탕화면 내보내기 추가` 생성.
- Play Console 업로드용 AAB와 릴리즈 노트 TXT를 바탕화면 `veritas-bible-vX.Y.Z` 폴더로 복사하는 `scripts/export_play_console_assets.ps1` 추가.
- 로컬 업로드 키가 없는 환경에서도 릴리즈 노트 TXT는 먼저 바탕화면에 복사되도록 처리.
- GitHub Issue #55 `릴리즈 산출물 바탕화면 루트 내보내기로 변경` 생성.
- 내보내기 위치를 버전별 폴더가 아닌 바탕화면 루트의 `veritas-bible-vX.Y.Z.aab`, `veritas-bible-vX.Y.Z-release-notes.txt`로 변경.
- GitHub Issue #56 `로컬 릴리즈 키 생성 및 AAB 내보내기` 생성.
- `.keystore/`를 Git 제외 대상에 추가하고, `scripts/export_play_console_assets.ps1`가 `.keystore/release.env`를 자동 로드하도록 개선.
- `.keystore/veritas-bible-upload.jks`, `.keystore/release.env`, `.keystore/release-keystore-info.txt` 생성. PKCS12 특성상 store password와 key password를 동일하게 기록.
- `.\scripts\export_play_console_assets.ps1 v1.0.0`로 release AAB 빌드 및 바탕화면 루트 내보내기 성공.
- 바탕화면 생성 파일: `veritas-bible-v1.0.0.aab`, `veritas-bible-v1.0.0-release-notes.txt`.
- `jarsigner -verify`로 AAB 서명 확인 완료.

## 2026-05-23

- 신규 작업 트리거: Play Console 신규 앱 등록 준비.
- 성경 본문 데이터 전면 교체: 하드코딩 70여 절 → 한국어 1910(개역) + 영어 WEB 31,105절 (ebible.org Public Domain).
- `scripts/build_bible_json.py` 추가: USFM → 통합 `assets/bible.json` (9.6MB).
- `BibleDataPrepopulator`를 Android `JsonReader` 스트리밍 + 1000건 단위 batch insert로 재작성, 실제 진행률 노출.
- `BibleViewModel.downloadBibleData()`의 가짜 "보안 핸드셰이크/SHA-256/CDN" 문구 제거, 실제 prepopulate 진행률만 표시. `init {}`에서 첫 실행 시 자동 로드.
- 온보딩·설정 화면의 과장된 보안/주권 문구를 정직한 표현으로 다듬음.
- `applicationId` / `namespace` 를 `com.aistudio.veritasbible.pxlqwt` / `com.example` → `com.veritasbible.app` 으로 확정.
- Kotlin 패키지 경로 일괄 이동 + `com.example` → `com.veritasbible.app` 치환.
- Deep Navy(#1A237E) 브랜드 컬러 기반 `Color.kt`/`Theme.kt` 재정의, 동적 컬러 비활성화.
- `scripts/generate_app_assets.py` 추가: 펼친 성경책 실루엣 + Deep Navy 배경 아이콘 (`mipmap-*` webp 5종), Adaptive 전·배경 PNG, Play Store 512×512 아이콘, 1024×500 피처 그래픽 생성.
- Play Store 등록정보 작성: `play_store/listing/ko-KR/`, `en-US/` (제목·짧은 설명·전체 설명).
- 개인정보 처리방침: `play_store/PRIVACY_POLICY.md` + `docs/privacy.html` (한·영). GitHub Pages 활성화: <https://jeiel85.github.io/veritas-bible/privacy.html>.
- 실 기기(R3CWC0KB53Z, 1080×2340)에서 8장 스크린샷 캡처: 온보딩 3장 + 리더(한·영 병행) + 검색 결과 577건 + 통계 대시보드 + 노트 + 설정.
- `scripts/export_play_console_assets.ps1 v1.0.0` 실행 → 서명된 AAB 빌드 + 바탕화면 내보내기 성공.
- Play Console 업로드 체크리스트: `play_store/UPLOAD_GUIDE.md`.
- `.bible_source/` 를 `.gitignore`에 추가.

## 2026-05-23 (오후) — Play Console 신규 앱 등록 진행

- Chrome MCP + Play Console (`pedaiah85@gmail.com`, Sitdory 개발자 계정 `6375329746023339599`)으로 신규 앱 등록 진행.
- 앱 만들기 완료: 앱 ID `4975661064860878106`, 패키지 `com.veritasbible.app`.
- 자산 라이브러리에 모든 그래픽 fetch 업로드(GitHub raw URL 경유): 아이콘 512×512, 피처 1024×500, 휴대전화 스크린샷 8장.
- 키스토어 백업 zip 생성: `~/Desktop/veritas-bible-keystore-backup.zip` (jks + release.env + info.txt).
- 앱 콘텐츠 설문 11개 중 자동화 완료 6개(개인정보 처리방침 URL, 광고, 앱 액세스, 광고 ID, 정부 앱, 일부) + 사용자 수동 4개(콘텐츠 등급, 타겟층, 데이터 보안, 금융, 건강).
- 스토어 설정: 앱 카테고리 `도서/참고자료`, 연락처 이메일 `pedaiah85@gmail.com`, 웹사이트 `https://github.com/jeiel85/veritas-bible` 등록.
- 내부 테스트 트랙 활성화: 테스터 그룹 `Veritas Bible internal testers` (pedaiah85@gmail.com) 등록.
- 내부 테스트 새 버전 `1 (1.0.0)`: AAB(15MB) 업로드 + 출시 노트 등록.
- 남은 작업: 기본 스토어 등록정보 자산 슬롯 적용/저장 후 게시 개요에서 검토 제출.

## 2026-05-24 — Goal 5 후속 보강 (스키마 백포팅 / 인쇄 / Sweeper / 백업 토글 / 칩 색상)

- v1~v4 schema JSON 백포팅(`app/schemas/.../{1..4}.json`) + Robolectric 가 읽도록 schemas/ 를 `main` 소스셋 assets 에 합본. raw SQL 대신 `MigrationTestHelper` 로 4건 전환.
- 시스템 인쇄: `StudyPrintAdapter` 신규, 리포트 패널 ‘인쇄’ 버튼으로 진입.
- 마킹/단락 삭제 sweeper: stale linkedMarkupId(s), linkedDivisionIds, linkedDivisionId 자동 정리. 테스트 3건 추가.
- 설정 → 백업 복원에 ‘기존 study 데이터 덮어쓰기’ Material 3 Switch 추가, repository/ViewModel 시그니처 확장.
- 명시 링크 칩 색상화(`LinkedMarkupChip` / `LinkedMarkupChipRow` / `LinkedDivisionChipRow`).
- assembleDebug / testDebugUnitTest / lintDebug 모두 통과.

## 2026-05-24 — Goal 4 후속 통합 (PDF/백업/링크/DatePicker/마이그레이션 테스트)

- DB v4→v5: `linkedMarkupId`, `linkedMarkupIds`, `linkedDivisionIds` 컬럼 추가 + `exportSchema=true` 전환(v5 JSON 산출).
- Markdown→PDF 변환기 `StudyPdfExporter`(AOSP `PdfDocument`, 외부 의존성 0) + FileProvider 등록.
- `StudyBackup` 으로 11개 study 테이블을 기존 암호화 백업/복원 워크플로에 통합. `BibleRepository` 생성자에 DB 핸들 추가.
- 적용 점검일 입력을 Material 3 `DatePicker` 로 교체(ISO yyyy-MM-dd 저장, 지우기 버튼).
- 해석/명제에 마킹·단락 명시 링크 UI(SingleSelect/MultiSelect chip).
- `StudyMigrationTest` (raw SQL, v1→v5) 4건 + `StudyBackupTest` 2건 신규.
- assembleDebug / testDebugUnitTest / lintDebug 모두 통과.

## 현재 구조

- 데이터: Room **v5** + assets/bible.json 번들 (31,105절, 한국어 1910 + 영어 WEB, PD)

## 2026-05-24 — Goal 3 연구 완성·내보내기

- 데이터 모델 v3→v4: `study_interpretations / study_theme_checks / study_propositions / study_outline_nodes` + `study_applications.practiced`.
- 신규 상수: `ThemeCheckKey`(5), `PropositionStatus`(3).
- Repository: 4개 도메인 CRUD + `toggleApplicationPracticed` + `saveApplication(practiced=)`.
- ViewModel: 4종 Flow + 12개 액션 + `buildMarkdownReport` 비동기 직렬화.
- UI: 9개 탭(OBSERVATION/MARKUP/DIVISION/INTERPRETATION/THEME(+검증)/PROPOSITION/OUTLINE/APPLICATION(+점검일·실천 토글)/REPORT(+공유)).
- Markdown 내보내기: `StudyMarkdownExporter`(외부 라이브러리 없음, KO/EN 라벨), 클립보드 복사 + ACTION_SEND 공유. PDF 보류 안내.
- 테스트: `StudyRepositoryTest` Goal 3 6건 + `StudyMarkdownExporterTest` 3건. assembleDebug / testDebugUnitTest / lintDebug 모두 통과.
- 문서: CHANGELOG / HISTORY / DATA_MODEL / DECISION_LOG 갱신.

## 현재 구조

- 데이터: Room v4 + assets/bible.json 번들 (31,105절, 한국어 1910 + 영어 WEB, PD)

## 2026-05-24 — Goal 2 본문 마킹·구조 분석·관찰 강화

- 마킹/연결/성격 태그 데이터 모델(Room v2→v3 마이그레이션): `study_markups / study_markup_links / study_character_tags`.
- `MarkType`(18), `LinkType`(9), `CharacterTagType`(14), `ObservationQuestion`(8) 상수화.
- `StudyRepository` markup/link/tag CRUD + 중복 차단 + 관찰 템플릿 upsert.
- `StudyDetailScreen` 마킹/구조 탭(다이얼로그 → 절·단어 칩·타입 선택), 본문 패널 인라인 하이라이트, 관찰 질문 8종 카드, 단락 카드 성격 태그.
- `MarkupTheme.kt`(타입별 색상) + `StudyMarkupDialog.kt`(모바일 단어 칩 선택) 신규.
- 테스트: `StudyRepositoryTest` Goal 2 케이스 7건 추가, `MarkupTokenizerTest` 4건 신규.
- 검증: assembleDebug / testDebugUnitTest / lintDebug 모두 통과.
- 문서: CHANGELOG / HISTORY / DATA_MODEL / DECISION_LOG 갱신.

## 2026-05-24 — Goal 1 귀납적 성경연구 워크벤치 기반 통합

- `docs/inductive_bible_study_design_bundle` 설계 문서(README/PRODUCT_REQUIREMENTS/FEATURE_SPEC/UX_ARCHITECTURE/DATA_MODEL/IMPLEMENTATION_ROADMAP/DECISION_LOG/GOAL_01) 정독.
- 신규 패키지 `com.veritasbible.app.study` 도입: `data/StudyEntities.kt`, `data/StudyDao.kt`, `repository/StudyRepository.kt`, `ui/StudyViewModel.kt`, `ui/StudyListScreen.kt`, `ui/StudyDetailScreen.kt`, `ui/StudyCreateDialog.kt`.
- Room DB v1→v2 마이그레이션(`AppDatabase.MIGRATION_1_2`) 추가. `study_sessions / study_observations / study_divisions / study_applications` 4개 테이블 생성. `fallbackToDestructiveMigration` 제거로 기존 사용자 데이터 보존 우선.
- `MainTab` 에 `STUDY` 탭 추가, 세션 상세 진입 시 바텀 네비 숨김. 성경 리더 액션 팔레트에 ‘이 본문으로 귀납적 연구 시작’ 버튼 추가.
- 연구 상세 화면: 본문 패널 + `관찰 / 단락 / 핵심주제 / 적용 / 그 외 단계` 탭. 실제 저장 가능한 단계는 관찰·단락·핵심주제·적용 4종. 나머지 단계는 후속 Goal 자리.
- `LanguageManager` 에 `tab_study`, `study_*`, `stage_*`, `common_*` 한·영 키 추가.
- 테스트: `app/src/test/java/com/veritasbible/app/study/StudyRepositoryTest.kt` (관찰/단락/적용 저장, 세션 삭제 cascade, 메타 업데이트 5건).
- 검증: `assembleDebug`, `testDebugUnitTest`, `lintDebug` 모두 통과. 실기기 수동 점검은 다음 작업에서 진행 권장.
- 문서: `README.md` 모듈 섹션, `CHANGELOG.md` Unreleased 항목, `HISTORY.md` 신규, `DECISION_LOG.md` 분리 사유 보강.

## 현재 구조

- 플랫폼: Android 네이티브
- UI: Jetpack Compose, Material 3, Deep Navy(#1A237E) 브랜드 테마
- 데이터: Room v3 + assets/bible.json 번들 (31,105절, 한국어 1910 + 영어 WEB, PD)
- 주요 화면: 온보딩, 대시보드, 성경 리더, 검색, 노트, 설정, **성경연구 (목록·상세)**
- 패키지: `com.veritasbible.app` (+ `.study` 서브패키지)
- 키스토어: `.keystore/veritas-bible-upload.jks` (유효 2053-10-07)
