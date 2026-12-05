package edu.cwi.swdv110.lootbox.engine;

/**
 * One card that came out of a pack, plus how it got there.
 *
 * @param card     the creature
 * @param roll     the stage-1 random number, 0 ≤ roll &lt; 1 (shown to students
 *                 so they can see where it landed on the number line)
 * @param slotType which drop table the slot used
 * @param isNew    true if this is the first copy in the collection
 */
public record Pull(Card card, double roll, SlotType slotType, boolean isNew) {
}
