package com.jiphyeonjeon.choseongschool.server.service;

import com.jiphyeonjeon.choseongschool.server.timer.RoundTimer;

/**
 * 지금 라운드의 진행 여부, 타이머, 다음 라운드 예약.
 * epoch는 라운드 시작/게임 종료/방 비움마다 올라가며, 타이머나 예약 작업이 늦게 도착했을 때
 * "이미 끝난 라운드/게임의 일"인지 구분하는 데 쓴다. 호출자는 GameService의 잠금을 보유한다.
 */
final class RoundState {

    private boolean active;
    private long epoch;
    private RoundTimer timer;
    private Thread nextRound;   // 다음 라운드를 기다리는 스레드

    long epoch() {
        return epoch;
    }

    boolean isActive() {
        return active;
    }

    /** roundEpoch의 라운드가 아직 진행 중인지 */
    boolean isCurrent(long roundEpoch) {
        return active && epoch == roundEpoch;
    }

    /** 새 라운드를 진행 중으로 만들고 그 라운드의 epoch를 돌려준다 */
    long begin() {
        active = true;
        return ++epoch;
    }

    void setTimer(RoundTimer timer) {
        this.timer = timer;
    }

    /** 지금 라운드 타이머의 남은 시간(초). 정답 점수 계산에 쓴다. 타이머가 없으면 0 */
    int remainingSeconds() {
        return timer == null ? 0 : timer.getRemainingSeconds();
    }

    /** 그 라운드가 아직 진행 중이고 timer가 지금 라운드의 타이머일 때만 시작한다 */
    void startTimer(RoundTimer timer, long roundEpoch) {
        if (isCurrent(roundEpoch) && this.timer == timer) {
            timer.start();
        }
    }

    /** 정답이 나왔거나 시간이 다 되어 라운드를 끝낸다 */
    void end() {
        active = false;
        stopTimer();
    }

    void setNextRound(Thread nextRound) {
        this.nextRound = nextRound;
    }

    /** 진행 중인 라운드·타이머·다음 라운드 예약을 모두 무효화한다 */
    void invalidate() {
        epoch++;
        end();
        if (nextRound != null) {
            if (nextRound != Thread.currentThread()) {
                nextRound.interrupt();
            }
            nextRound = null;
        }
    }

    private void stopTimer() {
        if (timer != null) {
            timer.stop();
            timer = null;
        }
    }
}
