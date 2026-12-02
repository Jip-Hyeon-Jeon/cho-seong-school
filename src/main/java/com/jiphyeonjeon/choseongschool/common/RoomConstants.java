package com.jiphyeonjeon.choseongschool.common;

/** 방(GameRoom) 하나의 규칙과 대기실 메시지. 클라이언트·서버 공용. 화면 크기는 Theme 참조. 상수 추가 규칙은 GameConstants와 같다 */
public final class RoomConstants {
    public static final int MAX_PLAYERS = 5;
    public static final int MAX_NICKNAME_LENGTH = 8;
    public static final int CHARACTER_COUNT = 5;
    private RoomConstants() { }

    /** [공용] 방 메시지 이름(입장, 학칙, 시작, 오류, 퇴장). 게임 진행 메시지는 GameConstants.Protocol. 구분자는 Protocol.SEPARATOR, 전체 형식은 docs/network.md */
    public static final class Message {

        /** 입장 요청(클라이언트→서버): JOIN|닉네임|캐릭터번호 */
        public static final String JOIN = "JOIN";

        /** 입장 허락(서버→본인): WELCOME|참가자ID */
        public static final String WELCOME = "WELCOME";

        /** 참가자 목록(서버→전원): PLAYERS|반장ID|인원수|ID|닉네임|캐릭터번호|... */
        public static final String PLAYERS = "PLAYERS";

        /** 학칙 변경 요청(반장→서버): SET_SETTINGS|난이도|문제수|초|방식 */
        public static final String SET_SETTINGS = "SET_SETTINGS";

        /** 현재 학칙(서버→전원): SETTINGS|난이도|문제수|초|방식 */
        public static final String SETTINGS = "SETTINGS";

        /** 과거 시작 요청(반장→서버): START */
        public static final String START = "START";

        /** 시작 카운트다운(서버→전원): COUNTDOWN|3, 2, 1 */
        public static final String COUNTDOWN = "COUNTDOWN";

        /** 게임 시작(서버→전원): GAME_START */
        public static final String GAME_START = "GAME_START";

        /** 시작 취소(서버→전원): START_CANCELLED|사유 */
        public static final String START_CANCELLED = "START_CANCELLED";

        /** 시작 취소 사유: 카운트다운 중에 학동이 나감 */
        public static final String PLAYER_LEFT = "PLAYER_LEFT";

        /** 오류(서버→본인): ERROR|오류코드. 오류코드는 ErrorCode */
        public static final String ERROR = "ERROR";

        /** 연결 끝내기(클라이언트→서버): QUIT */
        public static final String QUIT = "QUIT";

        private Message() { }
    }

    /** [공용] 서버가 ERROR|오류코드로 보내는 오류 코드(입장, 대기 중, 게임 중). 클라이언트는 코드마다 안내 문구를 보여 준다 */
    public static final class ErrorCode {

        /** 입장 메시지 형식이 틀림 */
        public static final String BAD_JOIN = "BAD_JOIN";

        /** 이름이 비었거나 너무 길거나 제어 문자가 있음 */
        public static final String BAD_NICKNAME = "BAD_NICKNAME";

        /** 캐릭터 번호가 범위 밖 */
        public static final String BAD_CHARACTER = "BAD_CHARACTER";

        /** 이미 게임을 시작한 방 */
        public static final String ROOM_BUSY = "ROOM_BUSY";

        /** 방 정원(MAX_PLAYERS)이 다 참 */
        public static final String ROOM_FULL = "ROOM_FULL";

        /** 같은 이름의 학동이 이미 있음 */
        public static final String DUPLICATE_NICKNAME = "DUPLICATE_NICKNAME";

        /** 반장만 할 수 있는 요청 */
        public static final String NOT_HOST = "NOT_HOST";

        /** 대기 중일 때만 할 수 있는 요청 */
        public static final String NOT_WAITING = "NOT_WAITING";

        /** 게임 중일 때만 할 수 있는 요청 */
        public static final String NOT_PLAYING = "NOT_PLAYING";

        /** 답안이 비었거나 구분자·제어 문자가 있음 */
        public static final String BAD_ANSWER = "BAD_ANSWER";

        /** 게임 진행 로직이 아직 연결되지 않음 */
        public static final String GAME_NOT_CONNECTED = "GAME_NOT_CONNECTED";

        /** 모르는 명령 */
        public static final String UNSUPPORTED_COMMAND = "UNSUPPORTED_COMMAND";

        /** 허용되지 않은 학칙 값 */
        public static final String BAD_SETTINGS = "BAD_SETTINGS";

        private ErrorCode() { }
    }
}
