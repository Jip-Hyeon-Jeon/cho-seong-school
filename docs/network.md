# 소켓 연결과 메시지 규약

최대 5명의 입장·퇴장, 반장 위임, 학칙 공유와 서버 기준 3→2→1 카운트다운을 제공한다.
카운트다운 중 참가자가 나가면 시작을 취소한다. 게임 진행(출제, 점수, DB 조회, 게임 종료)은 `GameEvents`를 구현한 `server.service.GameService`가 맡는다.

`GameSocketServer`는 소켓 연결을 수락하고 입력을 읽으며 연결 종료를 처리한다. `GameRoom`은 참가자·권한·학칙·카운트다운을 관리하고 게임 메시지를 중계한다. 방 상태 변경과 전송 순서는 같은 방 잠금으로 보호한다.

## 실행과 검사

Java 21, 프로젝트 루트에서 실행한다.

```powershell
.\gradlew.bat clean build
.\gradlew.bat runServer
.\gradlew.bat runClient
```

`runServer`는 Spring 앱 하나로 DB와 대기실 TCP 서버를 함께 실행한다(`server.config.GameSocketServerConfiguration`).
DB 계정은 프로젝트 루트의 `application-secret.properties`(gitignore)나 환경 변수 `DB_USERNAME`, `DB_PASSWORD`로 넣는다.
대기실 주소와 포트는 `application.properties`의 `lobby.bind-address`(기본 `0.0.0.0`, 같은 Wi-Fi의 다른 PC도 접속), `lobby.port`(기본 50024)로 바꾼다.
Ctrl+C로 종료하면 Spring이 `GameSocketServer.close()`로 소켓과 스레드를 정리한다.

DB 없이 대기실만 확인할 때는 `.\gradlew.bat runLobbyServer --args="50024 127.0.0.1"`을 쓰고 Enter로 종료한다. 이때는 게임 로직이 연결되지 않는다.
클라이언트(`client.ClientMain`)는 창 하나에서 로그인 → 대기실 → 게임 화면을 차례로 보여 준다.
테스트는 루프백 소켓으로 정원·반장 권한과 위임·설정 검증·카운트다운 취소/재시작·게임 메시지 전달을 확인하고, 게임 진행(정답 판정, 타이머, 묘수전 아이템)도 확인한다.
테스트의 DB는 H2나 가짜 `WordService`라서, 실제 MariaDB와 여러 PC/LAN 환경은 직접 실행해서 확인한다.

## 로그인과 화면 연결

Swing 이벤트 스레드에서 화면과 클라이언트를 만들고, 로그인 입력 검증 성공 시 한 번 접속한다.

```java
LobbyView lobby = new LobbyView();
LobbyClient client = new LobbyClient(lobby, gameScreenListener);
frame.setContentPane(new LobbyContainer(lobby));
frame.revalidate();
frame.repaint();
client.connect(serverIp, 50024, nickname, characterIndex);
```

캐릭터 번호는 세종대왕/퇴계이황/율곡이이/신사임당/이순신 순서의 0~4다. 로그인, 대기실 초상 파일(`ch번호.png`), 게임 화면 `Avatar`가 같은 번호를 쓴다. 닉네임은 1~8자이며 `|`와 제어 문자는 금지한다.
실제 조립은 `client.ClientFlow`가 한다. `LoginController`가 검증 후 `LoginListener`로 접속 정보를 넘기면 위 순서로 대기실에 접속한다.
대기실 `나가기`는 연결을 닫고 로그인 화면으로 돌아간다. 창 종료 시 `client.close()`를 호출하고 재접속은 새 객체로 한다.
화면 크기는 `client.view.Theme`(현재 1200×740)을 따른다.

대기실은 MVC로 나뉜다.
- Model `client.model.LobbyState`: 참가자, 반장, 내 번호, 대기·시작 중·게임 중 단계, 카운트다운 숫자, 학칙과 요청 대기 여부, 권한 판단(`canStart` 등)
- Controller `client.controller.NetworkLobbyController`: 서버 메시지와 버튼 요청을 받아 상태를 바꾸고 `view.render(state)` 호출. 학칙 변경·시작은 권한 확인 후 서버로 전송
- View `client.view.LobbyView`: 상태를 들고 있지 않고 `render(LobbyState)`로 그리기만 함
다른 화면에서 대기실 상태가 필요하면 `LobbyClient.lobbyState()`로 읽는다(Swing 스레드).

## 게임 연결

`GameScreenListener`는 Swing 이벤트 스레드에서 호출된다.

- `onStart(GameSession)`: 참가자·학칙 전달 및 게임 화면으로 전환.
- `onMessage(String)`: 게임 컨트롤러의 `handle(line)` 호출. 게임 시작 후 대기실 메시지가 아닌 줄은 이름과 관계없이 모두 전달한다.
- `onPlayers(List<ParticipantInfo>)`: 게임 중 참가자 목록 갱신.
- `onDisconnected(String)`, `onError(String)`: 입력 비활성화 또는 오류 안내.

`ClientFlow`는 게임 화면 컨트롤러를 `new GameRoomController(gameView, client::send)`로 만들어 대기실과 같은 연결을 넘긴다.
`gameView.setPlayers(...)`에는 참가자의 닉네임 목록을 전달한다. 소켓·수신 스레드를 새로 만들지 않는다.

서버는 `GameSocketServer(bindAddress, port, GameEvents)`로 게임 로직을 연결한다.
`GameEvents` 구현체는 `GameService`(`@Service`)이고, `runServer` 실행 시 Spring이 자동으로 주입한다. `GameService`는 DB Bean인 `WordService`를 생성자로 받는다.
`onStart`에서 출제·문제 타이머를 시작하고 `onAnswer`에서 정답을 판정한 뒤 `broadcast`로 전송한다.
`GameEvents`는 방 상태를 잠근(synchronized) 채로 호출되므로 DB 조회 같은 긴 작업으로 오래 막지 않는다. `onLeave`, `onRoomEmpty`와 서버 종료 시 타이머·자원을 정리한다.
게임을 끝낼 때는 `GAME_END|닉네임|점수|...`를 마지막으로 보낸다. 서버는 이 메시지를 전달한 뒤 방을 대기 상태로 되돌리고 `SETTINGS`를 다시 보낸다.
그 뒤 같은 게임이 늦게 보내는 메시지는 무시되며, 반장은 다시 시작할 수 있고 새 학동도 입장할 수 있다.
클라이언트는 `GAME_END`를 받으면 결과 화면을 보여 주고, `서당 마루로`는 같은 연결의 대기실로, `나가기`는 로그인 화면으로 돌아간다.
`GameEvents` Bean이 없거나 `runLobbyServer`로 실행하면 게임 로직이 없어 카운트다운까지만 제공한다.

## 메시지 규약

UTF-8 한 줄 메시지, 구분자 `|`, 최대 4096자. 아래는 지금 코드가 쓰는 규약이다.
코드에서는 메시지 이름을 문자열로 쓰지 않고 상수를 쓴다. 방(입장·학칙·시작·오류) 메시지와 오류 코드는 `RoomConstants.Message`, `RoomConstants.ErrorCode`, 게임 메시지는 `GameConstants.Protocol`에 있다.

| 방향 | 메시지 |
|---|---|
| 입장 요청 / 응답 | `JOIN|닉네임|캐릭터번호` / `WELCOME|참가자ID` |
| 참가자 목록 | `PLAYERS|반장ID|인원수|ID|닉네임|캐릭터번호|...` |
| 설정 요청 / 공유 | `SET_SETTINGS|LOW/MEDIUM/HIGH|5/10/15/20|15/30|NORMAL/ITEM` / `SETTINGS|난이도|문제수|초|방식` |
| 시작 요청 / 진행 | `START` / `COUNTDOWN|3`, `COUNTDOWN|2`, `COUNTDOWN|1`, `GAME_START` |
| 시작 취소 / 퇴장 / 오류 | `START_CANCELLED|PLAYER_LEFT` / `QUIT` / `ERROR|오류코드` |
| 라운드 시작 / 문제 / 힌트 | `ROUND|현재라운드|전체라운드` / `QUESTION|초성` / `HINT|뜻` |
| 남은 시간 (1초마다) | `TIME|남은초|전체초` |
| 답 제출 / 결과 | `ANSWER|단어` / `ANSWER|닉네임|단어|O/X` (O는 그 라운드의 첫 정답자뿐) |
| 점수 / 라운드 종료 | `SCORE|닉네임|점수` / `ROUND_END|정답|뜻` |
| 게임 종료 | `GAME_END|닉네임|점수|닉네임|점수|...` (점수 높은 순) |
| 묘수전 아이템 / 획득 / 약과 | `ITEM|GOTGAM/YAKGWA|단어|시작x|시작y|끝x|끝y` / `ITEM_GET|닉네임|종류` / `BLOCK|닉네임|초` |

기본 학칙은 하/10문제/30초/일반전이다. 게임 중 새 입장과 설정 변경은 거부한다.
게임이 끝나면 서버가 `GAME_END` 뒤에 `SETTINGS`를 다시 보내 방을 대기 상태로 되돌린다.
난이도 하/중/상은 `Difficulty.getLabel()`로 DB `word` 테이블의 `level` 값과 대응한다.
초상 파일(`lobby/portraits/ch번호.png`)이 없으면 "초상 준비 중"으로 표시한다. 기와·단청은 Java2D 재현(`HanokPainter`)이라 Figma 원본과 완전히 같지는 않다.
