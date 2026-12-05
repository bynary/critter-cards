package edu.cwi.swdv110.lootbox.engine;

/** Which drop table a slot in the pack was rolled from. */
public enum SlotType {
    /** the normal weights */
    NORMAL,
    /** the last slot's "at least a Rare" table */
    GUARANTEED,
    /** the pity timer ran out, so the pity rarity was forced */
    PITY
}
