package com.jiphyeonjeon.choseongschool.server.service;

import com.jiphyeonjeon.choseongschool.common.GameConstants;
import com.jiphyeonjeon.choseongschool.common.GameConstants.Protocol;
import com.jiphyeonjeon.choseongschool.common.model.ParticipantInfo;
import com.jiphyeonjeon.choseongschool.common.network.LineMessages;

import java.util.List;

/** 약과: 먹은 학동을 뺀 나머지가 BLOCK_SECONDS초 동안 답을 낼 수 없다. 막는 시간은 ItemService가 잰다 */
final class YakgwaEffect implements ItemEffect {

    private final ItemService itemService;

    YakgwaEffect(ItemService itemService) {
        this.itemService = itemService;
    }

    @Override
    public void apply(ParticipantInfo player, List<String> out) {
        itemService.block(player.id());
        out.add(LineMessages.join(Protocol.BLOCK, player.nickname(), GameConstants.Item.BLOCK_SECONDS));
    }
}
