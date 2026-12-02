package com.jiphyeonjeon.choseongschool.server.service;

import com.jiphyeonjeon.choseongschool.common.model.ParticipantInfo;

import java.util.List;

/**
 * 묘수전 아이템 하나의 효과 (전략 패턴).
 * 아이템마다 이 인터페이스를 구현한 클래스를 하나씩 두고, GameService는 어떤 아이템인지 따지지 않고 apply만 부른다.
 * 새 아이템은 ItemKind에 이름을 추가하고, 효과 클래스를 만들어 ItemEffects의 효과 표에 등록하면 된다.
 * GameService의 잠금(synchronized) 안에서만 부른다.
 */
interface ItemEffect {

    /** 아이템을 먹은 학동에게 효과를 적용하고, 모두에게 보낼 메시지를 out에 담는다 */
    void apply(ParticipantInfo player, List<String> out);
}
