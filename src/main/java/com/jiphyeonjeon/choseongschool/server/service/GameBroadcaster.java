package com.jiphyeonjeon.choseongschool.server.service;

import com.jiphyeonjeon.choseongschool.common.network.LineMessages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.function.Consumer;

/**
 * 게임 메시지를 방 전체에 보낸다.
 * GameService의 잠금(synchronized) 밖에서만 부른다. 잠근 채 보내면 방 잠금과 서로 기다리며 멈출 수 있다.
 */
final class GameBroadcaster {

    private static final Logger log = LoggerFactory.getLogger(GameBroadcaster.class);

    private volatile Consumer<String> target; // 게임이 시작될 때 GameRoom이 넘겨준 방송 함수

    void setTarget(Consumer<String> target) {
        this.target = target;
    }

    /** 모은 줄을 순서대로 보낸다. 한 줄이 실패해도 나머지 줄은 보낸다 */
    void send(List<String> lines) {
        Consumer<String> current = target;
        if (current == null) return;
        for (String line : lines) {
            try {
                current.accept(line);
            } catch (RuntimeException e) {
                log.warn("전송 실패: {}", line, e);
            }
        }
    }

    void send(String line) {
        send(List.of(line));
    }

    /** 이름|값|값... 한 줄로 만든다 */
    static String line(String type, Object... fields) {
        return LineMessages.join(type, fields);
    }
}
