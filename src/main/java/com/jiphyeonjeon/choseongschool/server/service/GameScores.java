package com.jiphyeonjeon.choseongschool.server.service;

import com.jiphyeonjeon.choseongschool.common.model.ParticipantInfo;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** 한 판의 참가자 점수와 순위. 호출자는 GameService의 잠금을 보유한다. */
final class GameScores {
    private static final int MAX_POINTS = 100; // 시간이 꽉 차 있을 때 맞히면 받는 점수
    private static final int MIN_POINTS = 10;  // 마지막 순간에 맞혀도 받는 최소 점수

    record Score(String nickname, int points) { }

    private static final class PlayerState {
        final String nickname;
        int points;

        PlayerState(String nickname) {
            this.nickname = nickname;
        }

        Score snapshot() {
            return new Score(nickname, points);
        }
    }

    private final Map<String, PlayerState> players = new LinkedHashMap<>();
    private final Random random = new Random();

    void reset(List<ParticipantInfo> participants) {
        clear();
        for (ParticipantInfo participant : participants) {
            players.put(participant.id(), new PlayerState(participant.nickname()));
        }
    }

    boolean contains(String playerId) {
        return players.containsKey(playerId);
    }

    boolean isEmpty() {
        return players.isEmpty();
    }

    void remove(String playerId) {
        players.remove(playerId);
    }

    void clear() {
        players.clear();
    }

    /** 남은 시간에 비례해 점수를 준다. 빨리 맞힐수록 MAX_POINTS에 가깝다 */
    int awardCorrectAnswer(String playerId, int remainingSeconds, int totalSeconds) {
        PlayerState player = players.get(playerId);
        player.points += pointsFor(remainingSeconds, totalSeconds);
        return player.points;
    }

    static int pointsFor(int remainingSeconds, int totalSeconds) {
        return MIN_POINTS + (MAX_POINTS - MIN_POINTS) * remainingSeconds / totalSeconds;
    }

    /** 공동 1위가 있으면 그중 한 명을 무작위로 고른다. */
    List<Score> swapWithLeader(String playerId) {
        PlayerState player = players.get(playerId);
        int highest = players.values().stream().mapToInt(p -> p.points).max().orElseThrow();
        List<PlayerState> leaders = players.values().stream().filter(p -> p.points == highest).toList();
        PlayerState leader = leaders.get(random.nextInt(leaders.size()));

        int previous = player.points;
        player.points = leader.points;
        leader.points = previous;
        return List.of(player.snapshot(), leader.snapshot());
    }

    List<Score> inJoinOrder() {
        return players.values().stream().map(PlayerState::snapshot).toList();
    }

    List<Score> ranking() {
        return inJoinOrder().stream()
                .sorted(Comparator.comparingInt(Score::points).reversed())
                .toList();
    }
}
