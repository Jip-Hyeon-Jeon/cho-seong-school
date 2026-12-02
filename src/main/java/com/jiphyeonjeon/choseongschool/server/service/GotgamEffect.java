package com.jiphyeonjeon.choseongschool.server.service;

import com.jiphyeonjeon.choseongschool.common.GameConstants.Protocol;
import com.jiphyeonjeon.choseongschool.common.model.ParticipantInfo;
import com.jiphyeonjeon.choseongschool.common.network.LineMessages;

import java.util.List;

/** 곶감: 먹은 학동과 1등의 점수를 바꾼다. 바뀐 두 사람의 점수를 SCORE로 알린다 */
final class GotgamEffect implements ItemEffect {

    private final GameScores scores;

    GotgamEffect(GameScores scores) {
        this.scores = scores;
    }

    @Override
    public void apply(ParticipantInfo player, List<String> out) {
        for (GameScores.Score score : scores.swapWithLeader(player.id())) {
            out.add(LineMessages.join(Protocol.SCORE, score.nickname(), score.points()));
        }
    }
}
