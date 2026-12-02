package com.jiphyeonjeon.choseongschool.server.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.jiphyeonjeon.choseongschool.common.model.ParticipantInfo;

/** 아이템 효과 클래스를 GameService 없이 하나씩 확인한다 */
class ItemEffectTest {

    private final ParticipantInfo alice = new ParticipantInfo("1", "영희", 0);
    private final ParticipantInfo bob = new ParticipantInfo("2", "철수", 1);
    private final List<String> out = new ArrayList<>();

    @Test
    void gotgamSwapsPointsWithLeader() {
        GameScores scores = new GameScores();
        scores.reset(List.of(alice, bob));
        scores.awardCorrectAnswer(alice.id(), 30, 30);
        scores.awardCorrectAnswer(alice.id(), 30, 30); // 영희 200점, 철수 0점

        new GotgamEffect(scores).apply(bob, out);

        assertEquals(List.of("SCORE|철수|200", "SCORE|영희|0"), out);
        assertEquals("철수", scores.ranking().get(0).nickname());
    }

    @Test
    void yakgwaBlocksEveryoneButEater() {
        ItemService itemService = new ItemService();

        new YakgwaEffect(itemService).apply(alice, out);

        assertEquals(List.of("BLOCK|영희|5"), out);
        assertFalse(itemService.isBlocked(alice.id()));
        assertTrue(itemService.isBlocked(bob.id()));
    }

    @Test
    void gameServiceHasEffectForEveryItem() {
        // 효과가 빠진 아이템이 있으면 GameService 생성자에서 예외가 난다
        GameService game = assertDoesNotThrow(() -> new GameService(mock(WordService.class), new ItemService()));
        game.destroy();
    }
}
