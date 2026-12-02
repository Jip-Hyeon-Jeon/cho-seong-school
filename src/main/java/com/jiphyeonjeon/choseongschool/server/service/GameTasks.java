package com.jiphyeonjeon.choseongschool.server.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 게임 진행 중 방을 막지 않도록 별도 스레드에서 할 일을 실행한다.
 * 스레드는 데몬이라 서버가 꺼질 때 기다리지 않는다.
 */
final class GameTasks {

    private static final Logger log = LoggerFactory.getLogger(GameTasks.class);

    private GameTasks() { }

    /** 이름 붙은 스레드에서 바로 실행한다 */
    static Thread run(String name, Runnable task) {
        Thread thread = new Thread(() -> {
            try {
                task.run();
            } catch (RuntimeException e) {
                log.error("게임 처리 실패: {}", name, e);
            }
        }, name);
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    /** delayMillis 뒤에 실행한다. 기다리는 중에 interrupt되면 실행하지 않는다 */
    static Thread runLater(String name, long delayMillis, Runnable task) {
        return run(name, () -> {
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException e) {
                return; // 라운드나 게임이 먼저 정리된 경우
            }
            task.run();
        });
    }
}
