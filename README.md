# 여보세요 (Yeoboseyo) v1.0.1

**어느 화면에서나 초록색 마이크 버블을 한 번 누르고 말하면**, 받아쓴 글이 캡슐 위 **공유 목록**에 나타나
맨 앞의 **`클립보드`** 를 눌러 복사하거나, **최근 공유한 앱**을 한 번 더 눌러 그대로 보낼 수 있는 초경량 안드로이드 앱입니다.

- 패키지: `com.dogyeom.yeoboseyo`
- 버전: `1.0.1` (`versionCode 2`)
- 최소/대상: Android 8.0(API 26) ~ Android 15(API 35)
- 만든 방식: Kotlin + Jetpack Compose(메인 화면) + 네이티브 Android Views(플로팅 오버레이), 외부 라이브러리·서버 없음
- 프라이버시: **음성 파일(오디오)은 저장하지 않습니다.** 변환된 글자만 기기 안(SharedPreferences)에 남습니다.
  외부 계정·서버 연동 없음, 클립보드와 앱 안 공유만 사용합니다.

## v1.0.1 변경 사항

사용자 피드백: `"클립보드 복사됨 팝업 제거해줘 공유하기 목록 중 클립보드가 있으면 좋겠어"`

1. **`✓ 클립보드 복사됨` 배지·토스트 제거, 자동 복사 제거** — 인식이 끝나도 클립보드에 자동으로 복사하지 않고,
   복사됨 배지/토스트를 띄우지 않습니다. 복사는 사용자가 공유 목록의 `클립보드` 칩을 누를 때만 합니다.
2. **공유 목록에 `클립보드` 칩 추가(항상 첫 번째 고정)** — 복사 아이콘 + 라벨 `클립보드`.
   탭하면 클립보드에 복사 + 짧은 진동만 남기고 배지·토스트 없이 캡슐을 닫습니다(버블은 유지).
   Android 13+ 는 시스템 기본 클립보드 프리뷰를 보여 줍니다.
   `클립보드`(와 `기타`)는 최근 공유 앱 개수(설정 1~10)에 포함되지 않습니다.
3. **하단 `복사` 버튼 통합 제거** — `클립보드` 칩과 중복이라 인식 완료 후 하단 버튼은 `다시` · `✕` 만 남깁니다.
4. **히스토리 탭 `공유` 다이얼로그에 `클립보드` 항목 추가** — 맨 앞에 표시, 캡슐과 같은 순서(클립보드 → 최근 앱 → 기타).
5. **설정에 `인식 끝나면 기본 공유 시트 바로 열기` 스위치 추가(기본 OFF)** — 부제 `카카오톡·Teams 최근 채팅방 바로 공유`.
   ON이면 인식 완료 즉시 캡슐을 접고 안드로이드 기본 시스템 공유 시트(`Intent.createChooser` + `EXTRA_CHOSEN_COMPONENT` 추적)를 바로 엽니다.
   텍스트 히스토리 기록은 설정대로 수행하고, 자동 복사·복사됨 배지·토스트는 계속 없습니다.
6. 직접 전송 실패 폴백 시 텍스트를 클립보드에 복사한 뒤 안내하도록 보정(자동 복사 제거에 맞춤).

## 동작 흐름

```
[앱에서 플로팅 버튼 ON]
   └─ 권한 3종(다른 앱 위에 표시 · 마이크 · 알림) 확인 → FloatingBubbleService(FGS, microphone) 시작
        └─ 잔디색(#22C55E) 원형 마이크 버블: 드래그 이동 · 좌우 가장자리 스냅 · 마지막 위치 기억 · 크기/투명도 설정 반영

[버블 1탭]
   └─ 하단에 슬림한 다크 캡슐이 열리고 SpeechRecognizer(ko-KR) 실시간 인식 시작
        · 실시간 파형 + 인식 중인 글자 즉시 표시
        · '완료'를 누르면 바로 정지

[인식 완료(자동 종료 또는 완료 탭)]
   ├─ 1) 텍스트 히스토리 자동 기록(설정 ON일 때만, 최신순, 최대 500건)
   ├─ 2) 짧은 진동 (복사됨 배지·토스트 없음, 자동 복사 없음)
   ├─ 3-A) 기본(OFF): 캡슐 위 공유 목록 표시
   │        · [클립보드(고정 첫 번째)] [최근 앱 N개(기본 5, 설정 1~10)] [기타(시스템 공유 시트)]
   │        · '클립보드' 탭 → 복사 + 짧은 진동, 배지·토스트 없이 캡슐 닫힘(버블 유지)
   │        · 최근 앱 탭 → 그 앱으로 바로 전송(캡슐 자동 닫힘), '기타' → 시스템 공유 시트
   │        · 하단 [다시] [✕]
   └─ 3-B) 설정 '인식 끝나면 기본 공유 시트 바로 열기' ON: 캡슐을 접고 기본 시스템 공유 시트를 바로 엶
            (시트에서 고른 앱은 EXTRA_CHOSEN_COMPONENT 로 받아 최근 공유 앱에 기억)
```

## 주요 기능

| 영역 | 내용 |
|---|---|
| 플로팅 버튼 | `SYSTEM_ALERT_WINDOW` 오버레이, 잔디색 `#22C55E` 원형 버블, 드래그·가장자리 스냅·위치 저장, 크기 40~100% · 투명도 30~100% 슬라이더(실시간 반영), 메인 화면 ON/OFF 스위치 |
| 백그라운드 유지 | `FloatingBubbleService` 포그라운드 서비스(`foregroundServiceType="microphone"`), 상시 알림(끄기 액션 포함), `FOREGROUND_SERVICE` · `FOREGROUND_SERVICE_MICROPHONE` · `POST_NOTIFICATIONS` 선언 |
| 음성 인식 | `SpeechRecognizer` `ko-KR` 기본, 부분 결과(실시간 표시) 사용, 파형은 `onRmsChanged` 반영, 오디오 미저장 |
| 인식 완료 처리 | 텍스트 히스토리 자동 추가(토글), 공유 목록 표시(클립보드 고정 + 최근 앱 + 기타) 또는 설정 ON 시 기본 공유 시트 바로 열기. 자동 복사·복사됨 배지·토스트 없음 |
| 공유 목록 | 항상 첫 번째 `클립보드`(복사 아이콘 + 라벨, 복사 + 진동 후 캡슐 닫힘) → 최근 앱 `limit`개(설정 1~10·기본 5) → `기타`(시스템 공유 시트). `클립보드`·`기타`는 개수에 미포함, 내용이 화면 폭을 넘을 때만 가로 스크롤 |
| 최근 공유 앱(MRU) | 직접 등록 없음. `기타` = `Intent.createChooser(shareIntent, title, pendingIntent.intentSender)` + `ChooserResultReceiver`가 `Intent.EXTRA_CHOSEN_COMPONENT`(ComponentName)를 받아 최근 순 1순위로 저장(최대 10개 기억, 표시 개수는 설정 1~10·기본 5). 같은 앱은 중복 없이 1순위로 이동 |
| 직접 공유 | 최근 앱 아이콘 탭 → `ACTION_SEND`(`text/plain`)를 해당 컴포넌트/패키지로 호출. 실패(`ActivityNotFoundException`/`SecurityException`) 시 클립보드에 복사해 두고 앱만 실행(`getLaunchIntentForPackage`)하거나 "클립보드에 복사돼 있으니 붙여넣어 주세요" 안내로 폴백 |
| 메인 화면 | 클린 One UI 스타일(흰 라운드 카드, 잔디색 포인트), 상단 `여보세요` 헤더, 플로팅 버튼 스위치, 권한 배지 3종(미허용 시 탭으로 해당 설정 이동), 탭 2개(설정·히스토리), Edge-to-Edge + `WindowInsets.safeDrawing` |
| 설정 | 크기·투명도 슬라이더, 최근 공유 앱 표시 개수(1~10) 슬라이더, 기억된 최근 앱 미리보기 + **목록 초기화**, 텍스트 히스토리 자동 기록 ON/OFF, **인식 끝나면 기본 공유 시트 바로 열기 ON/OFF(기본 OFF)**, 사용법 안내 |
| 히스토리 | 최신순 목록(일시 표시), 항목별 **1탭 복사 · 공유(다이얼로그: 클립보드 → 최근 앱 → 기타 공유 시트) · 개별 삭제**, 상단 **전체 비우기**(확인 다이얼로그), 최대 500건 보관 |

## 소스 구조

```
app/src/main/java/com/dogyeom/yeoboseyo/
├─ core/                  (순수 Kotlin — JVM 단위 테스트 대상)
│  ├─ AppTarget.kt        공유 대상(패키지/컴포넌트) · MruOps(MRU: 1순위 이동, 1~10 절삭, 초기화, 직렬화)
│  │                      · AppSettings(범위 보정 + autoShareSheet) · SettingsCodec(8필드, 7필드 하위호환)
│  │                      · HistoryEntry/HistoryOps/HistoryCodec
│  │                      · BubbleGeometry(가장자리 스냅·기본 위치) · SharePlanner(직접/시트/폴백)
│  │                      · ShareChip/ShareRowOps(클립보드 고정 첫 번째 + 최근 앱 + 기타)
│  │                      · ClipboardAction · RecognizerText(부분/최종 결과 합치기)
├─ data/                  AppPrefs(SharedPreferences) · AppRepository(Compose 상태 + 즉시 저장)
├─ overlay/               FloatingBubbleService(버블·캡슐·STT) · WaveformView · AppInfoLoader
│                         ShareHelper(ACTION_SEND·createChooser+PendingIntent) · ChooserResultReceiver
│                         NotificationHelper
├─ ui/                    Theme.kt · YeoboseyoUi.kt (Compose 메인 화면)
├─ MainActivity.kt        권한 3종 순차 요청 → FGS 시작/정지
└─ YeoboseyoApp.kt        Application 초기화
```

## 빌드와 검증

```bash
export JAVA_HOME=/workspace/.toolchain/jdk-17.0.21.1+2
export ANDROID_HOME=/workspace/.toolchain/android-sdk
export GRADLE_USER_HOME=/workspace/.gradle-home
/workspace/.toolchain/gradle-8.7/bin/gradle --offline \
  :app:testReleaseUnitTest :app:assembleRelease :app:lintRelease
```

- JVM 단위 테스트 **51건 통과** (`MruOpsTest` 11 · `HistoryTest` 9 · `SettingsTest` 7 · `ShareRowOpsTest` 6 ·
  `ShareLogicTest` 6 · `BubbleGeometryTest` 5 · `RecognizerTextTest` 4 · `ClipboardActionTest` 3)
- Android Lint release: **오류 0건** (경고 8건 — API 레벨 안내·인셋 리소스·백업 규칙·미사용 리소스 권고 수준)
- 릴리스 APK: `Yeoboseyo-v1.0.1.apk` (1,039,203 bytes, 약 1.04MB)
  - SHA-256 `3f4d77aa0e681d4b318fc35a7e9fd61c934d40c7982bf62f77278c89ac01733a`
  - 서명 인증서: `CN=Yeoboseyo, OU=Dogyeom, O=Dogyeom, L=Seoul, C=KR`
    (SHA-256 `9995996956ee79d562f73c78787fa613a67238c1424cdb48aed283d9b7ae3fc2`, v1.0.0 과 동일 → 덮어쓰기 업데이트 가능)
  - 서명 키는 저장소 밖 `../.keys/yeoboseyo-release.jks` (환경변수 `YEOBOSEYO_STORE_FILE` 등으로도 주입 가능, 없으면 unsigned 빌드)

## 설치 후 실기기에서 확인할 것

에뮬레이터가 없어 실제 기기 동작은 미검증입니다. 갤럭시(폴드8 등)에서 아래를 확인해 주세요.

1. 앱 실행 → **플로팅 버튼** 스위치 ON → `다른 앱 위에 표시` 설정으로 이동해 허용 → 돌아오면 `마이크` →
   `알림` 권한을 차례로 묻습니다. 세 배지가 모두 초록색이면 버블이 화면에 떠 있습니다.
2. 다른 앱(카카오톡·메모 등)을 열고 **버블을 한 번 탭** → 하단 다크 캡슐이 열리고 "듣고 있어요…" 표시 →
   한국어로 말하면 글자가 실시간으로 찍힙니다. 말이 끝나면 자동 종료(또는 `완료` 탭).
3. 인식이 끝나면 **`✓ 클립보드 복사됨` 배지·토스트 없이** 공유 목록이 뜨고 맨 앞에 **`클립보드`** 칩이 있는지 확인합니다.
   `클립보드` 칩을 탭하면 진동 한 번과 함께 캡슐이 닫히고, 다른 앱 입력창에 붙여넣기가 되는지 확인합니다
   (Android 13+ 는 시스템 클립보드 프리뷰가 뜹니다).
4. 캡슐 위 **`기타`** 를 눌러 시스템 공유 시트에서 앱(예: 카카오톡·삼성 메모)을 고른 뒤, 다시 버블을 탭해
   말하면 그 앱이 **최근 공유 앱 1순위**로 아이콘과 함께 뜨는지 확인합니다.
5. 설정 탭에서 **크기·투명도** 슬라이더를 움직이면 떠 있는 버블에 바로 반영되는지, **표시 개수**를 바꾸면
   캡슐 위 최근 앱 아이콘 수가 바뀌는지(클립보드·기타는 고정), **목록 초기화** 후에는 `클립보드`·`기타`만 남는지 확인합니다.
6. 설정 탭에서 **`인식 끝나면 기본 공유 시트 바로 열기`** 를 켜고 버블을 탭해 말하면, 인식이 끝나자마자 캡슐이 접히고
   시스템 공유 시트가 바로 열리는지 확인합니다. 끄면 다시 캡슐 공유 목록이 뜹니다.
7. 히스토리 탭에서 항목별 **복사/공유(다이얼로그 맨 앞 `클립보드`)/삭제** 와 **전체 비우기** 확인 다이얼로그를 확인합니다.
8. 버블을 끌어 옮긴 뒤 좌우 가장자리에 붙고, 앱을 다시 열어도 같은 위치에 뜨는지 확인합니다.

### 알려진 한계·참고

- **시스템 음성 인식 서비스가 필요합니다.** 구글 앱(또는 제조사 음성 인식 서비스)이 없는 기기·계정에서는
  "이 기기에는 음성 인식 서비스가 없어요"로 안내됩니다. 일부 기기는 첫 인식 시 모델 다운로드를 요청할 수 있습니다.
- Android 14/15/16의 마이크 포그라운드 서비스 규칙에 따라 **앱 화면에서 스위치를 켤 때** 서비스가 시작됩니다
  (백그라운드에서 자동 시작하지 않음). 기기가 서비스를 종료하면 배터리 최적화에서 '제한 없음'으로 둬 주세요.
- 삼성 등 일부 제조사는 공유 시트에서 고른 앱을 `EXTRA_CHOSEN_COMPONENT` 로 돌려주지 않고 자체
  "최근 항목" UI만 보여 줄 수 있습니다. 이 경우 `기타`/기본 공유 시트로 고른 앱이 최근 목록에 자동으로 쌓이지 않을 수 있어
  실기기 확인이 필요합니다.
- 공유를 시작하면 대상 앱 화면을 가리지 않도록 캡슐이 자동으로 접힙니다(버블은 남음). 글은 히스토리에 남아 있습니다.
  (클립보드는 직접 `클립보드` 칩을 눌렀을 때, 또는 직접 전송이 실패해 폴백할 때만 복사됩니다.)
- 알림 권한을 거부해도 플로팅 서비스는 동작하지만 상시 알림은 보이지 않습니다.
