# 여보세요 (Yeoboseyo) v1.5.6

**어느 화면에서나 포인트 컬러 마이크 버블을 누르고 말하면**, 받아쓴 글이 버블 주변의 **초컴팩트 한 손 부채꼴 다이얼**에 펼쳐져
맨 위의 **`클립보드`** 로 복사하거나 **최근 공유한 앱**으로 한 번에 보낼 수 있는 초경량 안드로이드 앱입니다.

- 패키지: `com.dogyeom.yeoboseyo`
- 버전: `1.5.6` (`versionCode 14`)
- 최소/대상: Android 8.0(API 26) ~ Android 15(API 35)
- 만든 방식: Kotlin + Jetpack Compose(메인 화면) + 네이티브 Android Views(플로팅 오버레이·다이얼), 외부 라이브러리·서버 없음
- 프라이버시: **음성 파일(오디오)은 저장하지 않습니다.** 변환된 글자만 기기 안(SharedPreferences)에 남습니다.
  외부 계정·서버 연동 없음, 클립보드와 앱 안 공유만 사용합니다.
- 기본 테마: **42번 차콜 그레이 `#1F2937`** (이전 녹색 테마·녹색 아이콘 전면 교체)

## v1.5.6 변경 사항

> v1.5.5 실기기 확인 후 도겸 님이 **`"실크 3줄 제거하고 꼼지락으누좀 더 크게 꼼지락해줘"`** 라고 요청했습니다.

### 1. 도킹 상태 실크 3가닥 완전 제거
- `core/DockSilk.kt` 삭제 — 도킹(IDLE/벽에 붙은) 상태에서 물방울 위·아래 어깨에서 벽 바깥쪽으로 뻗던 은은한 실크 3가닥(α 0.22~0.35 · 0.8~1.0dp)을 모두 없앴습니다.
- `BubbleMetaballView` 에서 `drawDockSilk()` · `dockSilkPath` · `dockSilkPaint` · `DockSilk`/`DockSilkSpec` import 제거 — 도킹 물방울은 이제 실크 0가닥으로 깔끔합니다.
- **드래그·비행 연출은 그대로**: 드래그 중 풀 🕸 거미줄(α 0.96 · 12가닥×8겹), 벽으로 날아가는 동안만 보이는 꼬리 실크 1가닥(`drawSilk`/`silkVisible`), v1.5.3 오목 베지어 장력 브릿지(`buildTensionBridgePath`)는 손대지 않았습니다.

### 2. 다리 끝 꼼지락 이스터에그 — 약 2배 크게
- `core/DockFidget.kt` (`DockFidgetSpec`) · `BubbleMetaballView.drawDockFidget()` — 도킹 물방울에서 가끔 내미는 다리 끝 1~2개를 눈에 확 띄게 키웠습니다.

| 항목 | v1.5.5 | v1.5.6 |
|---|---|---|
| 다리 끝 최대 반지름 | 1.18R (가장자리 밖 0.18R ≈ 3dp) | **1.58R** (가장자리 밖 **0.58R ≈ 9.7dp**, 3.2배) |
| 밑동→끝 내미는 길이 | 0.48R | **0.94R (약 1.96배)** |
| 무릎 관절 | 없음 | **1.286R** (가장자리 밖 0.286R — 관절 2개가 또렷이 보임) |
| 다리 굵기 | 받침 3.8dp · 바디 2.4dp | **받침 5.2dp · 바디 3.6dp · 흰 줄무늬 1.3dp** |
| 관절 포인트 | 1개 (1.7dp) + 끝 반짝이 1.0dp | **무릎 3.0dp + 끝 2.4dp (테마색) + 순백 포인트** |
| 지속 시간 | 0.9초 | **1.0초** |
| 좌우 꼼지락 | 3.2Hz · 진폭 0.22 · 방향 고정 | **2.6Hz(1.0초에 약 2.6번까딱) · 진폭 0.34 · 방향이 ±16° 흔들림** |
| 옆 굽힘 | 0.06+0.06R | **0.12+0.10R** |
| 다리 각도 | 26°~76° | **24°~72°** (±16° 흔들려도 항상 화면 안쪽을 향하고 4방향 모두 화면 밖으로 안 잘림) |
| 주기 | 6~10초 랜덤 | 6~10초 랜덤 (그대로) |

- 상태 머신 API 는 그대로이며, 내민 정도에서 끝·무릎 반지름을 바로 계산하는 순수 Kotlin 헬퍼 `DockFidgetSpec.tipRadiusFrac(extend)` · `kneeRadiusFrac(extend)` 를 추가했습니다.
- 저빈도 `postDelayed` 타이머(대기 중 프레임 루프 없음)와 탭·드래그·다이얼·산책·비행 순간 즉시 중단은 그대로입니다.

### 3. 그대로 유지되는 것
- v1.5.5 접근성 완전 비활성화 — `AutoInputOps.ACCESSIBILITY_ENABLED = false`, 매니페스트·리소스에 `YeoboseyoAccessibilityService`/`BIND_ACCESSIBILITY_SERVICE` 없음, 코드 보존.
- 하이브리드 타란툴라 테마색 실시간 연동 · `SettingsCodec` 16필드 호환 · v1.5.3 장력 브릿지/탄성/8다리 보행/4방향 도킹/던지기 스냅/원래 자리 복귀.
- 릴리스 서명 인증서 SHA-256 `9995996956ee79d562f73c78787fa613a67238c1424cdb48aed283d9b7ae3fc2` (v1.0.0~v1.5.5 와 동일 → 덮어쓰기 업데이트 가능).

### 4. 검증
- 미리보기(실제 수식 렌더링): `/workspace/tmp/yeoboseyo-v156-preview.png` — ① 실크 0가닥 깔끔한 도킹(좌·우·상·하 4방향) ② 크게 확대된 꼼지락(4방향, 무릎·끝 관절 2개 + 흰 줄무늬) ③ v1.5.5 전/후 비교.
- 단위 테스트 **323건 전부 통과** (v1.5.5 315건 중 도킹 실크·버전 단언을 v1.5.6 기준으로 갱신 + 신규 `V156Test` 8건: 실크 완전 제거 · 드래그 웹/비행 실크/장력 브릿지 유지 · 확대 수치(1.96배·0.58R·1.286R) · 지속/흔들림/굵기/관절 디테일 · 1.0초 상태 머신 · 4방향 안쪽&화면 안 · 접근성 비활성화/16필드 유지 · 버전).
- `lintRelease` **오류 0건** (경고 16건 — v1.5.5 와 동일 범주).
- APK 매니페스트 `aapt2 dump`: `accessibility` 관련 항목 0건 · `classes.dex` 문자열에도 `YeoboseyoAccessibilityService` · `BIND_ACCESSIBILITY_SERVICE` · `accessibility_service_config` · `DockSilk` · `drawDockSilk` 없음.
- 버전 `1.5.6` (`versionCode 14`) · APK: `Yeoboseyo-v1.5.6.apk` — **1,406,363 bytes**, SHA-256 `37a3399a0a9ad8b3cc8be6f19e0e87bbaf56e253809c53a07b62353938aded7c`.
- 한계: 에뮬레이터·실기기 미보유로 **실기기 확인은 미검증** — 도겸 님이 설치해 보고 도킹 상태(실크 사라짐)와 6~10초마다 크게 꼼지락하는지 확인이 필요합니다.

## v1.5.5 변경 사항

> v1.5.4 APK 설치 중 **Google Play 프로텍트 차단(`기기 보호를 위해 앱 차단됨`)** 을 겪고 도겸 님이 `"일단 접근성 기능만 비활성화해줘"` 로 확정했습니다.
> 원인은 v1.5.4 에 새로 추가된 `AccessibilityService`(`YeoboseyoAccessibilityService`, `BIND_ACCESSIBILITY_SERVICE`) 선언입니다.

### 1. 접근성 서비스 완전 비활성화 (매니페스트·권한·리소스·설정 UI 제거)
- `AndroidManifest.xml` 에서 `YeoboseyoAccessibilityService` `<service>` 선언 전체를 제거
  (`android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"` · `android.accessibilityservice.AccessibilityService` intent-filter · `android:name="android.accessibilityservice"` meta-data 전부 삭제).
- `res/xml/accessibility_service_config.xml` 삭제 · `strings.xml` 의 `accessibility_service_label/summary/description` 삭제.
- 설정 화면(`YeoboseyoUi.kt`)에서 `선택된 입력창에 바로 넣기` 카드(ON/OFF 스위치 · `허용됨/권한 필요` 배지 · `접근성 허용하러 가기` 버튼)와 사용법 8번 안내 문구를 제거.
- `AutoInputOps.ACCESSIBILITY_ENABLED = false` 신규 상수 — `canAutoInsert()` 가 항상 `false`, `FloatingBubbleService.completeWith()` 의 자동 입력 분기가 절대 실행되지 않는다.
- STT 완료 후 기존 흐름 그대로: 클립보드 칩 + 부채꼴 다이얼(기본) · 하단 캡슐 · 기본 공유 시트. 히스토리 기록·햅틱·다이얼 열기 동일.
- **향후 재활성화용 코드 보존**: `overlay/YeoboseyoAccessibilityService.kt` · `core/AutoInput.kt` · `FloatingBubbleService` 의 자동 입력 분기는 그대로 남겨 두고 매니페스트·UI 에서만 제외. R8 이 릴리스 APK 에서 미사용 서비스 클래스를 제거함.
- `SettingsCodec` **16필드 유지** — 16번째 `autoPasteFocusedInput` 슬롯은 저장 호환을 위해 그대로 둔다. v1.5.4 가 저장한 16필드 값과 v1.5.3 이하 15필드 값 모두 그대로 복원.
- v1.5.4 의 다른 기능(하이브리드 타란툴라 · 실크 3가닥 도킹 · 다리 끝 꼼지락 · 기존 v1.5.3 장력 브릿지/탄성/8다리 보행/4방향 도킹/던지기 스냅)은 모두 그대로 유지.

### 2. 검증
- 단위 테스트 **315건 전부 통과** (v1.5.4 307건 중 버전·접근성 매니페스트/설정 단언만 v1.5.5 기준으로 갱신 + 신규 `V155AccessibilityDisabledTest` 8건: 매니페스트·리소스 제거 · 비활성화 플래그/canAutoInsert 항상 false · STT 완료 fallback · 설정 UI 제거 · 서비스 코드 보존 · v1.5.4 기능 유지 · SettingsCodec 16필드 호환 · 버전).
- `lintRelease` **오류 0건** (경고 16건 — 기존 범주, 미사용 스킨 drawable 3건은 shrinkResources 로 제외).
- **APK 매니페스트 직접 덤프 검증**(`aapt2 dump xmltree/badging`): `BIND_ACCESSIBILITY_SERVICE` · `YeoboseyoAccessibilityService` · `accessibilityservice` intent/meta-data · `@xml/accessibility_service_config` 전부 0건. `classes.dex` 문자열에도 `YeoboseyoAccessibilityService` · `BIND_ACCESSIBILITY_SERVICE` · `accessibility_service_config` 가 없음(서비스 클래스는 R8 로 제거).
- 버전 `1.5.5` (`versionCode 13`) · 릴리스 서명 키 동일(SHA-256 `9995996956ee79d562f73c78787fa613a67238c1424cdb48aed283d9b7ae3fc2`).
- APK: `Yeoboseyo-v1.5.5.apk` — **1,422,743 bytes**, SHA-256 `59a5cf73cef5e3b0412454a9ad3d19c761c7d6822f2deb59e69ccbacb8b261b9`.
- 한계: 에뮬레이터·실기기 미보유로 **Google Play 프로텍트 차단 해제 여부는 실기기 설치로 미검증**.

## v1.5.4 변경 사항

> 확정 스펙 4가지를 모두 반영했습니다 — ① 하이브리드 타란툴라 실시간 테마색 자동 연동(별도 스킨 선택 UI 제거) ·
> ② 벽에 은은한 실크 2~3가닥이 걸린 물방울 도킹 · ③ 가끔 안에 숨어 있다 다리 끝이 꼼지락거리는 이스터에그 ·
> ④ 접근성(AccessibilityService) 기반 '선택된 입력창 자동 입력'(ON/OFF 토글).

### 1. 하이브리드 타란툴라 — 테마 컬러 하나로 실시간 합성 (`core/HybridTint.kt` 신규 · `drawable-nodpi/ic_tarantula_*.png` · `BubbleMetaballView.kt`)
- 설정의 `레드니 / 사파이어 블루` 별도 스킨 선택 칩 UI를 **제거**하고, 위 `테마 컬러`(bubbleColor) 하나로 타란툴라가 물듭니다.
- **3단 레이어 합성**(실시간 캐시 Bitmap — `bubbleColor` 가 바뀔 때만 1회 재생성, 512×512):
  - ① **딥 테마 바디 & 다리** `ic_tarantula_base_mask.png` — `HybridColors.bodyArgb` 로 `PorterDuffColorFilter(SRC_IN)` 틴트(명암은 마스크 알파에 인코딩).
  - ② **쨍한 테마 포인트(등 쉐브론 + 다리 관절링)** `ic_tarantula_accent_mask.png` — `HybridColors.accentArgb` 로 틴트.
  - ③ **순백 줄무늬 · 유광 검은 눈 · 외곽선** `ic_tarantula_overlay.png` — 틴트 없이 맨 위에 그대로 합성.
  - 마스크는 레퍼런스 시안(`tarantula-opt-c-hybrid.png`)에서 Python으로 분리(실루엣 커버리지 · 1px 소프트 가중치 · 2×2 다운샘플, 3장 픽셀 무손실 확인).
- **색 변환 규칙**(`HybridTint`, 순수 Kotlin): 유채색은 색상 H 유지 — 바디 **S 0.45~0.60 · V 0.18~0.26**(딥 다크틸/딥 플럼/딥 옥스블러드/딥 에스프레소),
  포인트 **S ≥ 0.72 · V ≥ 0.88**(밝은 원색). 무채색(절대 채도 < 0.12 — 차콜 `#1F2937` · 검정 · 흰색 · 회색)은
  **기본 차콜 바디 `#1F2937` + 코랄 오렌지 포인트 `#FF7A4A`** 로 자동 폴백.
- 기존 `SpiderGait` 6×6 `drawBitmapMesh` 8다리 교차 보행과 눈 방향(`atan2(vy, vx) − 90°`)은 그대로 적용됩니다.

### 2. 벽에 은은한 실크 2~3가닥이 걸린 물방울 도킹 (`core/DockSilk.kt` 신규 · `BubbleMetaballView.drawDockSilk`)
- 도킹 상태(`d = 0`, 좌·우·상·하 4방향)에서 물방울 위·아래(상·하는 좌·우) 어깨에서 벽 바깥쪽(y = ∓2.1~2.5R)으로
  **실크 3가닥**(α 0.35 / 0.24 / 0.30 · 0.8~1.0dp 곡선 · 쨍한 테마 포인트 색)이 뻗어 고정된 느낌을 줍니다.
- 로컬 도킹 프레임(벽 x=0 · +x 안쪽)의 베지어를 `drawTailRecoil` 과 같은 4방향 변환으로 그리고, 물방울 본체 **뒤**에 깔아 어깨에서 자연스럽게 이어집니다.

### 3. 다리 끝이 꼼지락거리는 이스터에그 (`core/DockFidget.kt` 신규 · `BubbleMetaballView.drawDockFidget` · `FloatingBubbleService`)
- 평소 도킹 상태에서 **6~10초 랜덤 대기 후 0.9초 동안** 다리 끝 **1~2개**(65% 확률로 두 개)가 물방울 가장자리 밖으로
  살짝(최대 1.18R, 약 0.18R 내밀기) 꼼지락 내밀었다 쏙 들어갑니다 — 딥 테마 바디 + 어두운 받침 + 쨍한 관절 포인트 + 작은 순백 반짝이.
- 대기 중에는 프레임 루프를 돌리지 않는 **저빈도 `postDelayed` 타이머**(대기 중 배터리 소모 없음). 탭·드래그·다이얼·산책·비행 순간 **즉시 중단**.
- 포락선 `sin(πp)^0.62` 로 빠르게 내밀고 천천히 들어가며, 좌우 위상으로 꼼지락거립니다(결정론적 LCG — 단위 테스트 가능).

### 4. 접근성 기반 '선택된 입력창에 바로 넣기' (`overlay/YeoboseyoAccessibilityService.kt` 신규 · `res/xml/accessibility_service_config.xml` · `core/AutoInput.kt` 신규)
- `YeoboseyoAccessibilityService : AccessibilityService()` + `accessibility_service_config.xml`(`canRetrieveWindowContent="true"`, `typeViewFocused|typeViewTextSelectionChanged|typeWindowStateChanged`, `feedbackGeneric`) + 매니페스트 `BIND_ACCESSIBILITY_SERVICE` 등록.
- **동작**: STT 가 끝난 순간 `autoPasteFocusedInput == true` && 접근성 서비스 활성 && 편집 가능한 포커스 입력창(`isEditable`)이 있으면
  1) 듣기 캡슐을 먼저 접어 원래 앱으로 포커스를 돌려주고(70ms),
  2) 기존 텍스트와 커서/선택 영역을 존중해 받아쓴 글을 끼워 넣습니다(`AutoInputOps.composeInsert` → `ACTION_SET_TEXT`, 실패 시 클립보드 + `ACTION_PASTE` 폴백, 커서를 넣은 글자 뒤로 이동),
  3) 짧은 완료 햅틱 + 토스트 대신 **비포커스 확인 캡슐 "입력창에 넣었어요 ✓"**(1.1초, `FLAG_NOT_FOCUSABLE|FLAG_NOT_TOUCHABLE`) 후 즉시 대기 복귀.
  입력창이 없거나 권한이 꺼져 있으면 **기존처럼 부채꼴 다이얼**로 안전하게 넘어갑니다.
- **설정 화면 UI**: `선택된 입력창에 바로 넣기` ON/OFF 스위치 + 상태 배지(`허용됨` / `권한 필요`) + 한 줄 안내
  *"카톡·문자·검색창에 커서가 있을 때 말하면 바로 쏙! 들어가요."* + 권한이 꺼져 있을 때 **`접근성 허용하러 가기`** 버튼(`Settings.ACTION_ACCESSIBILITY_SETTINGS`). 스위치를 켤 때 권한이 없으면 설정 화면을 바로 엽니다.
- `AppSettings.autoPasteFocusedInput: Boolean = true` · `SettingsCodec` **16필드**(16번째 자리 — 기존 7~15필드 저장값은 기본 ON 으로 안전 복원, `spiderSkin` 자리는 저장 호환을 위해 유지).
- 접근성 이벤트는 포커스·선택·창 상태 알림만 받고 `onAccessibilityEvent` 에서 내용을 읽거나 저장하지 않습니다.

### 5. 검증
- 4컷+ 미리보기: `/workspace/tmp/yeoboseyo-v154-preview.png` — ① 하이브리드 타란툴라 5색(차콜 폴백·민트·핑크·레드·옐로우 — 앱에 포함된 3단 마스크를 실제 합성 규칙으로 그린 결과) ② 실크 3가닥 + 다리 끝 꼼지락(LEFT·TOP 도킹 + 확대 컷).
- 단위 테스트 **307건 전부 통과** (v1.5.3 291건 중 버전·필드 수·스킨 칩 등 의도적으로 바뀐 단언만 갱신 + 신규 `V154Test` 16건: 무채색 차콜 폴백 · 민트/핑크/레드/옐로우 딥 바디/원색 포인트 · 어두운/파스텔 색 · 실크 3가닥 기하 · 꼼지락 상태 머신(6~10초·0.9초·1~2개·즉시 취소) · SettingsCodec 16필드 하위 호환 · 접근성 매니페스트/설정/삽입 로직 계약 · 텍스트 삽입 위치 합성 · 마스크 에셋 512×512 RGBA · 뷰/서비스/UI 소스 계약 · 버전)
- `lintRelease` **오류 0건** (경고 16건 — 기존 범주 + 미사용 스킨 drawable 3건, 릴리스에서 shrinkResources 로 제외됨)
- 버전 `1.5.4` (`versionCode 12`) · 릴리스 서명 키 동일(SHA-256 `9995996956ee79d562f73c78787fa613a67238c1424cdb48aed283d9b7ae3fc2`)
- APK: `Yeoboseyo-v1.5.4.apk` — **1,425,143 bytes**, SHA-256 `b5349e3af5646046585c1c3ac97e84ad8b8145f0d2329c63c8bbeebab1bfaec4` (미사용 스킨 PNG 2장이 shrinkResources 로 빠져 1.69MB → 1.42MB)
- 한계: 에뮬레이터 미보유로 **실기기 미검증**. 접근성 자동 입력은 기기에서 `설정 → 접근성 → 여보세요 입력창 자동 입력`을 직접 켠 뒤 카톡·문자·검색창에서 확인해야 합니다(접근성 API는 실제 기기/앱별 동작 검증 필요).

## v1.5.3 변경 사항

> v1.5.1 실기기 테스트 피드백 — 참조 영상의 **검은 △ 감성**으로 **`"1.5.2 멈추고 바로 1.5.3"`** +
> **`"저 감성으로 타란툴라가 뽑아져 나와야해"`** · **`"손가락으로 끌다가 멈추고 있으면 손가락 주변을 돌아다니게 그리고 손가락에서 조그만 더 간격을 둬서 잘보이게해줘"`** ·
> **`"타란툴라 다리를 좀더 걷는 듯 하면 어때?"`** — 를 모두 반영했습니다(황금 밸런스 물리 상수 포함).

### 1. 가늘어지는 장력 브릿지 + 벽 꼭지 탄성 복원 (`Metaball.kt` · `BubbleMetaballView.kt` · `FloatingBubbleService.kt`)
- **장력 브릿지(오목 베지어 허리)**: 벽 접점에서 허리(가장 가는 곳)를 거쳐 버블 원에 접선(G1)으로 안기는 3차 베지어 곡선 —
  허리 반폭 `wh = R·(0.05 + 0.95·(1−p)^2.6)` 이 **거리에 비례해 좁아진다**(p=0: 2.00R → p=1: 0.10R).
  벽 접점 반높이 `w0 = R·(1.92 → 0.18)` · 부착 각도 `θ = 90° → 34°` · 허리 x = `0.92R → 0.88R`(부착점 0.06R 앞쪽 클램프).
  도킹(p=0)은 v1.2.1 접선 원호 물방울과 이어지고, `stretch > 0.015` 부터 `buildTensionBridgePath` 가 좌·우·상·하(±90° 회전 로컬 프레임) 4방향 모두 같은 곡선을 그립니다.
- **끊어진 뒤 벽 쪽 잔여 꼭지(테일) 탄성 복원**: `톡!` 순간 벽에 뾰족하게 남은 꼬리(밑동 `0.18R`·길이 `0.88R`)가
  `recoilEnvelope(p) = (1−p)^1.4·(1 − 0.35·sin(3πp))` 로 **쏙 들어갔다가 한 번 튕기고 다시 빨려 들어가며 0.22초**만에 사라집니다(`drawTailRecoil`, 4방향 벽 변환).
- **액체 본체 유지**: 당기는 동안에는 물방울+브릿지가 벽에 붙은 채 유지되고(`setLiquidHold`), **펄스 아이콘만 1 → 0 으로 페이드아웃**됩니다.

### 2. 물방울에서 타란툴라가 뽑혀 나오기 + 팝인 (`SpiderWeb.kt` · `BubbleMetaballView.kt` · `FloatingBubbleService.kt`)
- 당기는 동안 타란툴라가 물방울 중심에서 **scale 0.55 → 0.92 · alpha 0.2 → 1.0** 으로 매끈하게 형태를 드러내고, 오프셋도 `morph` 만큼 0 → 68dp 로 자라며 실크/액체 브릿지를 달고 뽑혀 나옵니다.
- **`톡!` 끊긴 직후 팝인**: `popInScale` **0.88 → 1.12 → 1.0** (`0.42` 지점 오버슈트 · 총 **0.18초**) + 가벼운 끊김 햅틱(`vibrateSnap`).
- 뽑힌 뒤엔 기존대로 짙은 🕸 거미줄(α 0.96) 위에서 손가락 밖 오프셋으로 아장아장 기어다닙니다.

### 3. 손가락 오프셋 68dp + 정지 시 주변 맴돌기(Orbit) (`SpiderWeb.kt` `SpiderOffsetGeometry` · `FloatingBubbleService.kt`)
- 손가락 밖 오프셋을 **42~48dp → 66~70dp(기본 68dp)** 로 넓혀 엄지에 가리지 않고 또렷하게 보입니다(화면 가장자리 안전 클램프 유지).
- 거미가 뽑혀 나온 상태에서 손가락 이동이 **0.25초 이상 거의 멈춰 있으면(이동 < 6dp = 평균 24dp/s 미만)**
  손가락 좌표 기준 **반지름 68dp 궤도**를 **1.4 rad/s** 로 천천히 맴돕니다(눈 방향은 궤도 접선 `atan2(vy, vx) − 90°`, 보행 위상·에너지가 궤도 이동에서 그대로 나옵니다).
- 손가락이 다시 움직이면 즉시 궤도를 풀고 민첩한 오프셋 추종으로 복귀합니다. 손을 떼면 기존 규칙(던지면 비행, 안 던지면 원래 자리 복귀) 그대로.

### 4. 다리 8개가 실제로 사박사박 — 6×6 메시 워프 교차 보행 (`SpiderGait.kt` · `BubbleMetaballView.kt`)
- PNG 1장을 통째로 흔드는 대신 `Canvas.drawBitmapMesh`(6×6 정점)로 **다리 8개만** 앞뒤로 뻗었다 접힙니다 — 가운데 몸통(열 2·3)과 맨 위·아래 행은 고정.
- **교차 4족 보행**: 왼L1·오R2·왼L3·오R4 한 조 vs 왼L2·오R1·왼R3·오R4 반대 조(180° 위상차) — `legOffsetY(legIndex, side, phase, energy)`(±4.5%) · `legLiftX`(살짝 들림, 최대 2.8%) · `buildLegMesh`.
- 정지(에너지 0)일 때도 **0.15배 미세 떨림**은 남고, 드래그·맴돌기(Orbit)·혼자 산책 모두에서 같은 메시 보행이 돌아갑니다.

### 5. 황금 밸런스 물리 — 안 던지면 원래 자리 복귀 (`DockEdgeGeometry.kt` · `ReleaseVelocity.kt` · `FloatingBubbleService.kt` · `SpiderWeb.kt`)
- **안 던졌을 때는 원래 자리로**: 드래그 시작 시점의 `originEdge · originCenterX · originCenterY` 를 저장하고, `ACTION_UP` 에서 `predictRelease` 가
  **던지기(≥ 300dp/s)** 면 속도 방향 ray-to-edge 비행 + 착지 햅틱(`vibrateLand`), **안 던짐(< 300dp/s 또는 0.11초+ 멈칫 정지)** 이면 가장 가까운 벽이 아니라 **처음 도킹돼 있던 자리로 쫀득하게 되돌아가 합체**합니다.
- `FLING_THRESHOLD_DP_S` 180 → **300** · `ReleaseVelocityTracker` 최근 변위 100 → **70ms** · 피크 120 → **80ms** · 멈칫 정지 판정 **110ms**(`STILL_PAUSE_MS`, 1.5px 이상 움직임 기준 `isStillPaused`) · 비행 **0.13~0.30초**.
- `BRIDGE_SNAP_FACTOR` 1.6 → **2.0** · `DRAG_SPAN_FACTOR` 1.6 → **2.0** · low-pass 오프셋 38 → **28/s** · 방향 24 → **17/s** · 회전 24 → **18/s** · 복귀 28 → **22/s**.
- **v1.5.1 의 4방향 도킹 좌표계(오버레이 콘텐츠 프레임 기준)와 수평 펄스 아이콘은 그대로 유지**합니다.

### 6. 검증
- 4컷 실제 수식 미리보기: `/workspace/tmp/yeoboseyo-v153-preview.png` — ① 도킹(펄스 물방울) ② 당기는 중(가늘어지는 장력 브릿지 + 0.70x 뽑혀 나오는 타란툴라) ③ `톡!` 직후(벽 쪽 뾰족한 잔여 꼬리 + 1.12x 팝인) ④ 꼭지 탄성 복원 & 짙은 웹 위 아장아장(다리 메시).
- 단위 테스트 **291건 전부 통과** (v1.5.1 277건 중 변경 상수 단언만 갱신 + 신규 `V153TensionBridgeTest` 14건) · `lintRelease` **오류 0건**(경고 14건, v1.5.1 과 동일 범주)
- 버전 `1.5.3` (`versionCode 11`) · 릴리스 서명 키 동일(SHA-256 `9995996956ee79d562f73c78787fa613a67238c1424cdb48aed283d9b7ae3fc2`)
- APK: `Yeoboseyo-v1.5.3.apk` — **1,691,547 bytes**, SHA-256 `94dce6485e961972b4df14f40bfd3a41aaa144a91c88b688296071210c694b47`
- 한계: 에뮬레이터 미보유로 **실기기 미검증**(JVM 순수 기하·소스 계약 테스트와 실제 수식 미리보기로 검증).

## v1.5.1 변경 사항

> v1.5.0 실기기 스크린샷 2장 제보 — **"좀 이상한뎅??"** (상단 `TOP` 도킹 물방울이 화면 맨 위가 아니라 아래 허공에 떠 있고, 하단 `BOTTOM` 도킹은 회전·클립·펄스가 깨져 검은 사각형 잔상처럼 잘림) + 실기기 테스트 후 **"생각보다 손맛이 떨어지는데?" → "보내는 방향으로 잘 안가.. 너무 쫀듯하기도 한거 같기도 하고"** — 를 모두 반영했습니다.

### 1. 상·하 도킹 버그의 근본 원인과 수정 (`BubbleMetaballView.kt` · `FloatingBubbleService.kt` · `DockEdgeGeometry.kt` · `Metaball.kt`)
- **근본 원인: 오버레이 창 좌표계와 화면 좌표계 불일치**
  - `TYPE_APPLICATION_OVERLAY` 창(전체 화면 메타볼 캔버스·버블 터치 창)은 실제로는 **상태바(컷아웃 포함) 아래 ~ 내비게이션 바 위 "콘텐츠 프레임"** 에 배치된다(실기기 스크린샷 실측: 캔버스 y=0 이 상태바 바로 아래, 캔버스 맨 아래가 내비게이션 바 바로 위).
  - v1.5.0 서비스는 **화면 전체 크기(currentWindowMetrics.bounds)** 로 도킹 경계를 잡고 거기에 다시 `topSafePx`(상태바+8dp)·`bottomSafePx`(내비 바+8dp)를 더했다. 캔버스 높이는 프레임 높이(`height`)인데 서비스의 `centerY` 는 화면 좌표라서:
    - **TOP**: 캔버스 벽을 `topSafePx`(44dp)에 그린 데다 캔버스 원점이 이미 상태바 아래(≈40dp)여서 → 물방울이 화면 맨 위가 아니라 **약 84dp 아래 허공**에 떠 보였다.
    - **BOTTOM**: `lcx = (h − bottomSafePx) − centerY` 가 음수(≈ −34dp)가 되어 "벽에서 0.15R"로 보정된 물방울이 **위쪽 벽에 거꾸로** 그려지고, 캔버스 아래 경계에서 잘려 검은 사각형 잔상처럼 보였다. 펄스 아이콘도 같은 음수 좌표를 따라가 반쪽만 보였다. (안전 여백을 내비 바 높이만큼 이중 차감해 애초에 내비 바 위 ~96dp 허공에 떠 있었다)
    - **펄스 아이콘 회전**: 상·하 도킹은 캔버스를 ±90° 회전해 그렸기 때문에 아이콘까지 90° 돌아가 있었다.
- **수정**
  - 서비스: 도킹 기하를 **오버레이 캔버스(콘텐츠 프레임) 좌표계**로 통일 — `computeFrameSize()`(statusBars ∪ displayCutout ∪ navigationBars 인셋을 뺀 크기, API 30 미만은 상태바·내비 dimen 폴백) + 캔버스 `onSizeChanged` 콜백(`onOverlaySizeChanged`)으로 실제 배치 크기를 1:1 기준으로 삼는다. 화면 회전 시 다시 잰다.
  - `DockEdgeGeometry.bounds` · `MetaballGeometry.blobForEdge/edgeFor/gapToEdge` 에서 상태바·내비 인셋을 **제거**하고 벽을 캔버스 경계 그 자체(좌 0 · 우 W · 상 0 · 하 H)로 둔다. 상·하 착지의 가로 클램핑은 물방울 어깨 반폭 `1.92R` 안쪽 → 좌우 모서리에서도 잘리지 않는다.
  - `BubbleMetaballView.drawDockedDrop`: TOP 은 캔버스 y=0(`lcx = centerY`), BOTTOM 은 캔버스 y=h(`lcx = h − centerY`)에 벽을 그려 평평한 변이 캔버스 경계에 1px도 뜨지 않게 밀착.
  - 상·하 도킹의 **펄스 아이콘은 회전하지 않고 화면 기준 똑바로(수평)** 벽에서 살짝 안쪽(0.06R)의 벌브 중앙에 그린다(`drawPulseScreen`). 착지 스쿼시도 벽 선을 축으로 화면 축에 맞게 적용.
  - 웹 앵커·로밍 안전영역·다이얼 레이아웃·터치 창 클램핑도 같은 프레임 좌표계로 정리.

### 2. 손맛 튜닝 — "보내는 방향으로 잘 안 가" · "너무 쫀득" (`DockEdgeGeometry.kt` · `ReleaseVelocity.kt` 신규 · `FloatingBubbleService.kt` · `SpiderWeb.kt`)
- **던지기 임계 420 → 180dp/s**: 일상적인 가벼운 스와이프(200~380dp/s)도 대부분 velocity 방향 ray 가 처음 만나는 벽으로 날아간다(180dp/s 미만은 가장 가까운 벽).
- **떼기 직전 멈칫 보정 (`ReleaseVelocityTracker`)**: `VelocityTracker.computeCurrentVelocity(1000, maxVel)` 값이 작아도 최근 100ms 변위 속도 · 최근 120ms 프레임 피크 방향을 함께 보고, 임계 이상인 후보 중 의도한 방향 벡터를 고른다(200ms 넘게 완전히 멈춰 놓으면 던지기 아님).
- **민첩한 추종**: 거미 오프셋 low-pass `20 → 38/s`, 방향 `10 → 24/s`, 회전 `14 → 24/s`, 복귀 `16 → 28/s` — 손가락과 찰떡처럼 경쾌하게 따라붙는다.
- **비행 0.14~0.42 → 0.10~0.24초**: 휙! 하고 빠릿하게 붙는다. 착지 순간 `vibrateLand()` — 14ms·진폭 140의 가볍고 똑똑한 1틱.
- **detach 를 짧고 똑 부러지게**: 액체 다리 끊김 `2.4R → 1.6R`(`BRIDGE_SNAP_FACTOR`), 거미 변신 진행도 기준 거리 `2.2R → 1.6R`(`DRAG_SPAN_FACTOR`).

### 3. 검증
- 4방향 실제 수식 미리보기 4컷: `/workspace/tmp/yeoboseyo-v151-dock-preview.png` — LEFT/RIGHT/TOP/BOTTOM 각각 캔버스 경계선(파란 선)에 평평한 변이 밀착, TOP 은 상태바 바로 아래·BOTTOM 은 내비 바 바로 위, 펄스 아이콘 수평·중앙, 클립 0.
- 단위 테스트 **277건 전부 통과** (v1.5.0 266건 + `DockEdgeGeometryTest` +1 + 신규 `V151DockFixTest` 10건) · `lintRelease` **오류 0건**(경고 14건)
- 버전 `1.5.1` (`versionCode 10`) · 릴리스 서명 키 동일(SHA-256 `9995996956ee79d562f73c78787fa613a67238c1424cdb48aed283d9b7ae3fc2`)
- APK: `Yeoboseyo-v1.5.1.apk` — **1,691,547 bytes**, SHA-256 `713dd062eb17db69f5a28e73e39a8b6173b1780d216204b1e0ed718c51b756c0`

## v1.5.0 변경 사항

> v1.4.0 실기기 사용 피드백 — **"타란툴라 좋아! 색만 좀 더 화려하게"**, **"걷는 효과 넣을 수 있어?"**, **"거미줄 조금만 더 짙게"**, **"심심할 때 그냥 혼자서 기어다니는 모드도 만들면 멍때리기 좋을 것 같은뎅??"**, **"혼자 산책 모드를 쉽게 켜고 끌수 있어?"**, **"아래 위에서 달라 붙게 해줘"**, **"던지는 방향을 붙도록. 지금은 수평 수준인것 같아"** — 를 모두 반영했습니다.

### 1. 귀여운 타란툴라 스킨 2종 + 설정 선택 (`core/SpiderSkin.kt` · `drawable-nodpi/ic_spider_*.png` · `YeoboseyoUi.kt`)
- **레드니(기본, `redknee`)** — 검은 몸에 주황·빨강 무릎 무늬 · **사파이어 블루(`sapphire`)** — 파랑·금색 무릎 무늬. 둘 다 512×512 투명 RGBA 비트맵을 `drawable-nodpi` 에 원본 그대로 넣었습니다.
- 설정 탭 `드래그 거미 웹 변신` 카드 안에 **스킨 선택 칩 2개**(작은 미리보기 썸네일 + `레드니` / `사파이어 블루`, 선택 시 테마색 테두리)를 추가했습니다. `AppSettings.spiderSkin`(기본 레드니)으로 저장됩니다.
- **눈 방향 보정**: 두 타란툴라 모두 **귀여운 눈이 이미지 아래(+Y)를 향하므로** 회전 공식을 `atan2(vy, vx) + 90°` → **`atan2(vy, vx) − 90°`** 로 바꿨습니다 — 오른쪽으로 이동하면 회전 −90° 로 눈이 정면 오른쪽을 봅니다. 단위 테스트가 회전 행렬로 눈 벡터가 이동 방향과 일치하는지 확인합니다.

### 2. 아장아장 걷기 (Walking Gait) (`core/SpiderGait.kt` 신규 · `BubbleMetaballView.kt` · `FloatingBubbleService.kt`)
- 이동 거리(dp)에 따라 누적되는 `walkPhase`(한 사이클 22dp, 빠른 드래그는 최대 22rad/s 로 제한) + 속도 비례 보행 에너지(`energy`) low-pass.
- **좌우 교차 스쿼시·스트레치**: `scaleX = 1 + 0.065·sin(phase)·e`, `scaleY = 1 − 0.055·sin(phase)·e`
- **통통 보행 틸트**: `tiltDeg = 10°·sin(phase/2)·e` — 속도가 빠를수록 경쾌하게, 멈추면 0° 로 부드럽게 수렴
- **발걸음 바운스**: `bobDp = 1.6dp·|sin(phase)|·e` (수직 축으로 톡톡)
- **가만히 멈추면** 1.5Hz 의 아주 은은한 호흡 맥동(±1.8%)만 남습니다.
- 이동 중 진행 방향 뒤로 **아주 은은한 실크·발자국 점 2~3개**가 26dp 간격으로 떨어져 0.35초 동안 사라집니다(`FootprintTrail`, 최대 3개).

### 3. 거미줄 조금 더 짙게 (`core/SpiderWeb.kt` · `BubbleMetaballView.kt`)
- `WEB_MAX_ALPHA` `0.85 → 0.96`, 선 두께 `1.6dp → 2.0dp`, 어두운 받침 `+1.0dp → +1.2dp` · 받침 알파 `0.55 → 0.68` — 밝은/어두운 앱 위에서도 훨씬 선명한 🕸 거미줄.

### 4. 혼자 산책 모드 (멍때리기 펫, 기본 OFF) + 빠른 토글 2가지 (`core/SpiderRoamController.kt` 신규 · 알림 · 다이얼)
- 설정 탭 `드래그 거미 웹 변신` 카드 안 스위치 **`혼자 산책 모드 (멍때리기)`** — "켜 두면 가만히 있을 때 타란툴라가 거미줄 위를 혼자 슬슬 기어다니며 먹잇감을 쫓아가요" (기본 **OFF**).
- 켜져 있고 평소 대기 상태(STT·다이얼·캡슐 미열림, 손 안 댐)일 때: 도킹 앵커 기준 **은은한 웹(α 0.50)** + **먹잇감 3~4마리**를 띄우고, 가장 가까운 먹잇감을 향해 **45~65dp/s** 로 부드럽게 곡선 회전(260°/s)하며 걸어가 **10dp 안에 오면 톡 잡아먹고**(+1/+2 팝업 · 15ms 진동) **1.2~2.5초 쉬었다가** 다음 먹잇감으로 이동합니다(잡은 만큼 보충 · 안전 영역 좌우 36dp · 상단 100dp · 하단 96dp).
- **터치 보호**: 산책 중 타란툴라가 있는 자리로 **작은 터치 박스 창이 따라다녀** 어디서든 1탭 → 즉시 STT(물방울 도킹 자리로 복귀 후 `듣고 있어요…`), 길게(0.4초) → 다이얼, 드래그 → 사용자 드래그 우선(산책 취소), 스위치를 끄면 **즉시 물방울 도킹 복귀**. `FLAG_NOT_TOUCHABLE` 캔버스라 다른 앱 사용은 방해하지 않습니다.
- **빠른 토글 ① 알림**: 상시 포그라운드 알림에 `산책 켜기` / `산책 끄기` 액션 버튼(`ACTION_TOGGLE_ROAM`) — 누르면 설정값을 뒤집고 알림 문구·버튼 라벨·산책 상태를 즉시 갱신합니다.
- **빠른 토글 ② 다이얼**: 부채꼴 다이얼의 닫기 ✕ 정반대쪽에 **32dp 원형 산책 미니 버튼**(ON = 테마색 + 미니 타란툴라 글리프, OFF = 어두운 반투명) — 탭하면 즉시 토글 + 짧은 햅틱 + 다이얼이 닫힙니다(켜지면 바로 산책 시작).

### 5. 좌·우·상·하 4방향 화면 가장자리 도킹 (`core/DockEdgeGeometry.kt` 신규 · `Metaball.kt` · `BubbleMetaballView.kt` · `RadialDial.kt`)
- **`DockEdge { LEFT, RIGHT, TOP, BOTTOM }`** — 손을 뗀 위치에서 가장 가까운 4방향 가장자리로 스냅하고, 마지막 가장자리를 `AppPrefs` 별도 키 `dockEdge`(기본 RIGHT)에 저장합니다. 기존 좌우 도킹 저장값(bubbleX/Y)·설정도 그대로 호환됩니다.
- **상·하 도킹 물방울**: 캔버스를 ±90° 회전한 로컬 프레임에서 **같은 접선 원호(G1) 곡선**을 그려 상단 벽에는 아래로 볼록, 하단 벽에는 위로 볼록한 물방울이 이음새 0% 그대로 녹아 붙습니다.
- **안전 여백**: 상단은 상태바 + 카메라 펀치홀(디스플레이 컷아웃) 아래, 하단은 시스템 내비게이션 바 위 안쪽으로만 붙어 버튼을 가리지 않습니다.
- **다이얼 4방향**: `DialSide { LEFT, RIGHT, UP, DOWN }` — 좌·우 벽은 기존 그대로, **상단 도킹은 아래쪽 반원(DOWN)**, **하단 도킹은 위쪽 반원(UP)** 으로 펼쳐집니다. 닫기 ✕·산책 미니 버튼은 부채꼴 축의 수직 양쪽(좌우 벽이면 위·아래, 상·하 벽이면 좌·우)에 놓여 어떤 칩과도 겹치지 않습니다(2~12개 전수 테스트).

### 6. 던진 방향대로 직선 비행 스냅 (`DockEdgeGeometry.predictLanding` · `FloatingBubbleService.startWallSnap/stepWallSnap`)
- `VelocityTracker` 의 `ACTION_UP` 속도 `(vx, vy)` 로 **던지기 임계값 420dp/s** 이상이면 출발 중심에서 속도 방향 반직선이 도킹 사각형의 네 변 중 **가장 먼저 만나는 교차점**을 계산해 그 가장자리·좌표에 착지합니다 — 오른쪽 위로 휙 던지면 실제 궤적이 먼저 닿는 곳(오른쪽 벽 상단 / 상단 벽 오른쪽)에 정확히 붙습니다.
- 420dp/s 미만으로 가볍게 놓으면 현재 위치에서 가장 가까운 4방향 가장자리로 부드럽게 스냅합니다.
- 비행은 출발점 → 착지점 **직선 + ease-out cubic** (`flightDuration` 0.14~0.42초) — x·y 가 함께 대각선으로 움직이고, 날아가는 동안에만 도착 가장자리 벽 접점 → 거미로 **팽팽한 실크 1가닥**이 그려집니다. 착지하면 스쿼시·스트레치 + 진동 + 모핑 복귀.

### 7. 버전·검증
- 버전 `1.5.0` (`versionCode 9`) · 릴리스 서명 키 동일(SHA-256 `9995996956ee79d562f73c78787fa613a67238c1424cdb48aed283d9b7ae3fc2`)
- JVM 단위 테스트 **266건 전부 통과** (v1.4.0 214건 + v1.5.0 신규 52건: `DockEdgeDialTest` 6 · `DockEdgeGeometryTest` 12 · `SettingsV150CodecTest` 6 · `SpiderGaitTest` 8 · `SpiderRoamControllerTest` 7 · `V150SourceContractTest` 13)
- `lintRelease` **오류 0건** (경고 16건 — 기존 범주 + `status_bar_height` 인셋 안내 1건 · 사용 안 하는 `ic_bubble_spider.png` 1건)
- APK: `Yeoboseyo-v1.5.0.apk` — **1,691,547 bytes**, SHA-256 `c4a58f82dc883c9ee69b4ff809eec962ccc3ae281144ac2e87537197d56d6179`
- 미리보기: `/workspace/tmp/yeoboseyo-v150-preview.png` (3컷: 레드니 + 짙은 웹 + 눈 방향 −90° / 사파이어 블루 + 아장아장 걷기 + 발자국 / 혼자 산책 모드)

## v1.4.0 변경 사항

> v1.3.0 실기기 사용 피드백 — **"그물은 투명도를 낮춰서 좀 더 잘보이도록해줘 그리고 드래그할 때 거미가 손가락 바로 밑에있어서 잘 안보여 손가락 밖으로 기어나오도록하고 거미줄을 이동할 때는 꼬리에 연결된 거미줄은 필요없을거 같아 바로 반대쪽으로 이동할 때만 그리고 거미줄 🕸 모양으로 화면 끝까지 거미줄에는 랜덤으로 먹잇감을 놔두고 지나가면 득점? 형태 어때?"** — 와 버그 제보 **"뒤로가기 버튼으로 취소가 안되네?"** 를 모두 반영했습니다.

### 1. 화면 끝까지 꽉 차는 선명한 🕸 풀 거미줄 (`core/SpiderWeb.kt` · `BubbleMetaballView.kt`)
- **투명도 낮춤(더 진하고 잘 보이게)**: 웹 최대 알파 `0.50 → 0.85` (`WEB_MAX_ALPHA`), 선 두께 `1.2dp → 1.6dp` + 어두운 받침 `+1.0dp`(검정 ×0.55) 이중 톤 — 기본 차콜 테마의 `#E8EAEE` 실선이 밝은 앱·어두운 앱 위에서도 칼같이 보입니다.
- **360° 풀 웹**: 반쪽 부채꼴(±74°) 대신 **방사선 12가닥(360° 균등 30° 간격, 수평·수직 포함)** + **오목한 동심 나선 8겹**(`0.14 … 1.00`, `RING_SAG 0.80`, 가닥 `i → (i+1)%12` 닫힌 고리)이 **화면 네 모서리 끝까지** 펼쳐집니다.
  - 중심은 도킹 앵커를 화면 중앙 쪽으로 `CENTER_BIAS 0.30` 만큼 당긴 편향점(`webCenter`), 최대 반지름은 중심에서 가장 먼 모서리까지의 거리(`coverRadius` ≤ `hypot(screenW, screenH)` — 중심이 모서리에 있으면 정확히 그 값)입니다.
  - 진행도에 따라 반지름 `0.55 → 1.0 × coverR` · 알파 `0 → 0.85`, 손을 떼고 착지하면 **0.45초**에 걸쳐 스르륵 사라집니다. 거미 가까운 가닥의 장력 휨(quadratic)은 거미의 시각적 중심 기준으로 그대로 동작합니다.
- **미리보기**: `/workspace/tmp/yeoboseyo-v140-preview.png` (3컷: 풀 웹+먹잇감 / 손가락 밖 거미+포획+배지 / 비행 실크).

### 2. 손가락 밖으로 거미 기어나오기 — 터치 오프셋 42~48dp (`core/SpiderWeb.kt` `SpiderOffsetGeometry` · `FloatingBubbleService.kt`)
- 드래그 중 거미의 **시각적 중심**을 터치 지점에서 `기본 (0, -44dp) + 드래그 방향(dirX·16dp, dirY·10dp)` 만큼 어긋나게 그립니다 — 어느 방향으로 끌어도 거미는 항상 손가락 **위쪽**이고, 벡터 크기는 항상 **42~48dp**(위로 끌면 -48dp, 아래로 끌면 -42dp)로 보정됩니다.
- 드래그 방향 단위 벡터(`DIR_SMOOTH_RATE 10/s`)와 오프셋(`SMOOTH_RATE 20/s`)을 low-pass 스무딩하고, `clampToScreen` 으로 거미 시각 중심이 화면 밖으로 나가지 않게 오프셋을 줄입니다.
- 실제 터치 타깃·스냅 판정 좌표는 손가락(버블 창) 그대로이며, 손을 떼면 오프셋이 `RETURN_RATE 16/s` 로 **0 에 부드럽게 합쳐져** 벽 착지 물방울과 정확히 겹칩니다.

### 3. 꼬리 실크 라인은 **벽으로 날아가는 동안에만** (`SpiderWebGeometry.silkVisible` · `BubbleMetaballView.drawSilk`)
- **거미줄 위를 드래그해 이동하는 동안에는 꼬리 실크를 그리지 않습니다.**
- 손을 떼고 `WallSnapMotion` 으로 벽(반대쪽 벽 포함)까지 날아가는 동안에만, 거미 꼬리 → **도착 벽 앵커**(착지 중심 높이, 좌우 벽 가장자리)로 **팽팽한 직선 실크 한 가닥**(1.4dp + 받침, α 0.85)을 그립니다. 벽에 착지하는 순간 사라집니다.

### 4. 거미줄 랜덤 먹잇감 & 지나가면 득점 미니게임 (`core/SpiderPreyGame.kt` 신규)
- **스폰**: 드래그로 웹이 펼쳐지기 시작할 때(드래그 세션당 1회) 웹 **방사선 × 동심 고리 교차점** 중 화면 안전 영역(좌우 20dp · 상단 84dp · 하단 48dp) 안쪽이면서 현재 터치/거미에서 **80dp 이상** 떨어진 자리에 **랜덤 4~5마리**를 놓습니다(먹잇감끼리 44dp 이상).
- **먹잇감 2종** (순수 Canvas 미니멀 그래픽, 반지름 7dp, 둥실거림 + 날갯짓):
  - **날개 파리**(`PreyKind.FLY`, `+1점`) — 타원 몸통 + 반투명 날개 2장(9Hz 파닥임) + 머리
  - **황금 반딧불**(`PreyKind.FIREFLY`, `+2점`, 28% 확률) — 골드 코어 + 은은한 후광(2.1Hz 맥동) + 작은 날개
- **포획/득점**: 드래그 중 **거미 시각적 중심**(손가락 + 오프셋)과 먹잇감 중심 거리가 `hitRadius = R × 1.15` 이내면 즉시 포획 → **15ms 짧은 햅틱**(`vibrateTick`) + **"+1/+2" 플로팅 텍스트 + 퍼지는 파동 링**(0.6초 떠오르다 페이드아웃) + 점수 누적. 이번 드래그에서 다 잡으면 **새 교차점에 3~4마리 리스폰**합니다.
- **점수 배지**: 드래그 세션 동안 화면 상단 중앙(상태바 바로 아래)에 반투명 알약 배지 `🕷 3 · BEST 12`(미니 거미 글리프 + 현재 점수 + 최고 기록). 웹이 사라질 때 함께 페이드아웃됩니다.
- **최고 기록 저장**: `AppPrefs` 별도 키 `spiderHighScore`(기본 0) — **기존 `SettingsCodec` 13필드는 그대로**(하위 호환 유지). 설정 탭 `드래그 거미 웹 변신` 카드 아래에 `최고 기록: N점` 을 작게 보여 줍니다. `spiderDragEnabled` OFF 면 거미·웹·먹잇감·배지 모두 비활성.

### 5. (버그 수정) 뒤로가기 버튼으로 다이얼·캡슐 취소
- 원인: 다이얼(`RadialDialView`)·하단 캡슐 오버레이 창에 `FLAG_NOT_FOCUSABLE` 이 있어 `KEYCODE_BACK` 이 창으로 오지 않았습니다.
- **다이얼 창**: `FLAG_NOT_FOCUSABLE` 제거(`FLAG_NOT_TOUCH_MODAL | FLAG_ALT_FOCUSABLE_IM` — 열려 있는 동안에만 포커스, 닫히면 `removeView`), 뷰 `isFocusableInTouchMode = true` + `requestFocus()`, `dispatchKeyEvent` 의 `KEYCODE_BACK`(DOWN 소비 · UP 에서 `dismissDial()` → `closeDial()`) + API 33+ 예측형 뒤로가기 `OnBackInvokedCallback` 을 `onAttachedToWindow`/`onDetachedFromWindow` 에서 등록/해제.
- **하단 캡슐 창**: 같은 방식으로 포커스를 받아 뒤로가기로 `closeCapsule()` (`OnKeyListener` + `OnBackInvokedCallback`, `removeCapsuleWindow` 에서 해제). `FLAG_ALT_FOCUSABLE_IM` 로 소프트 키보드 간섭도 막습니다.
- 평소 버블 창·메타볼 캔버스는 기존대로 `FLAG_NOT_FOCUSABLE` — 다른 앱의 키 입력·뒤로가기를 방해하지 않습니다.
- 기존 기능 100% 보존: 평소 도킹(0.92R 물방울 + 보이스 펄스), 1탭 → STT, STT 중 1탭 → 다이얼, 0.4초 길게 → 다이얼, 다이얼 중심 버블 탭 → 설정, 부채꼴 다이얼 겹침 0%, 인앱 모달, 5초 꾹 누르기, 플로팅 버튼 스위치, `spiderDragEnabled` 토글.

### 6. 버전·검증
- 버전 `1.4.0` (`versionCode 8`) · 릴리스 서명 키 동일(SHA-256 `9995996956ee79d562f73c78787fa613a67238c1424cdb48aed283d9b7ae3fc2`)
- JVM 단위 테스트 **214건 전부 통과** (v1.3.0 181건 + v1.4.0 신규 33건: `SpiderOffsetTest` 6 · `SpiderPreyGameTest` 9 · `V140SourceContractTest` 13 · `SpiderWebGeometryTest` +5)
- `lintRelease` **오류 0건** (경고 13건 — 기존 11건 + `status_bar_height` 내부 인셋 리소스 안내 2건)
- APK: `Yeoboseyo-v1.4.0.apk` — **1,306,611 bytes**, SHA-256 `8a416d5b41d07f218b0e6648d3587a9c17042ac1e148bc9f487cfedc0b22605d`

## v1.3.0 변경 사항

> 사용자가 직접 던진 아이디어 — **"붙어 있을 땐 음성 파형인데 끌면 끈끈이에서 거미로 변하면서 화면에는 거미 웹이 생기고 드래그하면 점점 진해지면서 웹을 거미가 타고 움직이는거 어때?"** — 와 실기기 스크린샷 피드백 2건(**"여기서 한번 더 누르면 설정열어줘 5초 기더리는거 너무 오래걸려"**, **"여기서도 한번 더 누르면 더이얼 열어줘"**)을 함께 반영했습니다.

### 1. 🕷️ 드래그 거미 웹 변신 (설정 ON/OFF, 기본 ON)
- **평소(도킹, 진행도 0)**: v1.2.1 그대로 — 완만한 물방울 도킹 + 보이스 펄스 라인, 거미·웹 없음.
- **끌어떼면(진행도 0→1)**: 드래그 거리 `dragDist / (R · 2.2)` 를 0..1 로 클램프한 뒤 smoothstep 이징(`SpiderWebGeometry.dragProgress`).
  - 물방울 본체(알파 `×(1-morph)`, 18% 오므라듦) + 보이스 펄스 아이콘이 **크로스페이드 + 스케일**되며 `drawable-nodpi/ic_bubble_spider.png`(512×512 RGBA, 미니멀 매트 블랙 거미, 원본 픽셀 그대로 `inScaled=false`) **거미**로 변신(시작 스케일 0.55 → 1.0, 비트맵 한 변 = `2.6R`, 두흉부+복부 중심 피벗 `(0.50, 0.585)`).
  - 액체 다리가 가늘어지다 '톡' 끊기면서 **가느다란 실크 라인**(1.3dp · 살짝 처지는 quadratic, 앵커→거미)이 도킹했던 벽 지점과 거미를 잇습니다.
  - 거미는 **드래그 방향**(`atan2(vy, vx) + 90°`, −180..180 정규화)으로 **low-pass 스무딩**(`1-e^{-14·dt}`, 최단 경로 각도차)으로 따라가고, **±6° · 2.4Hz 걷기 흔들림**을 더해 살아있게 움직입니다.
- **화면 거미 웹**: 도킹했던 벽 가장자리 앵커(`webAnchorX/Y`)를 중심으로 화면 안쪽(±74°, 전체 148°)에 **방사형 9가닥 + 오목한 동심 나선 5겹**(`RING_SAG 0.80`)이 펼쳐지며,
  - 진행도에 따라 **알파 0 → 0.50**(`WEB_MAX_ALPHA`, 요구 0.42~0.55) · 반지름 0.55 → 1.0(최대 `min(화면높이×0.62, max(화면폭×0.96, 8R))`)로 점점 진해집니다.
  - 선은 1.2dp 안티에일리어싱, **어두운 받침(검정 ×0.45) + 테마 대비 실선(`iconOnAccent` — 기본 차콜 테마 → #E8EAEE)** 2회 그리기로 밝은 앱·어두운 앱 위 모두에서 은은하되 확실히 보입니다.
  - **장력 휨**: 거미와 가까운 가닥은 `tensionControl` 이차 베지어 제어점이 거미 쪽으로 최대 `0.16R` 당겨지고, 나선 링은 그 휜 가닥 위에 오목하게 이어집니다.
- **손을 떼면**: 거미로 변신한 채 스냅 비행 → **벽에 찰싹 붙는 순간** 거미→물방울 모핑 복귀(0.16초, smoothstep) + 거미 웹은 **0.40초**에 걸쳐 스르륵 페이드아웃(진행도는 유지된 채 배수만 감소, 60fps 프레임 루프 `spiderAnimating`).
- **설정 토글**: `AppSettings.spiderDragEnabled: Boolean = true`(기본 ON) · `SettingsCodec` **13필드** 확장(12번째 필드). **v1.0.0(7필드)·v1.0.1(8필드)·v1.1.0/1.1.1(11필드)·v1.2.0/1.2.1(12필드) 저장값은 모두 기본 ON(true)** 으로 안전 복원. 설정 탭에 `드래그 거미 웹 변신` 스위치(보조 문구 `버블을 끌면 거미로 변신해 거미줄을 타고 이동해요`) — OFF 면 거미·웹 없이 v1.2.1 물방울 그대로.
- **미리보기**: `/workspace/tmp/yeoboseyo-v130-preview.png` (실제 수식 + 실제 거미 PNG 4컷: 평소 → 30% 변신 → 100% 드래그 → 반대벽 착지 복귀).

### 2. 다이얼이 열린 상태에서 가운데 버블을 한 번 더 탭 → 설정 화면 **바로** 열기
- 실기기 스크린샷: 부채꼴 다이얼 가운데 버블을 보며 **"여기서 한번 더 누르면 설정열어줘 5초 기더리는거 너무 오래걸려"**.
- `RadialDialView` 의 중심 버블(보이스 펄스 라인, 텍스트 말풍선이 없는 길게 누르기 다이얼)을 **새 DOWN→UP 탭**하면 → 다이얼을 닫고 `MainActivity` 설정 탭(tab 0, `EXTRA_OPEN_SETTINGS`)으로 즉시 이동(`onDialCenterTap`).
  - 다이얼을 여는 **첫 길게 누르기 터치는 DOWN 이 버블 창에서 시작**하므로 다이얼 뷰는 그 UP 을 받지 않고 → **열린 뒤의 새 탭만** 설정을 엽니다. 손가락이 중심 버블 밖으로 움직이면 취소.
  - 기존 `longPressSettingsEnabled` 토글을 그대로 따릅니다(OFF 면 중심 탭은 기존처럼 다이얼만 닫음). **5초 꾹 누르기 → 설정 열기**는 그대로 유지(진행 링·5초 트리거·드래그 취소·OFF 시 비활성 전부 보존).
  - 설정 토글 문구를 `다이얼 중심 버블 탭으로 설정 열기 · 버블 5초 꾹 눌러 설정 열기` — `다이얼이 열린 상태에서 가운데 버블을 한 번 더 누르면 앱 설정이 바로 열려요 / 버블을 떼지 않고 5초 누르면 앱 설정이 열려요` 로 다듬었습니다.

### 3. 부채꼴 다이얼 아이콘·라벨 겹침 수정 (실기기 스크린샷의 라벨 침범 제거)
- 실기기 스크린샷에서 6개 아이콘이 아래 아이템의 라벨(`클립보드`·`Gemini`·`피클`·`LinkDeck`·`카카오톡`)을 정면으로 덮던 문제.
- **라벨 상시 표시 제거**: 비선택 아이템 아래 라벨을 아예 그리지 않습니다 — 깔끔한 원형 아이콘만(아이콘이 없는 항목은 첫 글자만 원 안에).
- **선택 이름 배지**: 손가락이 닿거나 하이라이트된 항목 **하나만** `drawSelectionBadge` 로 알약 배지 강조(테마 포인트 색 + 자동 대비 글자, 이름 전체 — 길면 말줄임).
  - 배지 위치는 순수 기하 `RadialDialGeometry.selectionBadgeCenter` — **부채꼴 전체(모든 칩 + 중심 버블·말풍선)의 가장 위쪽 끝보다 `BADGE_GAP_DP(10dp)` 위**라 어떤 칩과도 겹침 0%(위 공간이 없으면 부채꼴 아래로). 화면 안으로 클램핑합니다.
- **칩 슬림화 + 간격 확대**: 칩 지름 42 → **40dp**(2단 바깥 40 → **38dp**), 겹침 방지 여유분 `GAP_EXTRA_DP` 2 → **6dp** → 6개(140°)일 때 인접 칩 가장자리 여백 **5.0dp**(기존 약 2dp), 7개 이상은 기존처럼 2단(93/128dp)에 최소 여백 18dp. 아이콘·카드·여백을 줄여 줍니다.
- **미리보기**: `/workspace/tmp/yeoboseyo-v130-dial-preview.png` (6개·7개, 선택 배지 포함 — 겹침 0 확인).

### 4. '듣고 있어요…' STT 진행 중 버블을 한 번 더 탭 → 인식 마무리 + 다이얼 즉시 열기
- 실기기 스크린샷(하단 `듣고 있어요...` 캡슐 + 가장자리 버블): **"여기서도 한번 더 누르면 더이얼 열어줘"**.
- `onBubbleTap()` 이 `LISTENING` 에서 `finishListeningToDial()` 호출:
  - **인식된 텍스트(부분 결과 포함)가 있으면**: 캡슐의 `완료` 와 같은 `completeWith(text)` — 히스토리 기록 후 설정된 공유 UI(기본 부채꼴 다이얼 + 텍스트 말풍선)를 바로 엽니다.
  - **아직 아무 말도 못 들었으면**: 인식을 깔끔하게 취소(`stopRecognition(cancel = true)`)하고 **빈 부채꼴 다이얼(PRESELECT)** 을 엽니다 — 가운데 버블 탭 → 설정, 앱 아이콘 선택 → 바로 말하기, ✕/바깥 탭 → 닫기.
- 기존 흐름 유지: 대기 중 1탭 → STT 시작 · 0.4초 길게 → 다이얼 먼저 · DONE/EMPTY 에서 1탭 → 다시 듣기.

### 5. 버전·검증
- 버전 `1.3.0` (`versionCode 7`) · 릴리스 서명 키 동일(SHA-256 `9995996956ee79d562f73c78787fa613a67238c1424cdb48aed283d9b7ae3fc2`)
- JVM 단위 테스트 **181건 전부 통과** (v1.2.1 140건 + v1.3.0 신규 41건: `SettingsV130CodecTest` 7 · `SpiderWebGeometryTest` 15 · `RadialDialV130Test` 7 · `V130SourceContractTest` 12). 기존 `CoreLogicTest`·`SettingsV12CodecTest` 의 필드 수(12→13)와 `V121SourceContractTest` 의 버전 고정(→ "1.2.1 이후로 올라갔는지") 3곳만 새 버전에 맞게 갱신했습니다.
- `lintRelease` **오류 0건** (경고 11건 — 모두 기존 범주: API 레벨 안내·내부 인셋·백업 규칙·불필요한 v26 폴더·시간 경과로 늘어난 GradleDependency. 새 코드 관련 경고 없음)
- APK: `Yeoboseyo-v1.3.0.apk` — **1,306,611 bytes**, SHA-256 `5ed3c51251d7b293e09d85e413f0df8c8feeb97ac3917071b0b9d88aa4bf9a12`

## v1.2.1 변경 사항

v1.2.0 실기기 피드백("동작은 잘하는데 안이쁜거 같아 이상해 억지로 붙여놓은 느낌", "마이크 모양이 좀 촌스러워")을 반영해 **도킹 모양과 버블 아이콘**을 다듬었습니다. 동작·물리·설정은 v1.2.0 그대로입니다.

### 1. 완만한 물방울 도킹 — 꺾임 0% 접선 원호 단일 Path, 테두리 이음새 제거
- **버블을 벽에 바짝**: 도킹 시 버블 중심이 벽에서 **`0.92R`** (`DOCK_SINK_FACTOR = 0.08`, 벽으로 살짝 파고듦). 기존처럼 10dp 여백에서 목이 길게 빠지지 않는다. 도킹된 버블 창의 좌상단 x 도 `0.08R`(몇 px)만큼 화면 밖으로 나가고, 저장 위치 판정은 `bubbleY ≥ 0` 으로 바꿔 왼쪽 벽의 음수 x 가 사라지지 않게 했습니다.
- **버블 원과 벽 직선에 동시에 정확히 접하는 원호(G1 연속)**: 위/아래 어깨는 반지름 **ρ = 0.92R** 인 원호 — 벽 접점 높이 `h = 1.92R`, 원 부착각 `θ = 90°`(원의 꼭대기). 벽 → 원호 → 원 → 원호 → 벽, 모든 이음점에서 접선이 일치해 꺾임이 0%입니다. `MetaballGeometry.blob()` 이 ρ·h·부착각을 풀고(`acos`, 제어점 기반 베지어 제거) 뷰는 `Path.arcTo` 만으로 하나의 닫힌 `Path` 를 만듭니다.
- **완전 매트 단색(이음새 0)**: 본체·필렛을 같은 색의 단일 `Path` 에 `drawPath` **한 번**으로 채우고, v1.2.0 의 흰 테두리(rim, 2dp White60 stroke)를 제거했습니다. 드롭 섀도우도 넣지 않아 이음새·겹침이 없습니다.
- **끌어떼기·스냅은 그대로**: 같은 접선 원호 모델에서 목 반높이 `n` 이 `R`(도킹) → `0.05R`(끊기기 직전)로 가늘어지며 액체 다리가 늘어나고, 부착 각도 `90° → 약 38°` 로 벽 쪽으로 모입니다. 벽~버블 간격이 **`2.4R`** (`BRIDGE_SNAP_FACTOR`)을 넘으면 기존처럼 '톡' 끊김 + 두 박자 햅틱(`vibrateSnap`) + `SquashStretch.snapBack()` 원형 복귀, 놓으면 속도 반영 스프링 스냅(700px/s 기준) + 착지 스쿼시·찰랑임. 착지 스쿼시는 벽 선을 축으로 스케일해 접선 연속을 유지하고, 필렛은 `θ = θ_full · fillet` 으로 0.12초에 걸쳐 차오릅니다.
- 미리보기(같은 수식의 Python 렌더): `/workspace/tmp/yeoboseyo-v121-preview.png` — 도킹 좌/우 · 자유 원 · 밝은 테마 · 끌어떼기 12~99% · 착지 필렛.

### 2. 버블 아이콘 → `4. 보이스 펄스 라인`
- 스탠드 마이크 드로어블(`ic_stat_mic`/micDrawable)을 버블에서 제거하고 `overlay/VoicePulseIcon.kt` 의 파형 글리프로 교체했습니다.
  - 꼭짓점(R 기준 비율): `(-0.48, 0) → (-0.26, 0) → (-0.14, -0.34) → (-0.01, 0.38) → (0.12, -0.24) → (0.24, 0.14) → (0.34, 0) → (0.48, 0)`
  - 둥근 선 끝·이음(`Cap.ROUND`/`Join.ROUND`), 선 두께 약 **`0.095R`**.
- **색 자동 대비**: 순백 대신 `ColorMath.iconOnAccent()` — 어두운 테마에는 부드러운 오프화이트 **`#E8EAEE`**, 밝은 테마 색(#EAB308·#FFFFFF 등)에는 진한 글자 **`#111827`** 으로 자동 전환합니다.
- 도킹 시 아이콘을 안쪽으로 최대 `0.06R × (θ/90°) × (1 - stretch)` 만큼 살짝 밀어 벽에 쏠려 보이지 않게 했습니다.
- `RadialDialView` 중심 버블(길게 누르기 다이얼)도 같은 글리프·같은 자동 대비 색으로 통일합니다. 상태바 알림용 `ic_stat_mic` 은 그대로입니다.
- 앱 아이콘·기본 테마 `#1F2937`·50색+RGB 피커·5초 꾹 누르기·인앱 모달·SettingsCodec 12필드 등 나머지는 변경 없음.

### 3. 버전·검증
- 버전 `1.2.1` (`versionCode 6`) · 릴리스 서명 키 동일(SHA-256 `9995996956ee79d562f73c78787fa613a67238c1424cdb48aed283d9b7ae3fc2`)
- JVM 단위 테스트 **140건 전부 통과** (v1.2.0 131건 + v1.2.1 9건: `MetaballGeometryTest` 10→14 — 새 도킹 반경 0.92R/1.92R/90°, 모든 stretch 에서 접선(G1) 연속 ①②③, 목 단조 감소·부착각, 필렛 성장, 과도 스프링 안전, 펄스 아이콘 좌표·색 · `V121SourceContractTest` 5 — 접선 원호 모델·단일 매트 Path/테두리 제거·펄스 아이콘·도킹 간격 배선·버전)
- `lintRelease` **오류 0건** (경고: 기존 7건 + 최신 라이브러리 안내 GradleDependency 4건)
- APK: `Yeoboseyo-v1.2.1.apk` — **1,188,887 bytes**, SHA-256 `2213865cc2c53a296471e8274f2b30c489ec24e62c1d92b170495ecc0ea0dbab`

## v1.2.0 변경 사항

### 1. 쫀득한 메타볼(구이) 플로팅 버블 — 필렛 도킹 · 액체 다리 · 톡 끊김 · 스쿼시/스트레치
외부 라이브러리 없이 순수 Android `Canvas` 베지어 곡선 + `SpringValue` 물리(프레임당 약 16ms, 60fps 이상)로 구현했습니다. 테마 색(`accentColorHex`)·버블 크기·투명도 설정과 안전 영역 예약은 그대로입니다.

- **그리는 방식(터치 투과 안전)**: 기존 버블 창(버블 크기 그대로)은 **투명한 터치 타깃**만 맡고, 실제 모양(본체·아이콘·필렛·다리·진행 링)은 **전체 화면 `FLAG_NOT_TOUCHABLE` 캔버스** `BubbleMetaballView` 가 그립니다.
  - `FLAG_NOT_TOUCHABLE` 창은 터치를 아예 받지 않으므로, 다리가 길게 늘어나도 터치 영역이 커지지 않고 다른 화면·다이얼·캡슐 터치를 가로채지 않습니다. 1탭/길게/드래그 판정은 기존 버블 크기 창 그대로입니다.
- **벽에 붙어 있을 때(Docked)**: 화면 좌/우 가장자리와 버블 사이에 **오목한 베지어 필렛**이 그려져 동그라미가 얹혀 있는 게 아니라 가장자리에 한 몸처럼 녹아 붙어 보입니다.
  - 벽 쪽 액체 목 반높이 0.54R, 부착 각도 58°(벽 방향 0°), 벽 바깥 2px 넘침(화면 가장자리 1px 틈 방지).
- **떼어낼 때(Pull & Snap-off)**: 가장자리에서 끌어당기면 벽과 버블 사이에 **액체 다리**가 늘어나며 목이 가늘어지고(0.54R→0.22R) 부착 각도가 벽 쪽으로 모입니다(58°→30°).
  - 벽~버블 가장자리 간격이 **버블 반지름 × 2.4**(`MetaballGeometry.BRIDGE_SNAP_FACTOR`)를 넘는 순간 **'톡' 끊어지며** 짧고 또렷한 두 박자 햅틱(`vibrateSnap`)과 함께 가로로 늘어났던 몸이 **탄성으로 원형으로 튕겨 돌아옵니다**(`SquashStretch.snapBack`).
  - 다리/필렛 좌표는 `MetaballGeometry`(순수 기하)가 계산하고, 뷰는 그 값으로 `Path.cubicTo` + `Path.arcTo`(원호)를 그립니다. 좌/우 벽 모두 한 수식으로 대칭 처리됩니다.
- **반대편 벽 스냅 & 스쿼시/스트레치**: 손을 떼면 `VelocityTracker` 속도를 반영해 **던진 방향 벽(기준 700px/s 이상) 또는 가까운 벽**으로 `WallSnapMotion`(가로 k=520·c=30, 세로 k=380·c=26 스프링)이 날아가 붙습니다.
  - 벽에 부딪히는 순간 충격 속도에 비례해 **가로 찌그러짐(7~30%) + 세로 늘어남**, 언더댐핑 스프링(감쇠비 ≈ 0.26)으로 두어 번 **찰랑이며** 제자리로 돌아옵니다. 동시에 짧은 진동과 함께 도킹 필렛이 0.12초에 걸쳐 차오릅니다.
  - 천천히 놓았거나 이미 벽에 붙어 있을 때는 스쿼시 없이 조용히 자리만 잡습니다.
- **다이얼과의 관계**: 다이얼이 열려 있는 동안에는 메타볼 캔버스를 다이얼 위로 올리고 본체·필렛을 숨깁니다(다이얼이 자기 중심 버블을 직접 그리므로). 덕분에 진행 링이 다이얼 스크림에 가리지 않습니다.
- 좌/우 도킹·끌어떼기 모양은 Python 베지어 미리보기(`/workspace/tmp/metaball_preview*.png`)로 눈으로 확인하고 같은 수식을 Kotlin 에 옮겼습니다.

### 2. 버블 5초 꾹 누르기 → `여보세요` 설정 화면 열기 (ON/OFF 토글)
- **설정 항목**: `AppSettings.longPressSettingsEnabled: Boolean = true`(기본 ON) 추가. `SettingsCodec` 12필드로 확장 — **v1.0.0(7필드)·v1.0.1(8필드)·v1.1.0/1.1.1(11필드) 저장값은 모두 기본 ON(true)** 으로 안전하게 복원됩니다.
- **설정 UI**: 설정 탭에 `버블 5초 꾹 눌러 설정 열기` 스위치(보조 문구 `버블을 떼지 않고 5초 누르면 앱 설정이 열려요`)와 사용법 7번 안내를 추가했습니다. 맨 위 `플로팅 버튼` 스위치 위치는 그대로입니다.
- **제스처 공존**(`HoldToSettingsGesture` 순수 상태머신):
  - **1탭**(450ms 미만 해제): 기존대로 STT 시작.
  - **0.4초 길게 누르기**: 기존대로 다이얼이 먼저 열림(설정 ON/OFF와 무관).
  - **1.0~5.0초**: 다이얼이 열린 상태에서도 손가락을 떼지 않고 제자리(슬롭 8dp 이내)에 있으면 버블 테두리에 **얇은 원형 진행 링**이 12시 방향부터 부드럽게 차오릅니다(0.4~1.0초 구간은 다이얼 선택을 방해하지 않도록 아무 표시 없음). 매 프레임(16ms) 진행합니다.
  - **5.0초 도달**: 다이얼을 닫고, 뚜렷한 긴 진동(`vibrateStrong`, 70ms·강도 230)과 함께 `MainActivity` 를 `FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_SINGLE_TOP | FLAG_ACTIVITY_CLEAR_TOP` + `EXTRA_OPEN_SETTINGS` 로 실행해 **설정 탭(tab 0)** 으로 전환합니다(`onNewIntent` 처리 + `LaunchedEffect(settingsRequest)`).
  - 5초를 막 넘기고 손을 떼도 열리게 UP 시점에도 확인하고, 5초 동작 뒤의 남은 UP/MOVE 이벤트는 삼켜서 엉뚱한 STT·이동이 실행되지 않습니다.
  - **드래그로 메타볼을 당겨 떼어내는 순간**(또는 0.4초 뒤 다이얼이 열린 상태에서 슬롭을 넘겨 움직이면) 5초 타이머·진행 링이 취소되고 다이얼은 접힙니다. `longPressSettingsEnabled == false` 면 진행 링·5초 동작이 완전히 꺼집니다(기존 0.4초 다이얼은 유지).

### 3. (긴급 추가 수정) 컬러 피커가 3버튼 내비게이션 바와 **여전히 겹치던** 문제 — 원인과 원천 차단
- **v1.1.1 에서 왜 여전히 겹칠 수 있었나**: v1.1.1 은 Compose `Dialog` 창에 `decorFitsSystemWindows = false` 와 `WindowInsets.safeDrawing` 패딩을 줬습니다. 하지만 `Dialog` 는 **별도 Window** 입니다. targetSdk 35 edge-to-edge 강제 환경에서 Activity 창(`enableEdgeToEdge()`)에는 인셋이 정상 전달되지만, **삼성 One UI 등 일부 환경의 Dialog 창에는 `WindowInsets.safeDrawing` 이 0(또는 불완전)으로 전달**됩니다 — 다이얼로그 창은 Activity 의 인셋 디스패치와 별개로 창이 만들어지고, Compose `Dialog` 의 `decorFitsSystemWindows` 설정은 플랫폼 Dialog 창의 인셋 소비(`WindowInsets` 소비)와 맞물려 OEM 구현 차이가 생깁니다. 결과적으로 `safeDrawing` 하단 인셋이 0 이면 카드가 화면 아래까지 내려가 `취소 | 완료` 버튼이 3버튼 내비게이션 바(`||| ○ <`)와 다시 겹칩니다. v1.1.1 의 수정은 "창도 edge-to-edge 가 된다"는 전제에만 기대고 있었고, **창에 인셋이 실제로 오는지**는 보장하지 못했습니다.
- **v1.2.0 해결(선택지 1 — 인앱 모달)**: 별도 `Dialog` 창을 아예 없앴습니다.
  - `ColorPickerDialog` → **`ColorPickerModal`**: `MainActivity` 루트 `Box`(이미 `enableEdgeToEdge()` + `WindowInsets.safeDrawing` 이 확실히 동작하는 Activity 창) 위에 **스크림 + 카드**로 렌더링합니다. 모달 내용 영역 `Box` 가 `windowInsetsPadding(WindowInsets.safeDrawing)`(상태바 ∪ 3버튼 내비게이션 바 ∪ 컷아웃 ∪ 키보드) 안에서 가운데 정렬되고, 카드 바깥 여백만 12~16dp 입니다(이중 패딩 없음 — 루트 본문 Column 이 아니라 오버레이 Box 가 직접 인셋을 적용). Activity 창의 인셋은 메인 화면이 이미 정상 사용 중인 경로라 OEM·OS 버전과 무관하게 100% 보장됩니다.
  - 닫기: **뒤로 가기 `BackHandler`**, **바깥 스크림 탭**, `취소` — 모두 후보를 버리고 닫기만 합니다(원래 테마 색 유지). 카드 안의 탭은 `detectTapGestures {}` 로 소비해 스크림으로 넘어가지 않습니다.
  - `완료`: `ColorPickerOps.confirm(candidate, recentColors)` 로 후보를 정규화 → `AppRepository.updateSettings(accentColorHex = hex, recentColorHexes = ...)` 즉시 저장·반영(버블·파형·다이얼·앱 전체).
  - **같은 문제가 있던 나머지 두 다이얼로그도 모두 인앱 모달로 전환**: `어디로 보낼까요?` (`ShareTargetModal`) · `히스토리를 모두 비울까요?` (`ClearHistoryModal`). 이제 `YeoboseyoUi.kt` 에 `Dialog(`·`AlertDialog(`·`DialogProperties` 호출이 **하나도 없습니다**(소스 계약 테스트로 검증).
  - 공통 껍데기 `InAppModalScaffold`(BackHandler + 스크림 + safeDrawing 내용 영역)와 `ModalCard`(흰 라운드 카드, 최대 폭 420dp, 카드 탭 소비)를 세 모달이 공유합니다.
  - `#HEX`·`R/G/B` 입력 처리는 순수 로직 `ColorPickerOps` 로 분리해 단위 테스트합니다(초안 정리·범위 검증·최근 색 갱신·완료 확정·취소 유지).

## v1.1.1 변경 사항

### 1. 컬러 피커 하단 `취소` / `완료` 버튼이 3버튼 내비게이션 바와 겹치던 문제 수정
- **원인**: `ui/YeoboseyoUi.kt` 의 `ColorPickerDialog` 는 `Dialog(properties = DialogProperties(usePlatformDefaultWidth = false))` 로 화면을 가득 채우고
  높이를 `heightIn(max = screenHeightDp - 48)` 로만 제한했습니다. targetSdk 35(Android 15+)에서는 앱이 edge-to-edge 로 강제되어
  **다이얼로그 창도 상태바·내비게이션 바 뒤까지 그려지므로**, `screenHeightDp` 에 들어 있는 내비게이션 바 높이를 빼도 카드가 그만큼 아래로 내려가
  `취소 | 완료` 줄이 3버튼 내비게이션 바(`||| ○ <`)와 정확히 겹쳤습니다.
- **수정**: 다이얼로그 창을 `decorFitsSystemWindows = false` 로 명시하고, 내용을 `WindowInsets.safeDrawing` 으로 패딩했습니다.
  `safeDrawing` = `systemBars`(상단 상태바 + 하단 내비게이션 바) ∪ `displayCutout` ∪ `ime`(키보드) 이므로
  - 카드는 상태바 아래, 3버튼 내비게이션 바 위(바깥 여백 16dp 추가), 키보드 위 안전 영역 안에만 놓입니다.
  - `#HEX` / `R·G·B` 입력으로 키보드가 올라오면 안전 영역이 그만큼 줄어 카드와 입력칸·`취소 | 완료` 버튼이 키보드 위로 올라옵니다.
  - 고정 높이(`screenHeightDp - 48`)를 없애고 Box 의 안전 영역 제약을 그대로 쓰므로, 남는 높이는 가운데 스크롤 영역(팔레트 그리드·스펙트럼)만 줄어듭니다.
  - 태블릿에서 카드가 지나치게 넓어지지 않도록 최대 폭 420dp 를 둡니다(휴대폰에서는 변화 없음).
- **함께 점검·보강한 화면·다이얼로그**
  - 메인 화면(설정·히스토리 탭 포함): `MainActivity.enableEdgeToEdge()` + 루트 `Column` 의 `windowInsetsPadding(WindowInsets.safeDrawing)` 은 이미 적용되어 있어 변경 없음.
  - 히스토리 `전체 비우기` 확인 `AlertDialog` 와 공유 대상 `어디로 보낼까요?` `AlertDialog`: 다이얼로그 창도 edge-to-edge 가 되므로 `modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)` 를 추가했습니다.
  - 공유 대상 목록은 최근 앱을 10개까지 보여 주면 길어지므로 목록 `Column` 에 `verticalScroll` 을 붙여 남는 높이 안에서 스크롤되고 `닫기` 버튼은 항상 보이게 했습니다.
  - 플로팅 오버레이(버블·캡슐·다이얼)는 이미 내비게이션 바 높이를 예약(`BOTTOM_RESERVED_DP = 96`, 캡슐 `navBarHeight() + 14dp`)하고 있어 변경 없음.

### 2. 표준 50색 스와치 번호 가독성 개선
- 번호 글자가 반투명(60% 검정 / 70% 흰색)이라 `4`번 스카이 블루처럼 중간 밝기 칸 위에서 대비가 3:1 아래(2.9~3.2:1)로 묻혀 보였습니다.
- `ColorMath.contrastRatio`(WCAG 대비비)·`ColorMath.contrastInk`(흰색 `#FFFFFF` 와 진한 글자 `#111827` 중 대비가 큰 쪽)을 추가하고 `PaletteColor.numberInk` 가 이를 쓰도록 바꿨습니다.
  이제 50색 전부 4.2:1 이상(최저 12번 일렉트릭 퍼플 4.23:1, 4번은 진한 글자 4.33:1)이며 팔레트 50색 구성·기본 테마 `#1F2937`·화면 디자인은 그대로입니다.

## v1.1.0 변경 사항

### 1. 기본 테마 컬러 = 42번 차콜 그레이 + 새 앱 아이콘
- 기본 포인트 색 `#1F2937`, 기존 `#22C55E` 녹색 테마·녹색 아이콘 제거.
- 런처 adaptive icon: **`#1F2937` 차콜 그레이 배경 + 흰색 수화기·음성 파형 심볼**(`ic_launcher_foreground.xml`, monochrome 포함).
- 헤더 로고도 같은 수화기·파형 심볼(`ic_brand_symbol.xml`)로 바뀌고 현재 포인트 색 위에 표시됩니다.
- (런처 아이콘 자체는 차콜 그레이 기본으로 고정 — 50색별 activity-alias 를 만들지 않았습니다. 삼성 런처에서 아이콘이 깜빡이거나 사라질 수 있어서입니다.)

### 2. 설정 › `테마 컬러` — One UI 스타일 2탭 컬러 피커 (실시간 반영)
- 설정 첫 카드에 현재 색 미리보기 원 + `이름 · #HEX`(예: `차콜 그레이 · #1F2937`) → 탭하면 라운드 컬러 피커 다이얼로그.
- **탭 1 `표준`**: 확정된 **50색 스와치 격자(5열×10행)** — 번호 1~50, 선택 테두리·체크 표시(기본 42번).
- **탭 2 `사용자 지정`**:
  - **2D 스펙트럼**(가로 = 색상 Hue, 세로 = 채도 Saturation / 위 연함 → 아래 진함) 터치·드래그 원형 포인터.
  - **밝기(Value) 슬라이더**(검정 → 현재 색, 우측 `%` 표시).
- **공통 하단**: `이전 색 | 새 색` 미리보기 칩 · **`색상 코드 (#HEX)` 직접 입력** · **`빨간색(R)`·`녹색(G)`·`파란색(B)` 0~255 편집** · **`최근에 사용한 색상` 최대 5개**(완료 시 MRU 자동 저장, 탭 시 즉시 선택) · `취소 | 완료`.
- `완료`를 누르면 SharedPreferences에 저장되고 **떠 있는 버블 · 파형(재생 중이면 색) · 다이얼 하이라이트 · 캡슐 포인트 · 앱 전체(스위치·슬라이더·강조·배지)** 에 즉시 반영됩니다.
- **스포이드(화면 색 추출)는 생략했습니다** — Android 보안 제약(다른 앱 화면 캡처 제한) 때문입니다.
- 50색 목록(번호·이름·HEX)은 `core/ThemeColors.kt`의 `YeoboseyoPalette`에 내장되어 있고 단위 테스트로 전체 목록을 고정 검증합니다.

### 3. 초컴팩트 한 손 부채꼴 다이얼 (기본 공유 UI)
- **치수**: 반지름 **93dp**(88~96dp 범위) · 부채꼴 **120~140°**(항목 수에 맞춰 자동, 최대 140°) — 엄지를 살짝만 움직여 위·아래 끝까지 닿습니다.
- **자동 반전**: 버블이 오른쪽 가장자리면 왼쪽으로, 왼쪽 가장자리면 오른쪽으로 펼쳐집니다(`RadialDialGeometry.sideFor`).
- **구성**: `클립보드`(맨 위 고정) + 최근 공유 앱 N개(기본 5 · 설정 1~10) + `기타`(시스템 공유 시트).
- **7개 이상이면 2단 반경**(안쪽 93dp / 바깥쪽 128dp·항목 40dp)으로 전환해 좁은 호에서도 아이콘이 겹치지 않습니다(단위 테스트로 최소 중심 간격 ≥ 항목 지름 검증).
- **조작**
  - 버블 1탭 → 하단 슬림 인식 캡슐(파형 + 실시간 글자) → 인식 완료 즉시 캡슐이 접히고 **부채꼴 다이얼 + 가운데 텍스트 말풍선**이 펼쳐집니다.
  - 다이얼 아이콘을 **톡 탭**하거나 **엄지로 밀어 하이라이트한 뒤 손 떼기**로 즉시 복사/공유(하이라이트 색 = 현재 테마 색).
  - **바깥쪽 빈 영역 탭 · `✕`(버블 아래) · 길게 누르기 다이얼의 가운데 마이크 버블 탭**으로 닫기.
- **모드 전환 설정**: 설정 › `공유 UI 방식` — `한 손 다이얼 (기본)` ↔ `하단 캡슐`(v1.0.1의 하단 칩 줄).

### 4. 추가 제스처 — 버블 길게 누르기 = 다이얼 먼저 → STT → 즉시 전송
- **1탭(기본)**: 말하고 고르기 — STT 먼저 → 끝나면 다이얼에서 대상 선택.
- **길게 누르기(약 400ms, `touchSlop` 8dp 이내로 이동 없이 유지 + 짧은 진동)**: **고르고 바로 말하기**
  - 다이얼(또는 `✕`/바깥 탭으로 취소)이 먼저 펼쳐지고, 대상(`클립보드`/최근 앱/`기타`)을 고르면 **즉시 STT 시작**.
  - 인식이 끝나면 **다이얼을 다시 띄우지 않고** 그 대상으로 바로 복사(짧은 진동 후 닫힘)·전송·공유 시트를 실행하고, 히스토리 자동 기록이 ON이면 기록합니다.
  - 이때는 설정의 `인식 끝나면 기본 공유 시트 바로 열기`보다 먼저 고른 대상이 우선입니다.
- 드래그로 버블을 옮기려는 움직임과 충돌하지 않도록 슬롭을 벗어나면 길게 누르기 예약이 취소됩니다.

### 5. 기존 v1.0.1 확정 기능 모두 유지
- `클립보드 복사됨` 배지·토스트·자동 복사 없음(`클립보드` 칩 탭 시 복사 + 짧은 진동 후 닫힘).
- `인식 끝나면 기본 공유 시트 바로 열기` 토글(기본 OFF).
- 최근 공유 앱 MRU(`EXTRA_CHOSEN_COMPONENT`, 기본 5 · 설정 1~10 · 초기화).
- 텍스트 히스토리(오디오 미저장, 최신순 최대 500건, ON/OFF, 복사/공유/삭제/전체 비우기).
- 플로팅 버블 ON/OFF · 크기(40~100%) · 투명도(30~100%) · 좌우 스냅/위치 기억.
- **SettingsCodec 하위 호환**: 저장 형식 8필드 → 11필드(`accentColorHex`, `shareUiMode`, `recentColorHexes` 추가).
  v1.0.0(7필드)·v1.0.1(8필드) 저장값을 읽으면 새 필드는 기본값(`accentColorHex = "#1F2937"`, `shareUiMode = DIAL`, 최근 색 없음)으로 안전하게 복원됩니다.

## 동작 흐름

```
[앱에서 플로팅 버튼 ON]
   └─ 권한 3종(다른 앱 위에 표시 · 마이크 · 알림) 확인 → FloatingBubbleService(FGS, microphone) 시작
        └─ 포인트 색(기본 #1F2937) 원형 마이크 버블: 드래그 이동 · 좌우 가장자리 스냅 · 위치 기억 · 크기/투명도/테마 색 실시간 반영

[버블 1탭]
   └─ 하단 슬림 인식 캡슐 + SpeechRecognizer(ko-KR) 실시간 인식(파형 + 글자) · '완료'로 바로 정지
        ├─ '듣고 있어요…' 중 버블을 한 번 더 탭 → 인식 즉시 마무리
        │     ├─ 인식된 글자가 있으면 → completeWith → 히스토리 기록 → 설정된 공유 UI(기본 부채꼴 다이얼)
        │     └─ 아직 글자가 없으면 → 인식 취소 → 빈 부채꼴 다이얼(가운데 버블 탭 → 설정 · 아이콘 선택 → 바로 말하기)
        └─ 인식 완료 → 히스토리 기록 + 짧은 진동
             ├─ 설정 '인식 끝나면 기본 공유 시트 바로 열기' ON → 기본 시스템 공유 시트 바로 열기
             ├─ 공유 UI 방식 = 한 손 다이얼(기본) → 캡슐 접힘 → 버블 주변 부채꼴 다이얼 + 텍스트 말풍선
             │     · 아이콘 탭 / 엄지 슬라이드 후 떼기 → 즉시 복사·전송·공유 시트
             │     · 다이얼이 열린 상태에서 가운데 버블을 한 번 더 탭 → 설정 화면 바로 열기(설정 토글 ON)
             │     · 손가락이 닿은 항목은 부채꼴 위 이름 배지로 강조 · 바깥쪽 빈 영역 · ✕ → 닫기
             └─ 공유 UI 방식 = 하단 캡슐 → 화면 아래 칩 줄(클립보드 → 최근 앱 → 기타)

[버블 길게 누르기(약 400ms, 이동 없음)]
   └─ 짧은 진동 → 부채꼴 다이얼 먼저 펼침 → 대상 선택(또는 ✕/바깥 탭으로 취소)
        └─ 선택 즉시 하단 인식 캡슐 + STT 시작
             └─ 인식 완료 → 히스토리 기록 → 고른 대상으로 바로 복사/전송/공유 시트 (다이얼 다시 안 뜸)

[버블 5초 꾹 누르기(손을 떼지 않고 제자리, 설정 ON)]
   └─ 0.4초: 다이얼 먼저 열림 → 1.0~5.0초: 버블 테두리에 진행 링이 차오름 (다이얼 위)
        └─ 5.0초: 다이얼 닫힘 + 뚜렷한 진동 → MainActivity 설정 탭(tab 0) 열림
        └─ 5초 전에 드래그하면 타이머·링 취소 → 메타볼 끌어떼기로 전환

[버블을 가장자리에서 끌어떼기]
   └─ 벽에 붙어 필렛으로 녹아 있음 → 끌면 액체 다리가 늘어남(목 가늘어짐·부착 각도 모임)
        ├─ 거미 변신(설정 ON, 기본): 드래그 거리/(R·2.2) 0→1 — 물방울+펄스가 크로스페이드+스케일로 타란툴라로 변신,
        │     · 타란툴라 시각 중심은 손가락 밖 42~48dp(위쪽 우선 + 드래그 방향) · 이동 방향 회전(atan2−90° — 눈이 앞을 봄) + 아장아장 걷기(스쿼시·틸트·바운스·발자국)
        │     · 360° 12가닥+오목 나선 8겹 풀 거미 웹이 화면 끝까지 펼쳐짐(α 0→0.96 · 2.0dp) · 거미 근처 가닥은 장력으로 휨
        │     · 웹 교차점에 랜덤 먹잇감 4~5마리 — 거미 시각 중심으로 쓸어 담으면 +1/+2 팝업·상단 점수 배지·다 잡으면 3~4마리 리스폰
        │     · 드래그 중에는 꼬리 실크 없음
        └─ 벽~버블 간격 > 반지름 × 2.4: '톡' 끊김(두 박자 진동) + 몸이 탄성으로 원형 복귀 → 자유 드래그
             └─ 손을 떼면 VelocityTracker 속도가 420dp/s 이상이면 던진 방향 ray가 먼저 만나는 4방향 가장자리로, 아니면 가장 가까운 가장자리로
                  → 직선 + ease-out cubic 비행(x·y 함께) — 날아가는 동안에만 도착 벽 접점으로 팽팽한 실크 1가닥
                  └─ 가장자리에 찰싹 붙는 순간: 거미→물방울 모핑 복귀(0.16초) · 거미 웹·먹잇감·배지 페이드아웃(0.45초) · 실크 사라짐

[혼자 산책 모드 (설정 ON, 기본 OFF)]
   └─ 평소 대기 상태가 되면 도킹 앵커 기준 은은한 웹(α 0.50) + 먹잇감 3~4마리
        ├─ 가장 가까운 먹잇감으로 45~65dp/s 아장아장 → 10dp 안에서 톡 잡아먹기(+1/+2 팝업) → 1.2~2.5초 휴식 → 다음 먹잇감
        ├─ 타란툴라 자리로 터치 박스가 따라옴: 1탭 → 물방울 복귀 + STT · 길게(0.4초) → 다이얼 · 드래그 → 사용자 드래그 우선
        └─ 빠른 토글: 알림 `산책 켜기/끄기` · 다이얼 미니 산책 버튼 — 끄면 즉시 물방울 도킹 복귀
```

## 주요 기능

| 영역 | 내용 |
|---|---|
| 테마 컬러 | 기본 42번 차콜 그레이 `#1F2937`. 설정 › 테마 컬러 → One UI 스타일 2탭 피커(표준 50색 / 사용자 지정 2D 스펙트럼 + 밝기 + HEX·RGB 편집 + 최근 색 5개). 완료 즉시 버블·파형·다이얼·캡슐·앱 전체 반영 |
| 플로팅 버튼 | `SYSTEM_ALERT_WINDOW` 오버레이. **쫀득한 메타볼 버블**(벽 도킹 필렛 · 끌어떼면 액체 다리가 늘다 반지름×2.4에서 '톡' 끊김 · 놓으면 **던진 방향 ray-to-edge 4방향(좌·우·상·하) 직선 ease-out 비행** + 착지 스쿼시·스트레치) — 전체 화면 `FLAG_NOT_TOUCHABLE` 캔버스로 그리고 터치 타깃은 기존 버블 크기 창. **드래그하면 타란툴라+거미 웹 변신**(레드니 / 사파이어 블루 스킨 · 아장아장 걷기 · ON/OFF, 기본 ON) · **혼자 산책 모드(멍때리기, 기본 OFF)** · 드래그·위치 저장, 크기 40~100% · 투명도 30~100% 슬라이더, 1탭/길게(400ms)/**STT 중 1탭 → 다이얼 즉시**/**5초 꾹 누르면 설정 열기**(ON/OFF) |
| 백그라운드 유지 | `FloatingBubbleService` 포그라운드 서비스(`foregroundServiceType="microphone"`), 상시 알림(**`산책 켜기/끄기` 빠른 토글** + 끄기 액션) |
| 음성 인식 | `SpeechRecognizer` `ko-KR`, 부분 결과(실시간 표시), 파형은 `onRmsChanged` 반영, 오디오 미저장 |
| 한 손 다이얼 | 반지름 93dp · 부채꼴 120~140° · **상·하 도킹이면 아래/위 반원 · 좌우 자동 반전** · 화면 경계 클램핑 · 칩 40dp(2단 38dp) · 7개 이상 2단(93/128dp) 겹침 방지 · **슬롯 라벨 없음(선택 항목만 부채꼴 위 이름 배지)** · **산책 ON/OFF 미니 버튼(32dp, ✕ 정반대)** · 탭/드래그 선택 · 바깥 탭/✕ 닫기 · **뒤로가기 버튼으로 닫기** · **가운데 버블 탭 → 설정 바로 열기** · 가운데 텍스트 말풍선 |
| 하단 캡슐 모드 | v1.0.1과 동일: `클립보드`(고정 첫 번째) → 최근 앱 → `기타`, 내용이 화면 폭을 넘을 때만 가로 스크롤 |
| 최근 공유 앱(MRU) | 직접 등록 없음. `기타` = `Intent.createChooser` + `ChooserResultReceiver`가 `EXTRA_CHOSEN_COMPONENT`를 받아 최근 순 저장(최대 10개 기억, 표시 1~10·기본 5) |
| 직접 공유 | `ACTION_SEND`(`text/plain`)를 해당 컴포넌트/패키지로 호출. 실패 시 클립보드에 복사 + 앱 실행 또는 안내 토스트 |
| 메인 화면 | 중립 회색 표면 + 현재 테마 포인트 색, `여보세요` 헤더(수화기·파형 심볼), 플로팅 버튼 스위치(위치 유지), 권한 배지 3종, 탭 2개(설정·히스토리), Edge-to-Edge. 컬러 피커·공유 대상·전체 비우기 확인은 모두 **Activity 루트 Box 위 인앱 모달**(BackHandler·스크림 탭·safeDrawing) |
| 설정 | **테마 컬러**(인앱 모달 피커), **공유 UI 방식**, **다이얼 중심 버블 탭으로 설정 열기 · 버블 5초 꾹 눌러 설정 열기**, **드래그 거미 웹 변신**(+ **타란툴라 스킨 선택 칩 2개** · **혼자 산책 모드 (멍때리기)** 스위치 · `최고 기록: N점`), 크기·투명도, 최근 앱 표시 개수(1~10)+초기화, 히스토리 자동 기록, 인식 끝나면 기본 공유 시트 바로 열기, 사용법(1탭/STT 중 1탭/길게/5초/거미 웹 안내 포함) |
| 히스토리 | 최신순 최대 500건, 1탭 복사·공유(클립보드 → 최근 앱 → 기타)·삭제·전체 비우기 |

## 소스 구조

```
app/src/main/java/com/dogyeom/yeoboseyo/
├─ core/                  (순수 Kotlin — JVM 단위 테스트 대상)
│  ├─ AppTarget.kt        공유 대상 · MruOps · AppSettings(+accentColorHex·shareUiMode·recentColorHexes·longPressSettingsEnabled·spiderDragEnabled·spiderSkin·spiderIdleRoamEnabled) · SettingsCodec(15필드, 7/8/11/12/13필드 하위호환)
│  │                      · HistoryOps/Codec · BubbleGeometry · SharePlanner · ShareRowOps · ClipboardAction · RecognizerText
│  ├─ ThemeColors.kt      YeoboseyoPalette(50색) · ColorMath(HEX/RGB/HSV·휘도·파생색·iconOnAccent #E8EAEE/자동 대비) · ColorHistoryOps · ShareUiMode
│  ├─ RadialDial.kt       RadialDialGeometry(부채꼴 반지름 93dp·120~140°·4방향 좌우/상하 반전·경계 클램핑·7개+ 2단·hitTest·minChipGapDp·selectionBadgeCenter·closeBadgeCenter·roamBadgeCenter)
│  ├─ SpiderSkin.kt       v1.5.0 타란툴라 스킨 2종(저장 호환용 — v1.5.4 부터 화면은 테마 컬러 자동 합성) — REDKNEE · SAPPHIRE · fromKey
│  ├─ HybridTint.kt       v1.5.4 하이브리드 타란툴라 색 계산(순수) — HybridColors · HybridTintSpec(CHROMA_MIN 0.12 · BODY S 0.45~0.60 / V 0.18~0.26 · ACCENT S≥0.72 / V≥0.88 · 폴백 #1F2937+#FF7A4A) · HybridTint(colorsForHex/Argb/Rgb · isAchromatic)
│  ├─ DockSilk.kt         v1.5.4 도킹 물방울 실크 3가닥 기하(순수) — DockSilkStrand · DockSilkSpec(α 0.22~0.35 · 0.8~1.0dp) · DockSilk.localPoints
│  ├─ DockFidget.kt       v1.5.4 다리 끝 꼼지락 상태 머신(순수) — FidgetPose · DockFidgetSpec(6~10초 · 0.9초 · 다리 8개 · 1~2개) · DockFidget(scheduleNext·beginPeek·update·cancel)
│  ├─ AutoInput.kt        v1.5.4 자동 입력 순수 로직 — TextInsertPlan · AutoInputOps(composeInsert · canAutoInsert · 문구 계약 · v1.5.5 ACCESSIBILITY_ENABLED=false) 
│  ├─ SpiderGait.kt       v1.5.0 아장아장 걷기(순수) — SpiderGaitSpec(22dp 보행 · 스쿼시 ±6.5%/∓5.5% · 틸트 10° · 바운스 1.6dp · 호흡 1.5Hz · 발자국 0.35초/3개) · SpiderGait(advancePhase·energy·scaleX/Y·tiltDeg·bobDp·breathScale·footprintAlpha·pose) · FootprintTrail
│  ├─ SpiderRoamController.kt v1.5.0 혼자 산책 모드(순수) — RoamPrey · RoamPhase(WALKING/EATING/RESTING) · RoamBoard · SpiderRoamSpec(먹잇감 3~4 · 45~65dp/s · 휴식 1.2~2.5초 · 웹 α 0.50 · 안전 36/100/96dp) · SpiderRoamController(start·update·pause·resume·stop·spawn)
│  ├─ DockEdgeGeometry.kt v1.5.0 4방향 도킹 + 던지기 궤적(순수) — DockEdge(LEFT/RIGHT/TOP/BOTTOM) · DockBounds · DockLanding · RayHit · DockEdgeGeometry(bounds·nearestEdge·rayHit·predictLanding·flightDuration·easeOutCubic·flightProgress·flightX/Y·wallContact) — FLING_THRESHOLD_DP_S 420
│  ├─ SpiderWeb.kt        SpiderWebGeometry(v1.5.0 풀 웹 — dragProgress·webAlpha(최대 0.96)·webFade(0.45초)·morphBack·targetRotationDeg(atan2−90°)/smoothRotationDeg·webCenter(CENTER_BIAS 0.30)·coverRadius·radialAngles360(12)·ringFractions(8)·webRadiusAt·intersection·silkVisible·tensionControl) · SpiderOffsetGeometry(손가락 오프셋 42~48dp·targetOffsetDp·smooth·clampToScreen)
│  ├─ SpiderPreyGame.kt   v1.4.0 먹잇감 미니게임(순수) — PreyKind(FLY +1 · FIREFLY +2) · Prey · ScorePopup · SafeRect · WebBoard · SpiderPreySpec(스폰 4~5/리스폰 3~4 · 80dp · hitRadius R×1.15 · 팝업 0.6초) · SpiderPreyGame(spawnInitial·respawn·capture·update) · SpiderScoreOps
│  ├─ Metaball.kt         MetaballGeometry(v1.2.1 접선 원호 도킹 ρ·h·θ — 중심 0.92R·필렛 0.92R·벽 접점 1.92R·부착각 90° — · 목 R→0.05R · 끊김 임계값 반지름×2.4 · stretchProgress) + v1.5.0 edgeFor·gapToEdge·blobForEdge·blobFromDistance(4방향)
│  ├─ BubblePhysics.kt    SpringValue · SquashStretch(착지 스쿼시/스트레치·끊김 복귀) · WallSnapMotion(옛 벽 스냅 스프링 — v1.5.0 서비스는 직선 비행 사용)
│  ├─ HoldToSettings.kt   HoldSettingsSpec(400/1000/5000ms) · HoldToSettingsGesture(5초 꾹 누르기 상태머신)
│  └─ ColorPickerOps.kt   컬러 피커 입력 처리(#HEX·R/G/B 초안·rgbCommit·confirm·dismissed)
├─ data/                  AppPrefs(SharedPreferences — spiderHighScore · v1.5.0 dockEdge 키 추가) · AppRepository(Compose 상태 + 즉시 저장 — spiderHighScore·recordSpiderScore·dockEdge·recordDockEdge)
├─ overlay/               YeoboseyoAccessibilityService(v1.5.4 접근성 자동 입력 코드 — v1.5.5 비활성화·매니페스트 미등록, 코드만 보존) · FloatingBubbleService(버블·메타볼 물리·거미 웹 변신/오프셋/먹잇감/비행 실크·v1.5.0 4방향 도킹·직선 ease-out 비행·혼자 산책 모드·알림 토글·캡슐·다이얼·뒤로가기 닫기·STT·길게/5초 누르기·다이얼 중심 탭/STT 중 탭 → 설정·다이얼) · BubbleMetaballView(메타볼 캔버스 — 단일 Path 매트 + 4방향 도킹 회전 프레임 + 풀 거미 웹·실크·먹잇감·팝업·점수 배지 + 스킨 2종·걷기·발자국) · VoicePulseIcon(보이스 펄스 라인 글리프) · RadialDialView(다이얼 캔버스 뷰 — 아이콘 전용 + 선택 배지 + 뒤로가기 취소 + 산책 미니 버튼) · WaveformView · AppInfoLoader
│                         ShareHelper · ChooserResultReceiver · NotificationHelper(v1.5.0 산책 켜기/끄기 액션)
├─ ui/                    Theme.kt(포인트 색 역할) · YeoboseyoUi.kt(메인 화면 + One UI 스타일 컬러 피커 + 스킨 선택 칩·산책 스위치)
├─ MainActivity.kt        권한 3종 순차 요청 → FGS 시작/정지, 테마 포인트 색 주입, EXTRA_OPEN_SETTINGS → 설정 탭
└─ YeoboseyoApp.kt        Application 초기화

app/src/main/res/
├─ drawable/ic_launcher_foreground.xml   차콜 배경 위 흰색 수화기 + 음성 파형
├─ drawable/ic_brand_symbol.xml          헤더용 24dp 수화기 + 파형
├─ drawable/ic_dial_others.xml           다이얼 '기타' 점 아이콘
├─ drawable-nodpi/ic_spider_redknee.png  v1.5.0 레드니 타란툴라(512×512 RGBA, 기본 스킨)
├─ drawable-nodpi/ic_spider_sapphire.png v1.5.0 사파이어 블루 타란툴라(512×512 RGBA)
├─ drawable-nodpi/ic_tarantula_base_mask.png   v1.5.4 하이브리드 ① 딥 테마 바디·다리 마스크(512×512 RGBA, 흰색 RGB + 명암 알파, SRC_IN 틴트)
├─ drawable-nodpi/ic_tarantula_accent_mask.png v1.5.4 하이브리드 ② 쨍한 포인트(등 쉐브론·관절링) 마스크(512×512 RGBA)
├─ drawable-nodpi/ic_tarantula_overlay.png     v1.5.4 하이브리드 ③ 순백 줄무늬·유광 검은 눈·외곽선 오버레이(512×512 RGBA, 무틴트)
├─ drawable-nodpi/ic_bubble_spider.png   v1.3.0 거미 에셋(호환용으로 유지·현재 미사용)
└─ values/colors.xml                     bg #F5F6F8 · icon_bg #1F2937
```

## 빌드와 검증

```bash
export JAVA_HOME=/workspace/.toolchain/jdk-17.0.21.1+2
export ANDROID_HOME=/workspace/.toolchain/android-sdk
export GRADLE_USER_HOME=/workspace/.gradle-home
/workspace/.toolchain/gradle-8.7/bin/gradle --offline \
  :app:testReleaseUnitTest :app:assembleRelease :app:lintRelease
```

- JVM 단위 테스트 **277건 전부 통과** (v1.5.0 266건 → v1.5.1 277건: `DockEdgeGeometryTest` 12→13 · 신규 `V151DockFixTest` 10)
  - v1.5.1 신규 `V151DockFixTest` 10: 4방향 `blobForEdge` 물방울 평평한 변이 캔버스 경계(0/W/0/H)에 정확히 밀착 · TOP/BOTTOM 외곽선 대칭·유한·클립 없음 · 상·하 펄스 아이콘 수평·벌브 중앙(캔버스 안) · 프레임 경계 도킹(상태바·내비 여백 0) · 손맛 상수(180dp/s·0.10~0.24초·1.6R·38/24/24/s) · `ReleaseVelocityTracker` 멈칫 보정·정지 후 놓기·상한 · 버전 10/1.5.1 · 뷰 소스 계약(벽=캔버스 경계·`drawPulseScreen`) · 서비스 소스 계약(`computeFrameSize`·`vibrateLand`) · 코어 상수 계약
  - `DockEdgeGeometryTest` 13: 캔버스 경계 기준 도킹 경계 · 네 가장자리 최단 판정 · 약한 드롭 스냅(벽 밀착) · 상하 엣지 클램핑(1.92R 어깨 보호) · 대각선 ray 교차 · 수평/수직 ray · 180dp/s 임계값+멈칫 보정 규칙 · rayHit · ease-out cubic 직선 보간 · 비행 0.10~0.24초 · 벽 접점(0/H) · 상하 blobForEdge
  - 기존 v1.5.0 266건 중 **v1.5.1 이 의도적으로 바꾼 단언만 갱신**: `V150SourceContractTest`(버전 유연화·180dp/s·0.10/0.24초·프레임 좌표계·벽=캔버스 경계), `V140SourceContractTest` 버전(10/1.5.1), `V130SourceContractTest` DRAG_SPAN 2.2→1.6·프레임 좌표계 웹 앵커, `V121SourceContractTest` BRIDGE_SNAP 2.4→1.6, `V12SourceContractTest` 착지 햅틱 `vibrateLand()`, `MetaballGeometryTest` 끊김 1.6R, `SpiderWebGeometryTest` 진행도 1.6R
- Android Lint release: **오류 0건** (경고 14건 — 기존 범주)
- 릴리스 APK: `Yeoboseyo-v1.5.1.apk` (**1,691,547 bytes**, 약 1.69MB)
  - SHA-256 `713dd062eb17db69f5a28e73e39a8b6173b1780d216204b1e0ed718c51b756c0`
  - 서명: `apksigner verify` 통과(v2), 인증서 `CN=Yeoboseyo, OU=Dogyeom, O=Dogyeom, L=Seoul, C=KR`
    (SHA-256 `9995996956ee79d562f73c78787fa613a67238c1424cdb48aed283d9b7ae3fc2`, v1.0.0~v1.5.0 과 동일 → 덮어쓰기 업데이트 가능)
  - 서명 키: 저장소 밖 `../.keys/yeoboseyo-release.jks` (`yeoboseyo-keystore.properties`)
- 빌드 로그: `/workspace/tmp/yeoboseyo-v151-test.log`, `/workspace/tmp/yeoboseyo-v151-lint.log`, `/workspace/tmp/yeoboseyo-v151-assemble.log`
- 미리보기: `/workspace/tmp/yeoboseyo-v151-dock-preview.png` (LEFT/RIGHT/TOP/BOTTOM 4컷 — 실제 수식 + Canvas 변환 그대로, 파란 선 = 오버레이 캔버스 경계) · 이전 `/workspace/tmp/yeoboseyo-v150-preview.png` — 검증용 Python 미리보기, 앱에는 포함되지 않음
- 이전 v1.5.0 기준: 266건 전부 통과 · lint 경고 16건 · `Yeoboseyo-v1.5.0.apk` 1,691,547 bytes · SHA-256 `c4a58f82dc883c9ee69b4ff809eec962ccc3ae281144ac2e87537197d56d6179`

## 설치 후 실기기에서 확인할 것

### v1.5.1 확인 항목 (최우선)
- **상단(TOP) 도킹**: 버블을 위로 던지거나 끌어 위쪽 가장자리에 붙이면 → 물방울의 **평평한 윗변이 상태바(펀치홀) 바로 아래**에 찰싹 붙고(아래 허공에 뜨지 않음) 아래로 볼록한 물방울이 완전하게 보이는지, 펄스 아이콘이 **똑바로 수평**으로 가운데에 있는지 확인합니다.
- **하단(BOTTOM) 도킹**: 아래로 던지면 → 물방울의 **평평한 아랫변이 내비게이션 바 바로 위**에 찰싹 붙고 위로 볼록한 물방울이 잘리거나 검은 사각형 잔상 없이 완전하게 보이는지, 펄스 아이콘이 수평·중앙인지 확인합니다.
- **4방향 대칭**: LEFT/RIGHT 도킹은 기존과 똑같이 보이는지, 상·하 도킹을 화면 좌우 모서리 가까이 붙여도 물방울 어깨가 잘리지 않는지 확인합니다.
- **손맛**: 가볍게 휙 던져도(약 180dp/s 이상) **던진 방향의 벽**으로 날아가는지, 떼기 직전 아주 살짝 멈칫해도 방향이 유지되는지, 날아가는 시간이 짧고 경쾌하며(0.10~0.24초) 벽에 붙을 때 가볍고 짧은 1틱 진동이 오는지, 거미가 손가락을 훨씬 민첩하게 따라오는지, 물방울을 끌어떼는 거리(1.6R)가 예전(2.4R)보다 짧고 똑 부러지는지 확인합니다.
- **회전·산책·다이얼**: 화면 회전 후에도 상·하 도킹이 경계에 붙는지, 혼자 산책 모드·부채꼴 다이얼이 상·하 도킹에서도 화면 밖으로 나가지 않는지 확인합니다.

에뮬레이터가 없어 실제 기기 동작은 미검증입니다. 갤럭시에서 아래를 확인해 주세요.

0. **🕷️ v1.5.0 타란툴라·걷기·짙은 웹·혼자 산책·4방향 도킹·던지는 방향**: ① 설정 › `드래그 거미 웹 변신` 카드에서 **타란툴라 스킨**을 `레드니` ↔ `사파이어 블루` 로 바꿔 보이고, 버블을 어느 방향으로 끌어도 **눈이 진행 방향을 정면으로** 보는지(오른쪽으로 끌면 눈이 오른쪽) · 아장아장 걷는 스쿼시·틸트·바운스와 발자국 점이 보이는지 · 거미줄이 예전보다 더 짙고 굵게(α 0.96 · 2.0dp) 보이는지 → ② **혼자 산책 모드 (멍때리기)** 스위치를 켜면 잠시 뒤 은은한 거미줄 위에 먹잇감 3~4마리가 생기고 타란툴라가 혼자 기어가 톡 잡아먹고 1.2~2.5초 쉬는지, 타란툴라를 1탭하면 하단 `듣고 있어요…` STT, 길게 누르면 다이얼, 드래그하면 그 자리에서 내가 끄는지, 스위치를 끄면 즉시 도킹 물방울로 돌아오는지 → ③ **알림**의 `산책 켜기/끄기` 버튼과 **다이얼**의 산책 미니 버튼(✕ 반대쪽 32dp)으로도 바로 켜고 꺼지는지 → ④ 버블을 화면 위·아래 가장자리로 끌어다 놓으면 **상단(상태바·펀치홀 아래)·하단(내비게이션 바 위)에 달라붙어** 위로/아래로 볼록한 물방울이 되고, 그 상태로 길게 누르면 다이얼이 **아래/위 반원**으로 펼쳐지며 ✕·산책 버튼이 겹치지 않는지 → ⑤ 오른쪽 위·왼쪽 아래 등 **대각선으로 휙 던지면** 실제 던진 방향의 벽으로 직선으로 날아가 찰싹 붙는지 확인합니다.
0. **🕸️ v1.4.0 풀 거미줄·오프셋·먹잇감**: 버블을 끌면 거미줄이 도킹했던 벽 근처가 아니라 **화면 네 모서리 끝까지** 12가닥 × 8겹으로 선명하게(α 0.85) 펼쳐지는지 → 거미가 **손가락 바로 밑이 아니라 위쪽 42~48dp 앞**으로 기어나와 보이는지 → **끄는 동안에는 꼬리 실크가 없고** 손을 떼어 벽으로 날아갈 때만 도착 벽까지 팽팽한 실크가 이어지다 착지와 함께 사라지는지 → 웹 교차점에 파리(+1)·황금 반딧불(+2)이 4~5마리 앉아 있고 거미를 지나가게 하면 15ms 진동 + `+1/+2` 팝업 + 상단 `3 · BEST 12` 배지 점수가 오르고, 다 잡으면 3~4마리가 새 자리에 다시 생기는지 → 설정 › `드래그 거미 웹 변신` 카드 아래 `최고 기록: N점` 이 남고 앱을 꺼도 유지되는지 확인합니다. 토글을 끄면 거미·웹·먹잇감 모두 안 나와야 합니다.
0-1. **뒤로가기 취소 (v1.4.0 버그 수정)**: 부채꼴 다이얼이 열린 상태에서 **시스템 뒤로가기(버튼/제스처)** 를 누르면 다이얼이 닫히는지(다른 앱이 뒤로 가거나 닫히지 않아야 함), `듣고 있어요…` 하단 캡슐·하단 공유 칩 캡슐도 뒤로가기로 닫히는지 확인합니다. 다이얼·캡슐이 닫혀 있을 때는 평소처럼 다른 앱의 뒤로가기가 정상 동작해야 하고, 키보드가 저절로 뜨지 않아야 합니다.
0-2. **🕷️ v1.3.0 거미 웹 변신**: 버블을 가장자리에서 천천히 끌어당기면 물방울+펄스가 거미로 변하면서(30%쯤에서 반반 크로스페이드) 도킹했던 벽에서 거미줄이 퍼지고 점점 진해지는지 → 다 끌었을 때 매트 블랙 거미가 드래그 방향을 향해 움직이고 살짝 흔들리며 거미 근처 가닥이 휘는지 → 놓아서 벽에 착지하는 순간 거미가 물방울로 돌아오고 거미줄이 0.45초쯤에 걸쳐 사라지는지 확인합니다. 밝은 앱·어두운 앱 위 모두에서 보이는지 확인합니다.
0-3. **다이얼 중심 버블 탭 → 설정 열기**: 버블을 0.4초 길게 눌러 다이얼을 띄운 뒤(첫 터치만으로는 설정이 열리면 안 됨) **다이얼이 열린 상태에서 가운데 펄스 버블을 한 번 더 톡 탭**하면 다이얼이 닫히고 `여보세요` 설정 탭이 바로 열리는지 확인합니다. 5초 꾹 누르기 설정을 끄면 중심 탭은 다이얼만 닫는다지 확인합니다.
0-2. **다이얼 라벨 겹침 0**: 6개 아이템(클립보드·Gemini·피클·LinkDeck·카카오톡·기타)에서 아이콘 아래 라벨이 사라져 깔끔한지, 손가락을 아이콘 위에 대거나 옮기면 부채꼴 **위쪽 알약 배지**에 그 이름이 뜨고 어떤 아이콘도 가리지 않는지, 7개 이상일 때 2단으로 겹치지 않는지 확인합니다.
0-3. **STT 중 버블 1탭 → 다이얼**: 버블을 1탭해 `듣고 있어요…` 캡슐이 뜬 상태에서 말하는 중/말하기 전에 버블을 한 번 더 탭하면 → 말한 글자가 있으면 인식이 마무리되며 다이얼(또는 설정한 공유 UI)이 바로 뜨는지 → 아무 말도 안 했으면 빈 다이얼이 뜨고 가운데 버블 탭으로 설정을 열거나 앱을 골라 바로 말하기로 이어지는지 확인합니다.
0-4. **v1.2.0 컬러 피커 겹침 재확인**:: 3버튼 내비게이션 바에서 설정 › `테마 컬러` → 카드 하단 `취소 | 완료` 가 내비게이션 바 **위로** 올라와 눌리는지, `#HEX`·`R/G/B` 입력으로 키보드가 올라오면 입력칸과 버튼이 키보드 위에 보이는지, 뒤로 가기·바깥 어두운 곳 탭으로 닫히고 테마 색이 바뀌지 않는지 확인합니다. 같은 모달로 바뀐 `어디로 보낼까요?`·`전체 비우기` 확인창도 같습니다.
0-1. **쫀득한 메타볼(v1.2.1)**: 버블이 가장자리에 살짝 파고들어 완만한 물방울 언덕으로 붙어 있고(꺾임·테두리 이음새 없음 · 아이콘은 보이스 펄스 라인) → 끌어당기면 액체 다리가 늘어나다 버블 반지름의 약 2.4배 거리에서 '톡' 끊기며 짧은 두 박자 진동과 함께 원형으로 튕겨 돌아오는지 → 놓으면 던진 쪽(빠르게 던지면 반대편 벽)으로 스프링처럼 날아가 붙으면서 가로로 찌그러졌다 찰랑이며 돌아오는지 확인합니다.
0-2. **5초 꾹 누르기**: 버블을 떼지 않고 4~5초간 누르고 있으면 0.4초에 다이얼이 뜬 뒤 1초쯤부터 버블 테두리에 원형 진행 링이 차오르고, 5초에 뚜렷한 진동과 함께 `여보세요` 설정 탭이 열리는지 확인합니다. 드래그로 끌기 시작하면 링·타이머가 취소되는지, 설정 › `버블 5초 꾹 눌러 설정 열기` 를 끄면 링·5초 동작이 완전히 사라지고 0.4초 다이얼은 그대로인지 확인합니다.
1. **아이콘·첫 화면**: 런처에 차콜 그레이 배경 + 흰색 수화기·파형 아이콘으로 보이고, 앱을 열면 헤더·스위치·슬라이더가 차콜 그레이인지 확인합니다.
1-1. **v1.1.1 컬러 피커 하단 버튼**: 3버튼 내비게이션 바에서 설정 › `테마 컬러` 를 열면 `취소 | 완료` 가 내비게이션 바 **위로 16dp 이상 띄워져** 눌리는지, `#HEX`·`R/G/B` 입력으로 키보드가 올라오면 입력칸과 버튼이 키보드 위에 보이는지 확인합니다. 공유 대상 목록(`어디로 보낼까요?`)과 `전체 비우기` 확인창도 내비게이션 바에 가리지 않는지 봐 주세요.
2. **테마 컬러 피커**: 설정 › `테마 컬러` → `표준` 탭 50색 격자(42번 선택 표시) → `사용자 지정` 탭 2D 스펙트럼 드래그·밝기 슬라이더·HEX/RGB 직접 입력·최근 색 5개 → `완료` 후 **떠 있는 버블 색·다이얼 하이라이트·파형·화면 전체**가 즉시 바뀌고 앱을 껐다 켜도 유지되는지 확인합니다.
3. **다이얼 엄지 반경 체감**: 다른 앱에서 버블 1탭 → 말하기 → 다이얼이 버블 가까이(반지름 약 93dp)에 좁은 부채꼴로 펼쳐져 엄지만 살짝 움직여 위(`클립보드`)에서 아래(`기타`)까지 닿는지, 버블을 반대쪽 가장자리로 옮기면 다이얼 방향이 반전되는지 확인합니다.
4. **다이얼 선택**: 아이콘 톡 탭 · 엄지로 밀어 하이라이트 후 떼기 둘 다 동작하는지, 최근 앱이 7개 이상일 때 2단(안쪽/바깥쪽)으로 겹치지 않는지, 바깥 빈 영역·`✕`로 닫히는지 확인합니다.
5. **길게 누르기**: 버블을 이동 없이 약 0.4초 누르면 진동과 함께 다이얼이 먼저 뜨고, 대상 선택 → 말하기 → 끝나자마자 그 대상으로 복사/전송되는지(다이얼이 다시 안 뜨는지) 확인합니다. 끌어서 옮길 때는 길게 누르기 없이 이동만 되는지 확인합니다.
6. **모드 전환**: 설정 › `공유 UI 방식`을 `하단 캡슐`로 바꾸면 말이 끝난 뒤 예전처럼 하단 칩 줄이 뜨는지, 다시 `한 손 다이얼`로 바꾸면 다이얼이 뜨는지 확인합니다.
7. **덮어쓰기 업데이트**: v1.0.1 위에 설치하면 기존 설정(크기·투명도·최근 앱·히스토리)이 그대로 남고 테마만 차콜 그레이·다이얼 모드로 시작하는지 확인합니다.
8. 기존 흐름: `클립보드` 선택 시 진동 후 복사·캡슐 닫힘(배지·토스트 없음), `인식 끝나면 기본 공유 시트 바로 열기` ON 동작, 히스토리 복사/공유/삭제.

### 알려진 한계·참고

- **스포이드(화면 색 추출) 없음** — Android 보안 제약(다른 앱 화면 캡처 제한)으로 컬러 피커에서 뺐습니다.
- **런처 아이콘은 차콜 그레이 고정** — 50색을 아이콘에 반영하려면 activity-alias 50개가 필요한데 삼성 런처에서 깜빡임/사라짐 위험이 있어 하지 않았습니다. 테마 색은 버블·다이얼·파형·앱 화면에 즉시 반영됩니다.
- **시스템 음성 인식 서비스가 필요합니다.** 구글 앱(또는 제조사 음성 인식 서비스)이 없는 기기·계정에서는 안내 문구로 대체됩니다.
- Android 14/15/16 마이크 FGS 규칙에 따라 앱 화면에서 스위치를 켤 때 서비스가 시작됩니다. 배터리 최적화는 '제한 없음'을 권장합니다.
- 삼성 등 일부 제조사는 공유 시트에서 고른 앱을 `EXTRA_CHOSEN_COMPONENT`로 돌려주지 않을 수 있어, `기타`로 고른 앱이 최근 목록에 자동으로 쌓이지 않을 수 있습니다(실기기 확인 필요).
- 다이얼 가운데 말풍선은 작은 반경(93dp) 안에 맞추려고 **최대 2줄**까지만 표시하며, 더 긴 글은 말줄임 처리되고 전문은 히스토리에 남습니다.
- 공유를 시작하면 대상 앱 화면을 가리지 않도록 캡슐·다이얼이 자동으로 닫힙니다(버블은 남음).
- 알림 권한을 거부해도 플로팅 서비스는 동작하지만 상시 알림은 보이지 않습니다.
