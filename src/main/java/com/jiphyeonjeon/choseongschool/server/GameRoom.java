package com.jiphyeonjeon.choseongschool.server;

import com.jiphyeonjeon.choseongschool.common.GameConstants.Protocol;
import com.jiphyeonjeon.choseongschool.common.RoomConstants;
import com.jiphyeonjeon.choseongschool.common.RoomConstants.ErrorCode;
import com.jiphyeonjeon.choseongschool.common.RoomConstants.Message;
import com.jiphyeonjeon.choseongschool.common.model.Difficulty;
import com.jiphyeonjeon.choseongschool.common.model.GameMode;
import com.jiphyeonjeon.choseongschool.common.model.LobbySettings;
import com.jiphyeonjeon.choseongschool.common.model.ParticipantInfo;
import com.jiphyeonjeon.choseongschool.common.model.RoomState;
import com.jiphyeonjeon.choseongschool.common.network.LineMessages;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** 입장·퇴장, 학칙, 카운트다운과 방의 게임 메시지를 관리한다. */
final class GameRoom {
    // 방 잠금 안에서 상태 변경과 메시지 전송 순서를 함께 보장한다.
    private final Map<Integer, Session> members = new LinkedHashMap<>(); // 첫 입장자가 반장
    private int nextId = 1;
    private LobbySettings settings = LobbySettings.DEFAULT;
    private RoomState state = RoomState.WAITING;
    private long countdownId; // 취소된 카운트다운과 이전 게임의 늦은 전송을 구분
    private final GameEvents gameEvents;
    private final BooleanSupplier serverRunning;

    GameRoom(GameEvents gameEvents, BooleanSupplier serverRunning) {
        this.gameEvents = gameEvents;
        this.serverRunning = serverRunning;
    }

    synchronized boolean join(Session session, String line) {
        String[] parts = line == null ? new String[0] : LineMessages.split(line);
        if (parts.length != 3 || !parts[0].equals(Message.JOIN)) return reject(session, ErrorCode.BAD_JOIN);
        String nickname = parts[1].trim();
        if (nickname.isBlank() || nickname.length() > RoomConstants.MAX_NICKNAME_LENGTH || nickname.chars().anyMatch(Character::isISOControl)) {
            return reject(session, ErrorCode.BAD_NICKNAME);
        }
        String characterField = parts[2];
        int character = characterField.length() == 1 ? characterField.charAt(0) - '0' : -1;
        if (character < 0 || character > '9' - '0' || character >= RoomConstants.CHARACTER_COUNT) {
            return reject(session, ErrorCode.BAD_CHARACTER);
        }
        if (state != RoomState.WAITING) return reject(session, ErrorCode.ROOM_BUSY);
        if (members.size() >= RoomConstants.MAX_PLAYERS) return reject(session, ErrorCode.ROOM_FULL);
        for (Session member : members.values()) {
            if (member.nickname.equals(nickname)) return reject(session, ErrorCode.DUPLICATE_NICKNAME);
        }
        session.id = nextId++;
        session.nickname = nickname;
        session.character = character;
        members.put(session.id, session);
        session.send(Message.WELCOME + Protocol.SEPARATOR + session.id);
        broadcastPlayers();
        session.send(Message.SETTINGS + Protocol.SEPARATOR + settings.fields());
        return true;
    }

    synchronized void processCommand(Session session, String line) {
        if (!members.containsKey(session.id)) return;
        if (line.equals(Message.START)) {
            if (!isHost(session)) commandError(session, ErrorCode.NOT_HOST);
            else if (state != RoomState.WAITING) commandError(session, ErrorCode.NOT_WAITING);
            else startCountdown();
            return;
        }
        String[] fields = LineMessages.split(line);
        if (fields[0].equals(Protocol.ANSWER)) {
            if (state != RoomState.PLAYING) commandError(session, ErrorCode.NOT_PLAYING);
            else if (fields.length != 2 || fields[1].isBlank()
                    || fields[1].chars().anyMatch(Character::isISOControl)) commandError(session, ErrorCode.BAD_ANSWER);
            else if (gameEvents == null) commandError(session, ErrorCode.GAME_NOT_CONNECTED);
            else gameEvents.onAnswer(session.info(), fields[1].trim(), gameBroadcast(countdownId));
            return;
        }
        String error = null;
        if (!fields[0].equals(Message.SET_SETTINGS)) {
            error = ErrorCode.UNSUPPORTED_COMMAND;
        } else if (!isHost(session)) {
            error = ErrorCode.NOT_HOST;
        } else if (state != RoomState.WAITING) {
            error = ErrorCode.NOT_WAITING;
        } else {
            try {
                if (fields.length != 5) throw new IllegalArgumentException();
                settings = new LobbySettings(Difficulty.valueOf(fields[1]), Integer.parseInt(fields[2]),
                        Integer.parseInt(fields[3]), GameMode.valueOf(fields[4])); // 네 값 검증 후 일괄 적용
            } catch (IllegalArgumentException e) {
                error = ErrorCode.BAD_SETTINGS;
            }
        }
        if (error != null) {
            commandError(session, error);
            return;
        }
        for (Session member : members.values()) member.send(Message.SETTINGS + Protocol.SEPARATOR + settings.fields());
    }

    private boolean isHost(Session session) {
        return session.id == members.keySet().iterator().next();
    }

    private void commandError(Session session, String error) {
        session.send(Message.ERROR + Protocol.SEPARATOR + error);
        session.send(Message.SETTINGS + Protocol.SEPARATOR + settings.fields());
    }

    private boolean reject(Session session, String reason) {
        session.send(Message.ERROR + Protocol.SEPARATOR + reason);
        return false;
    }

    /** 3 → 2 → 1을 1초 간격으로 알리고 게임을 시작한다. 중간에 취소되면 번호가 달라 멈춘다. */
    private void startCountdown() {
        state = RoomState.STARTING;
        long id = ++countdownId;
        Thread countdown = new Thread(() -> runCountdown(id), "lobby-countdown");
        countdown.setDaemon(true);
        countdown.start();
    }

    private void runCountdown(long id) {
        for (int number = 3; number >= 1; number--) {
            synchronized (this) {
                if (!isCountingDown(id)) return;
                broadcast(Message.COUNTDOWN + Protocol.SEPARATOR + number);
            }
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                return;
            }
        }
        synchronized (this) {
            if (!isCountingDown(id)) return;
            state = RoomState.PLAYING;
            broadcast(Message.GAME_START);
            if (gameEvents != null) {
                gameEvents.onStart(members.values().stream().map(Session::info).toList(), settings, gameBroadcast(id));
            }
        }
    }

    private boolean isCountingDown(long id) {
        return serverRunning.getAsBoolean() && state == RoomState.STARTING && countdownId == id;
    }

    /** 게임 로직이 방 전체에 보내는 통로. 이전 게임의 늦은 전송은 버린다. */
    private Consumer<String> gameBroadcast(long gameId) {
        return line -> {
            LineMessages.validate(line);
            synchronized (this) {
                if (!serverRunning.getAsBoolean() || state != RoomState.PLAYING || countdownId != gameId) return;
                broadcast(line);
                if (line.equals(Protocol.GAME_END) || line.startsWith(Protocol.GAME_END + Protocol.SEPARATOR)) {
                    endGame();
                }
            }
        };
    }

    /** 게임 로직이 GAME_END를 보내면 방을 대기 상태로 되돌려 다시 시작·입장할 수 있게 한다 */
    private void endGame() {
        state = RoomState.WAITING;
        countdownId++; // 끝난 게임이 늦게 보내는 메시지는 무시
        for (Session member : members.values()) member.send(Message.SETTINGS + Protocol.SEPARATOR + settings.fields());
    }

    private void broadcast(String line) {
        LineMessages.validate(line);
        for (Session member : members.values()) member.send(line);
    }

    synchronized void leave(Session session) {
        if (members.remove(session.id) == null) return;
        if (state == RoomState.PLAYING && gameEvents != null) gameEvents.onLeave(session.info());
        boolean cancel = state == RoomState.STARTING;
        if (cancel || members.isEmpty()) {
            countdownId++;
            state = RoomState.WAITING;
        }
        if (members.isEmpty()) {
            settings = LobbySettings.DEFAULT;
            if (gameEvents != null) gameEvents.onRoomEmpty();
        }
        broadcastPlayers();
        if (cancel) broadcast(Message.START_CANCELLED + Protocol.SEPARATOR + Message.PLAYER_LEFT);
    }

    private void broadcastPlayers() {
        if (members.isEmpty()) return;
        int hostId = members.keySet().iterator().next();
        StringBuilder line = new StringBuilder(Message.PLAYERS + Protocol.SEPARATOR + hostId + Protocol.SEPARATOR + members.size());
        for (Session member : members.values()) {
            line.append(Protocol.SEPARATOR).append(member.id)
                    .append(Protocol.SEPARATOR).append(member.nickname)
                    .append(Protocol.SEPARATOR).append(member.character);
        }
        for (Session member : members.values()) member.send(line.toString());
    }

    /** 접속자의 방 내부 정보와 메시지 전송 콜백. */
    static final class Session {
        private final Consumer<String> sendLine;
        private int id;
        private String nickname;
        private int character;

        Session(Consumer<String> sendLine) {
            this.sendLine = sendLine;
        }

        ParticipantInfo info() { return new ParticipantInfo(Integer.toString(id), nickname, character); }

        void send(String line) { sendLine.accept(line); }
    }
}
