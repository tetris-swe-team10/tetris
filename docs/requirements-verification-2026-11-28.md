# 요구사항 보완 검증 — 2026-11-28

대상은 origin/main d44b644 + 점수·확률·P2P 확정 점수 수정이다. A-codex의 시연 기능과 미커밋 효과음은 main 검증 사본에서 제외했다. PR #70은 사용자 지시로 수정·병합하지 않는다.

## 구현 변경
- 선택한 기본 속도 750/1000/1250ms에 대해 실제로 가속된 낙하만 2점. 시작은 모두 1점.
- I 실제 확률 Easy 1.2/7, Normal 1/7, Hard 0.8/7. 다른 여섯 블록은 동일 확률.
- P2P: 클라이언트가 자기 제한시간 종료 시 FinalScoreMessage를 1회 보내고 이후 입력·자동 낙하는 차단한다. 서버도 자기 종료 후 최종 점수를 기다려 판정한다. 마지막 보드 점수로 추측하지 않는다. 확정 점수 중복은 무시하고 5초 미수신은 연결 끊김 처리한다. 늦은 top-out도 처리한다.
- 프로토콜이 추가됐으므로 양쪽 PC 모두 같은 수정 빌드를 사용해야 한다. 이전 클라이언트는 최종 점수를 보내지 않아 제한시간 종료 후 연결 종료된다.

## 자동 검증
검증 소스: app/build/main-verification-20261128. git archive로 main을 추출한 읽기 기준 사본에 이번 수정만 적용했다. 별도 Git 브랜치·워크트리가 아니다.

전체 커버리지·패키지 측정은 이번 최종 평가 증거 요청에 한해서 수행한다. 원래 로컬 작업 폴더의 선별 테스트 결과를 main 전체 커버리지라고 표시하지 않는다. 실행 결과는 완료 후 아래에 추가한다.

## 실제 환경에서 남는 측정
- 최소 사양(1.2GHz·1GB RAM): 실제 해당 사양 PC 또는 자원을 제한한 VM에서 배포본을 실행하고 부팅 후 시작·게임·설정·종료, 사용 메모리와 입력 반응을 기록해야 한다. 고사양 PC에서 앱이 1GB 미만인 것만으로 시스템 전체 조건을 충족했다고 단정하지 않는다.
- 두 PC: 같은 LAN에서 동일 수정 빌드로 P2P 일반/아이템/시간제한 실행. 지연 표시 값을 여러 번 기록하고 200ms 이하인지 확인한다. 종료 직전 점수를 얻은 클라이언트의 결과와 서버의 결과가 일치해야 한다. 연결 종료·대기실 복귀·재접속도 기록한다.
- 결과 표에는 실행자·시간·두 PC OS/CPU/RAM·빌드 해시·네트워크·지연 표본·성공/실패를 적는다. 현 세션에는 두 번째 실제 PC가 없으므로 미실행으로 유지한다.

이 보고서는 자동 측정과 수동 실측을 분리한다. 아직 main에 병합 완료된 수정으로 표현하지 않는다.

## 완료된 자동 검증 결과

2026-11-28, Windows 11 Home 10.0.26200 / i5-1340P(MaxClockSpeed 1900MHz) / 물리 RAM 16,785,620,992 bytes. 최소 사양 환경이 아니다.

- 단위 테스트 371건 + UI 테스트 54건 = 총 425건, 실패·오류·건너뜀 0.
- 전체 main 클래스 분모의 LINE: covered 4513 / missed 424 / total 4937 = **91.41%**. test.exec와 uiTest.exec는 동일 검증 소스 실행으로 생성했다.
- Windows ZIP 검증 성공: 압축 해제 95,209,244 bytes(95.21MB), 아이콘·전용 런타임 포함, Tetris 창 생성 및 정상 종료.
- ZIP SHA-256: 214FD371A37F2768013980DA582B7CFF1B0EF137CBF6985DB68724DC7A2F69B2.
- 경로: app/build/main-verification-20261128/app/build/distributions/Tetris-Windows-x64.zip. 커버리지 HTML: 같은 app/build 아래 reports/jacoco/test/html/index.html. 패키지 JSON: reports/packaging/windows.json.
- 첫 전체 명령은 오프라인 JaCoCo 보고서 의존성 부족으로 보고서 단계에서 실패했다. 테스트는 이미 통과했고, 온라인으로 필요한 의존성을 받은 뒤 보고서·패키지 검증만 이어서 성공했다. 실패를 숨기거나 전체 명령이 한 번에 통과했다고 표현하지 않는다.

```powershell
# 검증 사본 루트에서
.\gradlew.bat :app:test :app:uiTest :app:jacocoTestReport :app:verifyWindowsPackage --offline --no-daemon
# 보고서 의존성 부족 후 이어서 완료한 명령
.\gradlew.bat :app:jacocoTestReport :app:verifyWindowsPackage --no-daemon
```

main에 아직 병합된 수치가 아니라 main d44b644 + 이번 수정의 후보 수치다. 제출 시 다른 코드가 추가되면 해당 최종 커밋에서 다시 확인한다. 실제 두 PC·1GB 시스템 검증은 여전히 미실행이다.
