package com.jiphyeonjeon.choseongschool.server.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameScoresTest {

    @Test
    @DisplayName("남은 시간이 적을수록 점수가 줄어든다")
    void pointsDecreaseOverTime() {
        assertEquals(100, GameScores.pointsFor(30, 30)); // 바로 맞힘
        assertEquals(55, GameScores.pointsFor(15, 30));  // 절반 지남
        assertEquals(13, GameScores.pointsFor(1, 30));   // 마지막 1초
        assertTrue(GameScores.pointsFor(20, 30) > GameScores.pointsFor(10, 30));
    }
}
