package edu.cwi.swdv110.lootbox.engine;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Experiments built on top of {@link LootBox}. Both front ends use these,
 * so the console and the JavaFX app always agree on the numbers.
 */
public final class Simulation {

    private Simulation() {
    }

    /**
     * What a big batch of packs looked like.
     *
     * @param packs          how many packs were opened
     * @param normalCards    how many cards came from NORMAL slots
     * @param normalCounts   rarity -> count, NORMAL slots only (so it can be compared
     *                       with the normal weights; the guaranteed slot has its own table)
     * @param gaps           for every pack that had the pity rarity: how many packs it took
     *                       since the previous one (1 = back to back)
     * @param longestDrought most packs in a row without the pity rarity
     * @param pityTriggers   how many times the pity timer fired
     */
    public record Result(int packs, int normalCards, Map<Rarity, Integer> normalCounts,
                         List<Integer> gaps, int longestDrought, int pityTriggers) {

        /** Observed percentage of normal-slot cards with this rarity. */
        public double observedPercent(Rarity r) {
            return normalCards == 0 ? 0 : normalCounts.get(r) * 100.0 / normalCards;
        }

        /** Average packs per pity-rarity card (e.g. "a Legendary every 11.4 packs"). */
        public double averageGap() {
            return gaps.isEmpty() ? Double.NaN : (double) packs / gaps.size();
        }
    }

    /** Open {@code packs} packs with the given settings and seed, and collect statistics. */
    public static Result run(Settings settings, int packs) {
        LootBox box = new LootBox(Cards.CATALOG, settings, LootBox.seededRng(settings.seed));
        Map<Rarity, Integer> counts = new EnumMap<>(Rarity.class);
        for (Rarity r : Rarity.values()) {
            counts.put(r, 0);
        }
        List<Integer> gaps = new ArrayList<>();
        int normalCards = 0;
        int sinceLast = 0;

        for (int i = 0; i < packs; i++) {
            Pack pack = box.openPack();
            boolean hit = false;
            for (Pull pull : pack.pulls()) {
                Rarity r = pull.card().rarity();
                if (pull.slotType() == SlotType.NORMAL) {
                    counts.merge(r, 1, Integer::sum);
                    normalCards++;
                }
                if (r == settings.pityRarity) {
                    hit = true;
                }
            }
            sinceLast++;
            if (hit) {
                gaps.add(sinceLast);
                sinceLast = 0;
            }
        }
        return new Result(packs, normalCards, counts, gaps, box.getLongestDrought(), box.getPityTriggers());
    }

    /**
     * The first {@code count} cards a fresh session would give. Used by the
     * "compare presets" demo: same seed, different weights.
     */
    public static List<Pull> firstPulls(Settings settings, int count) {
        LootBox box = new LootBox(Cards.CATALOG, settings, LootBox.seededRng(settings.seed));
        List<Pull> pulls = new ArrayList<>();
        while (pulls.size() < count) {
            for (Pull p : box.openPack().pulls()) {
                if (pulls.size() < count) {
                    pulls.add(p);
                }
            }
        }
        return pulls;
    }
}
