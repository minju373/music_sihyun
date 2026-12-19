# 짹짹뮤직 (개인용 음악 재생 앱)

혼자 쓰는 안드로이드 음악 재생 앱 뼈대. 휴대폰에 있는 음악 파일을 골라 재생목록에 넣고,
백그라운드 재생·가사 표시·제목 수정까지 되는 것을 목표로 한다.

- 패키지: `com.hyunwoo.musicplayer`
- 앱 이름은 `app/src/main/res/values/strings.xml`의 `app_name` 한곳에서 바꾼다.
- 기술: Kotlin + Jetpack Compose + Media3 ExoPlayer + MediaSessionService

## 구조

```
music-player/
├── settings.gradle.kts / build.gradle.kts / gradle.properties
├── gradle/wrapper/                 # Gradle 래퍼 (버전 8.9)
└── app/
    ├── build.gradle.kts            # compileSdk 35, minSdk 26
    └── src/main/
        ├── AndroidManifest.xml     # 재생 서비스, 포그라운드 서비스 권한
        ├── java/com/hyunwoo/musicplayer/
        │   ├── MainActivity.kt     # 화면 전체 (재생목록/재생/가사/탭 싱크/다이얼로그)
        │   ├── data/
        │   │   ├── Track.kt            # 곡 데이터
        │   │   ├── TrackStore.kt       # 재생목록·수정 제목·가사 로컬 저장 (DataStore)
        │   │   ├── TrackImporter.kt    # SAF 파일 메타데이터/앨범아트 추출, 가사 파일 읽기
        │   │   └── Lyrics.kt           # 가사 파싱 (.lrc 동기화 + 일반 텍스트)
        │   └── playback/
        │       └── PlaybackService.kt  # MediaSessionService (백그라운드/알림/잠금화면)
        └── res/                    # 앱 이름, 테마, 아이콘
```

### 저장 방식 선택 이유

Room 대신 **DataStore**를 썼다. 개인용이라 곡 수가 많지 않고 저장할 게
"곡 목록 + 수정한 제목 + 가사"뿐이라, 테이블/마이그레이션 없이 JSON 한 덩어리로 충분하다.
곡이 수천 개로 늘거나 검색이 필요해지면 Room으로 옮기면 된다.

## 기능별 구현 상태

| # | 기능 | 상태 |
|---|------|------|
| 1 | 휴대폰 파일 불러와 재생목록에 넣기 | 구현. `+` 버튼 → SAF 파일 선택(여러 곡, audio/*), persistable 권한 보관이라 재실행 후에도 재생 가능. 중복 곡은 건너뜀 |
| 2 | 기본 재생 (랜덤/한곡반복/순차) | 구현. 재생/일시정지, 이전/다음, 재생 바 이동, 랜덤 토글, 반복 순환(끔→전체→한 곡). 현재 모드를 화면에 글로 표시 |
| 3 | 백그라운드 동작 | 구현. MediaSessionService + 포그라운드 서비스라 화면 꺼져도 재생, 알림창/잠금화면 컨트롤 자동. 이어폰 뽑으면 일시정지 |
| 4 | 제목 + 썸네일 | 구현. 파일 메타데이터 제목/아티스트/앨범아트 추출, 아트 없으면 음표 아이콘 |
| 5 | 가사 표시 + 트래킹 | 구현. 텍스트 가사 붙여넣기 또는 파일 연결 → **곡 길이에 맞춰 줄을 대략 배분한 .lrc를 자동 생성**해 저장하고, 재생 화면에서 현재 줄 강조/스크롤. 자동 배분은 줄마다 같은 간격이라 정확하지 않으며, 탭 싱크로 다듬는 출발점이다. 이미 [mm:ss.xx] 태그가 있는 .lrc를 넣으면 그대로 쓴다 |
| 5-1 | 탭 싱크 (.lrc 만들기) | 구현. 재생 화면에서 "탭 싱크 시작"(자동 배분된 가사면 "탭 싱크 다듬기") → 곡이 처음부터 재생되고, 줄이 시작될 때마다 큰 버튼을 누르면 그 줄 타임스탬프가 기록된다. 마지막 줄까지 누르면 .lrc 형식으로 저장돼 이후 재생에서 현재 줄이 정확히 강조/스크롤된다. 한 줄 되돌리기/취소 가능. 동기화 가사는 ".lrc 내보내기"로 파일로도 저장 가능 |
| 6 | 제목 수정 | 구현. 목록 메뉴/재생 화면 연필 버튼. 앱에서 보이는 제목만 바뀌고 원본 파일명은 그대로 |

## 빌드 확인 상태

- 만든 환경(Muse VM)에서는 Gradle 데몬 소켓 통신이 막혀 있어 **APK 빌드를 끝까지 확인하지 못했다.**
  JDK 17·Android SDK 35·Gradle 8.9는 설치해 봤고, 가사 파싱/자동 배분 로직은
  Kotlin 컴파일러로 따로 컴파일·실행해 통과를 확인했다. 전체 코드도 문법 오류는 없는 것으로 확인했다
  (의존성 없는 상태의 unresolved reference는 제외).
- 그래서 GitHub Actions 워크플로(`.github/workflows/build-apk.yml`)를 넣어 뒀다.
  이 폴더를 GitHub 레포에 올리면 push 때 디버그 APK가 빌드돼서
  Actions 실행 결과의 아티팩트(`jjakjjak-music-debug-apk`)로 받을 수 있다.
  수동 실행(workflow_dispatch)도 된다.

## 빌드 방법

### Android Studio (권장)

1. Android Studio에서 이 폴더(`music-player/`)를 연다.
2. Gradle 동기화가 끝나면 휴대폰을 연결하고 ▶ 실행. (USB 디버깅 필요)
3. APK만 만들려면 Build → Build App Bundle(s) / APK(s) → Build APK(s).

### 명령줄

JDK 17과 Android SDK(플랫폼 35)가 필요하다.

```bash
export JAVA_HOME=<JDK 17 경로>
export ANDROID_HOME=<Android SDK 경로>
./gradlew assembleDebug
# 결과: app/build/outputs/apk/debug/app-debug.apk
adb install app/build/outputs/apk/debug/app-debug.apk
```

## 남은 일 (TODO)

- [ ] 실기기 확인: 백그라운드 재생, 알림/잠금화면 컨트롤, SAF 파일 재생
- [ ] 제목 수정 시 재생 중 곡의 알림 제목 즉시 갱신 (지금은 다음 재생부터 반영)
- [ ] 재생목록 순서 바꾸기(드래그), 여러 재생목록 지원
- [ ] 폴더째 불러오기 (지금은 파일 단위 선택)
- [ ] 가사 인코딩 자동 감지 (지금은 UTF-8 기준이라 EUC-KR 가사 파일은 깨질 수 있음)
- [ ] 탭 싱크 중간 저장 (지금은 취소하면 기록이 사라짐), 줄 단위 미세 조정
- [ ] 마지막 재생 곡/위치 기억하고 앱 재실행 시 복원
- [ ] 앱 아이콘/이름 확정, 릴리스 서명 (혼자 쓸 거면 디버그 APK로도 충분)
- [ ] 화면 캡처로 디자인 확인 (빌드 후 실기기에서)

## 참고

- 파일 권한을 넓게 받지 않는다. 사용자가 고른 파일만 접근하므로
  저장소 권한 팝업이 없고, Play 스토어 정책 이슈도 없다.
- 가사는 곡 데이터와 함께 앱 내부 저장소(DataStore)에 들어간다.
  원본 가사 파일이 지워져도 앱 안 가사는 남는다.
