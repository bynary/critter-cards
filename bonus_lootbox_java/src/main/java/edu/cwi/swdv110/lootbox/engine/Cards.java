package edu.cwi.swdv110.lootbox.engine;

import java.util.List;

/**
 * THE CATALOG: every creature that can come out of a pack.
 *
 * Part 1 of the loot box pattern. Notice there are no drop chances here.
 * A card only says which rarity tier it belongs to. The odds live in
 * {@link Settings}, so designers can add a creature without re-tuning anything.
 *
 * Try it: add a fourth Rare. The chance of getting <i>a</i> Rare stays the
 * same, but the chance of getting <i>Glimmoth specifically</i> drops from 1/3
 * of the Rare slice to 1/4.
 */
public final class Cards {

    private Cards() {
        // only static members; no objects needed
    }

    /** List.of(...) makes an unmodifiable list, so nothing can change the catalog by accident. */
    public static final List<Card> CATALOG = List.of(
            // Common
            new Card("Puddlepup", "Water", Rarity.COMMON, 40),
            new Card("Mossmunch", "Grass", Rarity.COMMON, 45),
            new Card("Sparkit", "Electric", Rarity.COMMON, 35),
            new Card("Pebblor", "Rock", Rarity.COMMON, 50),
            new Card("Fluffwing", "Air", Rarity.COMMON, 30),
            new Card("Ashmouse", "Fire", Rarity.COMMON, 40),
            // Uncommon
            new Card("Torrentoad", "Water", Rarity.UNCOMMON, 70),
            new Card("Thornback", "Grass", Rarity.UNCOMMON, 75),
            new Card("Voltferret", "Electric", Rarity.UNCOMMON, 65),
            new Card("Cinderfox", "Fire", Rarity.UNCOMMON, 70),
            // Rare
            new Card("Glimmoth", "Light", Rarity.RARE, 90),
            new Card("Granitusk", "Rock", Rarity.RARE, 110),
            new Card("Gustwyrm", "Air", Rarity.RARE, 95),
            // Epic
            new Card("Abyssquid", "Water", Rarity.EPIC, 130),
            new Card("Blazewyrm", "Fire", Rarity.EPIC, 140),
            // Legendary
            new Card("Solarion", "Light", Rarity.LEGENDARY, 180),
            new Card("Nocturnyx", "Shadow", Rarity.LEGENDARY, 170));
}
