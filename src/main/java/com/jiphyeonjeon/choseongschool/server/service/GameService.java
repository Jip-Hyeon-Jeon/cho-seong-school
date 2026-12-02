package com.jiphyeonjeon.choseongschool.server.service;

import static com.jiphyeonjeon.choseongschool.server.service.GameBroadcaster.line;

import com.jiphyeonjeon.choseongschool.common.GameConstants.Protocol;
import com.jiphyeonjeon.choseongschool.common.model.GameMode;
import com.jiphyeonjeon.choseongschool.common.model.Item;
import com.jiphyeonjeon.choseongschool.common.model.LobbySettings;
import com.jiphyeonjeon.choseongschool.common.model.ParticipantInfo;
import com.jiphyeonjeon.choseongschool.server.GameEvents;
import com.jiphyeonjeon.choseongschool.server.entity.Word;
import com.jiphyeonjeon.choseongschool.server.timer.RoundTimer;
import com.jiphyeonjeon.choseongschool.server.timer.TimerListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 방 하나당 게임 한 판의 진행 흐름(출제 → 정답 판정·시간 초과 → 다음 라운드 → 종료)을 맡는다.
 * 메시지 형식은 GameConstants.Protocol을 따른다.
 * <p>
 * 역할 분담: 점수는 GameScores, 출제 순서는 RoundQuestions, 라운드 상태(epoch·타이머·다음 라운드 예약)는 RoundState,
 * 아이템 규칙은 ItemService, 아이템 효과는 ItemEffects, 메시지 전송은 GameBroadcaster, 별도 스레드 실행은 GameTasks가 맡는다.
 * <p>
 * 스레드 모델: 게임 상태는 synchronized(this)로 보호한다.
 * 단, 잠근 채로 전송하지 않는다. 먼저 잠근 채 보낼 줄을 목록에 모으고, 잠금을 놓은 뒤에 보낸다.
 * GameRoom은 방을 잠근 채 이 클래스를 부르고 전송도 방을 잠그기 때문에,
 * 이 클래스의 잠금을 쥔 채 전송하면 서로 상대의 잠금을 기다리며 멈출 수 있다(교착 상태).
 * (순서는 항상 방 잠금 → 이 클래스 잠금이고, 이 클래스 잠금 → 방 잠금은 만들지 않는다.)
 * DB 조회는 방을 막지 않도록 별도 스레드에서 한다.
 * epoch 값으로 "이미 끝난 라운드/게임"에서 늦게 도착한 일을 무시한다.
 */
@Service
public class GameService implements GameEvents, DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(GameService.class);
    private static final int NEXT_ROUND_DELAY_MS = 3000;

    private final WordService wordService;
    private final ItemService itemService;  // 묘수전 아이템 규칙
    private final GameBroadcaster broadcaster = new GameBroadcaster();

    // 아래 상태는 모두 synchronized(this) 안에서만 읽고 쓴다
    private final GameScores scores = new GameScores();
    private final RoundQuestions questions = new RoundQuestions();
    private final RoundState round = new RoundState();
    private final ItemEffects itemEffects;

    private boolean finished = true;
    private LobbySettings settings;

    public GameService(WordService wordService, ItemService itemService) {
        this.wordService = wordService;
        this.itemService = itemService;
        this.itemEffects = new ItemEffects(scores, itemService);
    }

    // ===================== 게임 시작 =====================

    @Override
    public void onStart(List<ParticipantInfo> participants, LobbySettings settings, Consumer<String> broadcast) {
        final long startEpoch;
        synchronized (this) {
            resetRound();
            finished = false;
            this.settings = settings;
            broadcaster.setTarget(broadcast);
            questions.reset(List.of());
            scores.reset(participants);
            startEpoch = round.epoch();
        }
        // GameRoom이 방을 잠근 채 부르므로, DB 조회는 별도 스레드에서 한다
        GameTasks.run("game-start", () -> loadWordsAndStart(settings, startEpoch));
    }

    /** 게임당 한 번만 문제를 뽑고 첫 라운드를 시작한다 */
    private void loadWordsAndStart(LobbySettings settings, long startEpoch) {
        List<Word> words;
        List<String> wordsForItems = List.of();
        try {
            words = wordService.readByLevel(settings.difficulty().getLabel(), settings.rounds());
            if (settings.mode() == GameMode.ITEM) {
                wordsForItems = wordService.readItemWords();
            }
        } catch (RuntimeException e) {
            log.error("게임에 필요한 단어를 조회하지 못했습니다. 모드: {}", settings.mode(), e);
            words = List.of(); // GAME_END를 보내 방을 대기 상태로 되돌린다.
        }
        List<String> out = new ArrayList<>();
        RoundTimer timer;
        long roundEpoch;
        synchronized (this) {
            if (round.epoch() != startEpoch || finished) return; // 조회하는 동안 방이 비었거나 새 게임이 시작됨
            questions.reset(words);
            itemService.startGame(wordsForItems);
            addScores(out);
            timer = prepareNextRound(out);
            roundEpoch = round.epoch();
        }
        broadcaster.send(out);
        startTimer(timer, roundEpoch);
    }

    // ===================== 라운드 진행 =====================

    /**
     * 다음 문제의 출제 줄을 out에 담고 타이머를 만든다(시작은 줄을 보낸 뒤). 문제가 없으면 게임을 끝낸다.
     * synchronized(this) 안에서만 부른다.
     */
    private RoundTimer prepareNextRound(List<String> out) {
        if (!questions.hasNext()) {
            finishGame(out);
            return null;
        }
        Word word = questions.next();
        // 라운드 번호를 먼저, 문제(초성이 포함된 예문)를 다음에 보낸다
        out.add(line(Protocol.ROUND, questions.number(), questions.total()));
        out.add(line(Protocol.QUESTION, word.getExample()));

        questions.setCurrent(word);
        long roundEpoch = round.begin();
        RoundTimer timer = createTimer(word, roundEpoch, settings.seconds());
        round.setTimer(timer);
        planItem(roundEpoch);
        return timer;
    }

    /** 1초마다 남은 시간, 절반이 지나면 힌트(뜻), 시간이 다 되면 라운드 종료 */
    private RoundTimer createTimer(Word word, long roundEpoch, int totalSeconds) {
        return new RoundTimer(totalSeconds, new TimerListener() {
            @Override
            public void onTick(int remainingSeconds) {
                sendIfCurrent(roundEpoch, line(Protocol.TIME, remainingSeconds, totalSeconds));
            }

            @Override
            public void onHintTime() {
                sendIfCurrent(roundEpoch, line(Protocol.HINT, word.getMeaning()));
            }

            @Override
            public void onTimeOut() {
                timeOut(roundEpoch);
            }
        });
    }

    /** 출제 줄을 보낸 뒤에 타이머를 시작한다. 그 사이에 라운드가 끝났다면 시작하지 않는다 */
    private void startTimer(RoundTimer timer, long roundEpoch) {
        if (timer == null) return;
        synchronized (this) {
            round.startTimer(timer, roundEpoch);
        }
    }

    // 사용자 정답 입력
    @Override
    public void onAnswer(ParticipantInfo player, String answer, Consumer<String> unused) {
        List<String> out = new ArrayList<>();
        synchronized (this) {
            // 게임에 없는 사람(이미 나간 사람 등)의 입력은 무시
            if (finished || !scores.contains(player.id()) || questions.current() == null) return;

            // 약과에 막힌 사용자의 답안은 버림
            if (itemService.isBlocked(player.id())) return;

            String trimmed = answer.trim();
            Item item = itemService.take(trimmed); // 사용자가 아이템을 획득했는지 확인
            if (item != null) {
                itemEffects.apply(item, player, out); // 아이템 단어면 정답 판정 대신 아이템 사용
            } else {
                judge(player, trimmed, out);
            }
        }
        broadcaster.send(out);
    }

    /** 정답 판정. O는 이번 라운드의 첫 정답자뿐이다. 오답이거나 이미 끝난 라운드의 답은 X. synchronized(this) 안에서만 부른다 */
    private void judge(ParticipantInfo player, String trimmed, List<String> out) {
        boolean correct = round.isActive() && questions.matches(trimmed);
        out.add(line(Protocol.ANSWER, player.nickname(), trimmed, correct ? Protocol.CORRECT : Protocol.WRONG));
        if (correct) {
            int points = scores.awardCorrectAnswer(player.id(), currentTimer.getRemainingSeconds(), settings.seconds());
            out.add(line(Protocol.SCORE, player.nickname(), points));
            endRound(out);
        }
    }

    /** 시간이 다 됐을 때 (타이머 스레드에서 호출) */
    private void timeOut(long roundEpoch) {
        List<String> out = new ArrayList<>();
        synchronized (this) {
            if (!round.isCurrent(roundEpoch)) return;
            endRound(out);
        }
        broadcaster.send(out);
    }

    /** 정답이 나왔거나 시간이 다 됐을 때: 정답과 뜻을 공개하고 잠시 뒤 다음 라운드로. synchronized(this) 안에서만 부른다 */
    private void endRound(List<String> out) {
        round.end();
        itemService.hideItem(); // 라운드가 끝나면 떠 있던 아이템도 사라진다 (화면은 ROUND_END를 받고 지운다)
        out.add(line(Protocol.ROUND_END, questions.current().getWord(), questions.current().getMeaning()));
        scheduleNextRound();
    }

    /** 3초 뒤 다음 라운드를 시작한다. 그 사이 방이 비거나 새 게임이 시작되면 아무것도 하지 않는다 */
    private void scheduleNextRound() {
        final long scheduledEpoch = round.epoch();
        round.setNextRound(GameTasks.runLater("game-next-round", NEXT_ROUND_DELAY_MS,
                () -> startNextRound(scheduledEpoch)));
    }

    private void startNextRound(long scheduledEpoch) {
        List<String> out = new ArrayList<>();
        RoundTimer timer = null;
        long roundEpoch;
        synchronized (this) {
            if (round.epoch() != scheduledEpoch) return;
            round.setNextRound(null);
            try {
                timer = prepareNextRound(out);
            } catch (RuntimeException e) {
                log.error("다음 라운드 시작 실패", e);
                out.clear();
                finishGame(out);
            }
            roundEpoch = round.epoch();
        }
        broadcaster.send(out);
        startTimer(timer, roundEpoch);
    }

    // ===================== 묘수전 아이템 (규칙은 ItemService, 효과는 ItemEffects) =====================

    /** 이번 라운드에 아이템을 낼지 정하고, 낸다면 잠시 뒤에 띄운다. synchronized(this) 안에서만 부른다 */
    private void planItem(long roundEpoch) {
        if (settings.mode() != GameMode.ITEM) return;
        boolean lastRound = !questions.hasNext();
        if (!itemService.shouldShow(lastRound)) return;
        GameTasks.runLater("game-item", itemService.delayMillis(lastRound), () -> showItem(roundEpoch));
    }

    /** 아이템을 띄운다. 그 사이 라운드가 끝났으면 띄우지 않는다 */
    private void showItem(long roundEpoch) {
        String itemLine;
        synchronized (this) {
            if (!round.isCurrent(roundEpoch)) return;
            itemLine = itemService.show(questions.current().getWord());
        }
        if (itemLine != null) {
            broadcaster.send(itemLine);
        }
    }

    // ===================== 점수·종료 =====================

    /** 현재 점수를 한 명씩 담는다. synchronized(this) 안에서만 부른다 */
    private void addScores(List<String> out) {
        for (GameScores.Score score : scores.inJoinOrder()) {
            out.add(line(Protocol.SCORE, score.nickname(), score.points()));
        }
    }

    /** 점수 높은 순으로 최종 결과를 담는다. GameRoom은 GAME_END를 보고 방을 대기 상태로 되돌린다. synchronized(this) 안에서만 부른다 */
    private void finishGame(List<String> out) {
        resetRound();
        finished = true;

        List<Object> fields = new ArrayList<>();
        for (GameScores.Score score : scores.ranking()) {
            fields.add(score.nickname());
            fields.add(score.points());
        }
        out.add(line(Protocol.GAME_END, fields.toArray()));
    }

    // ===================== 방 상태 변화 =====================

    @Override
    public void onLeave(ParticipantInfo player) {
        synchronized (this) {
            scores.remove(player.id());
        }
        // GameRoom이 방을 잠근 채 부르고, 이 뒤에 PLAYERS를 보낸다. 화면은 PLAYERS를 받으면 학동 줄을 다시 그리므로
        // 남은 사람의 점수는 PLAYERS 다음에 가야 한다. 별도 스레드의 전송은 방 잠금이 풀린 뒤에야 나가므로 순서가 맞는다
        GameTasks.run("game-leave", () -> {
            List<String> out = new ArrayList<>();
            synchronized (this) {
                if (!finished && !scores.isEmpty()) addScores(out);
            }
            broadcaster.send(out);
        });
    }

    @Override
    public void onRoomEmpty() {
        synchronized (this) {
            resetRound();
            finished = true;
            scores.clear();
            questions.reset(List.of());
        }
    }

    @Override
    public void destroy() {
        synchronized (this) {
            resetRound(); // 라운드 타이머 정리
        }
    }

    // ===================== 내부 도우미 =====================

    /** 진행 중인 라운드·타이머·예약 작업과 떠 있는 아이템을 모두 무효화한다. synchronized(this) 안에서만 부른다 */
    private void resetRound() {
        round.invalidate();
        itemService.clear();
    }

    /** 타이머가 부른 줄을, 그 라운드가 아직 진행 중일 때만 보낸다 */
    private void sendIfCurrent(long roundEpoch, String timerLine) {
        synchronized (this) {
            if (!round.isCurrent(roundEpoch)) return;
        }
        broadcaster.send(timerLine);
    }
}
