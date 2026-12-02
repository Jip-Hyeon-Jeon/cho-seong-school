package com.jiphyeonjeon.choseongschool.server.service;

import com.jiphyeonjeon.choseongschool.common.GameConstants.Protocol;
import com.jiphyeonjeon.choseongschool.common.model.Item;
import com.jiphyeonjeon.choseongschool.common.model.ItemKind;
import com.jiphyeonjeon.choseongschool.common.model.ParticipantInfo;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 아이템 종류별 효과(전략) 표.
 * 새 아이템은 ItemKind에 이름을 추가하고, ItemEffect 구현 클래스를 만들어 생성자에서 등록한다.
 * GameService의 잠금(synchronized) 안에서만 부른다.
 */
final class ItemEffects {

    private final Map<ItemKind, ItemEffect> effects = new EnumMap<>(ItemKind.class);

    ItemEffects(GameScores scores, ItemService itemService) {
        effects.put(ItemKind.GOTGAM, new GotgamEffect(scores));
        effects.put(ItemKind.YAKGWA, new YakgwaEffect(itemService));
        checkEveryItemHasEffect();
    }

    /** 아이템을 추가하고 효과 등록을 빠뜨리면 게임 중이 아니라 서버를 켤 때 바로 알 수 있게 한다 */
    private void checkEveryItemHasEffect() {
        for (ItemKind kind : ItemKind.values()) {
            if (!effects.containsKey(kind)) {
                throw new IllegalStateException("효과가 등록되지 않은 아이템: " + kind);
            }
        }
    }

    /** 누가 어떤 아이템을 먹었는지 알리고, 그 아이템의 효과를 적용한다 */
    void apply(Item item, ParticipantInfo player, List<String> out) {
        out.add(GameBroadcaster.line(Protocol.ITEM_GET, player.nickname(), item.getKind().name()));
        effects.get(item.getKind()).apply(player, out);
    }
}
