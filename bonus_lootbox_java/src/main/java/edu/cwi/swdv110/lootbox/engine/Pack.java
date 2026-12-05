package edu.cwi.swdv110.lootbox.engine;

import java.util.List;

/**
 * The result of {@link LootBox#openPack()}.
 *
 * @param pulls         the cards, in slot order
 * @param pityTriggered true if the pity timer forced the last card
 * @param packNumber    1 for the first pack of the session, 2 for the second...
 */
public record Pack(List<Pull> pulls, boolean pityTriggered, int packNumber) {
}
