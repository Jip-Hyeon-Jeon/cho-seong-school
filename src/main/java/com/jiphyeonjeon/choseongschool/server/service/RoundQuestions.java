package com.jiphyeonjeon.choseongschool.server.service;

import com.jiphyeonjeon.choseongschool.common.GameConstants.Protocol;
import com.jiphyeonjeon.choseongschool.common.network.LineMessages;
import com.jiphyeonjeon.choseongschool.server.entity.Word;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

/** 한 판의 출제 순서와 현재 정답. 호출자는 GameService의 잠금을 보유한다. */
final class RoundQuestions {
    private static final Logger log = LoggerFactory.getLogger(RoundQuestions.class);

    private List<Word> words = List.of();
    private int number;
    private Word current;
    private String answer;

    /** 출제 문장으로 보낼 수 없는 단어는 미리 빼서, 라운드 번호와 전체 문제 수가 항상 맞게 한다 */
    void reset(List<Word> words) {
        this.words = askable(words);
        number = 0;
        current = null;
        answer = null;
    }

    boolean hasNext() {
        return number < words.size();
    }

    Word next() {
        return words.get(number++);
    }

    int number() {
        return number;
    }

    int total() {
        return words.size();
    }

    void setCurrent(Word word) {
        current = word;
        answer = normalize(word.getWord());
    }

    Word current() {
        return current;
    }

    boolean matches(String input) {
        return normalize(input).equals(answer);
    }

    private static String normalize(String input) {
        // 분리형(NFD)과 조합형(NFC) 한글을 같은 정답으로 인정한다.
        return Normalizer.normalize(input.trim(), Normalizer.Form.NFC);
    }

    private static List<Word> askable(List<Word> words) {
        List<Word> askable = new ArrayList<>();
        for (Word word : words) {
            if (word == null) continue;
            try {
                LineMessages.validate(LineMessages.join(Protocol.QUESTION, word.getExample()));
                askable.add(word);
            } catch (RuntimeException e) {
                log.warn("출제할 수 없는 단어를 건너뜀: {}", word.getWord(), e);
            }
        }
        return List.copyOf(askable);
    }
}
