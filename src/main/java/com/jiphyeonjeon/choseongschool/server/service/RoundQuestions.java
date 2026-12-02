package com.jiphyeonjeon.choseongschool.server.service;

import com.jiphyeonjeon.choseongschool.server.entity.Word;

import java.text.Normalizer;
import java.util.List;

/** 한 판의 출제 순서와 현재 정답. 호출자는 GameService의 잠금을 보유한다. */
final class RoundQuestions {
    private List<Word> words = List.of();
    private int number;
    private Word current;
    private String answer;

    void reset(List<Word> words) {
        this.words = words;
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
}
