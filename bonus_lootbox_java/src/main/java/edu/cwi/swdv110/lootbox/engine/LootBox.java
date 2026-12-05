package edu.cwi.swdv110.lootbox.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.DoubleSupplier;

/**
 * THE LOOT BOX ENGINE.
 *
 * Part 3 of the loot box pattern (the weighted random picker) plus the code
 * that applies part 4 (the rules: pack size, guaranteed slot, pity timer).
 *
 * This class knows HOW to open a pack. It does not know what the odds are;
 * those come in through {@link Settings}. It also knows nothing about
 * screens, buttons or {@code System.out}. The console app and the JavaFX app
 * both use this exact class, unchanged.
 *
 * <h2>The {@code rng} parameter (dependency injection)</h2>
 * The engine never creates its own random number generator. You hand it a
 * {@link DoubleSupplier}: anything with a {@code getAsDouble()} method that
 * returns a number in [0, 1).
 * <pre>
 *   new LootBox(Cards.CATALOG, settings, new Random(42)::nextDouble); // real game, seed 42
 *   new LootBox(Cards.CATALOG, settings, () -&gt; 0.995);               // test: always roll 0.995
 * </pre>
 * Handing a class the thing it depends on, instead of letting it create it,
 * is called <b>dependency injection</b>. It makes the engine easy to test:
 * pass a fake rng and you know exactly which cards should come out.
 */
public class LootBox {

    /**
     * The result of a weighted pick.
     *
     * @param rarity the winning tier
     * @param roll   the raw random number 0..1 (only kept so the UI can show it)
     */
    public record Pick(Rarity rarity, double roll) {
    }

    /** Convenience: a seeded {@link java.util.Random} as a DoubleSupplier. */
    public static DoubleSupplier seededRng(long seed) {
        Random random = new Random(seed);
        return random::nextDouble;     // a method reference: "call random.nextDouble()"
    }

    // =====================================================================
    // Static helpers: pure functions of their arguments, no state
    // =====================================================================

    /** Add up all the weights (missing tiers count as 0). */
    public static int totalWeight(Map<Rarity, Integer> weights) {
        int total = 0;
        for (Rarity r : Rarity.values()) {
            total += weights.getOrDefault(r, 0);
        }
        return total;
    }

    /**
     * THE CORE ALGORITHM: weighted random selection ("roulette wheel" selection).
     *
     * <pre>
     *   weights:  Common=60   Uncommon=25   Rare=10   Epic=4   Legendary=1
     *
     *   0                          60          85      95   99 100
     *   |-------- Common ----------|-Uncommon--|-Rare--|Epic|L|
     *                         ^
     *                       roll = 52.3  -&gt; lands in Common
     * </pre>
     * <ol>
     *   <li>Add up all the weights (total = 100).</li>
     *   <li>Pick a random number in [0, total) (roll = 52.3).</li>
     *   <li>Walk the slices in a FIXED order, keeping a running sum. The first
     *       slice whose running sum is greater than the roll wins.</li>
     * </ol>
     * A wider slice covers more of the number line, so it gets hit more often.
     * That's all "weight" means.
     *
     * @throws IllegalArgumentException if every weight is 0
     */
    public static Pick weightedPick(Map<Rarity, Integer> weights, DoubleSupplier rng) {
        int total = totalWeight(weights);
        if (total <= 0) {
            throw new IllegalArgumentException("Every weight is 0, so nothing can ever be picked. Check Settings.");
        }

        // ONE random number per pick, scaled to [0, total).
        // We don't use random.nextInt(total): then two presets with different
        // totals could consume random numbers differently, and the "compare
        // presets" demo would stop showing the SAME roll in each column.
        double fraction = rng.getAsDouble();
        double roll = fraction * total;

        int runningSum = 0;
        Rarity lastValid = null;
        for (Rarity r : Rarity.values()) {          // values() = fixed, declared order
            int w = weights.getOrDefault(r, 0);
            if (w > 0) {                            // a 0-weight tier has no slice at all
                runningSum += w;
                lastValid = r;
                if (roll < runningSum) {
                    return new Pick(r, fraction);
                }
            }
        }
        // Floating-point rounding could (very rarely) get us here.
        // Falling back to the last valid tier is the standard safety net.
        return new Pick(lastValid, fraction);
    }

    /**
     * Turn a weight table into percentages so the odds can be DISCLOSED to
     * players. Both major app stores require this for paid loot boxes.
     */
    public static Map<Rarity, Double> odds(Map<Rarity, Integer> weights) {
        int total = totalWeight(weights);
        Map<Rarity, Double> result = new EnumMap<>(Rarity.class);
        for (Rarity r : Rarity.values()) {
            result.put(r, total > 0 ? weights.getOrDefault(r, 0) * 100.0 / total : 0.0);
        }
        return result;
    }

    // =====================================================================
    // Instance state: each box is one player's session
    // =====================================================================

    private final Settings settings;
    private final DoubleSupplier rng;
    private final Map<Rarity, List<Card>> pools = new EnumMap<>(Rarity.class);
    private final int catalogSize;

    // card name -> copies owned. LinkedHashMap remembers the order cards were found.
    private final Map<String, Integer> collection = new LinkedHashMap<>();
    private int packsOpened = 0;
    private int packsSincePityRarity = 0;   // the pity counter
    private int pityTriggers = 0;
    private int longestDrought = 0;         // most packs in a row without the pity rarity

    /**
     * Create a loot box "machine" with its own state, so you can run several
     * side by side with different settings and compare them.
     */
    public LootBox(List<Card> catalog, Settings settings, DoubleSupplier rng) {
        this.settings = settings;
        this.rng = rng;

        // Build an index once: rarity -> cards in that rarity.
        // Stage 2 of every roll then becomes a quick lookup.
        for (Rarity r : Rarity.values()) {
            pools.put(r, new ArrayList<>());
        }
        for (Card card : catalog) {
            pools.get(card.rarity()).add(card);
        }
        this.catalogSize = catalog.size();
    }

    /**
     * Stage 2 of a roll: pick one card from a tier. Every card in a tier is
     * equally likely.
     */
    Card pickCardFromTier(Rarity rarity) {
        List<Card> pool = pools.get(rarity);
        if (pool.isEmpty()) {
            throw new IllegalStateException("Rolled " + rarity + " but the catalog has no " + rarity + " cards");
        }
        // Again exactly ONE random number, scaled to the pool size.
        // (int) truncates toward zero, so this gives 0 .. size-1.
        int index = (int) (rng.getAsDouble() * pool.size());
        return pool.get(index);
    }

    /** Which table a slot uses, and why. */
    record SlotPlan(Map<Rarity, Integer> weights, SlotType type) {
    }

    /**
     * Decide which drop table a slot uses.
     *
     * @param slot              1-based slot number
     * @param packHasPityRarity true if an earlier slot in this pack already gave the pity rarity
     */
    SlotPlan weightsForSlot(int slot, boolean packHasPityRarity) {
        boolean isLastSlot = (slot == settings.cardsPerPack);

        if (isLastSlot) {
            // Pity first: it is the strongest guarantee.
            // Allow pityThreshold dry packs in a row; the NEXT pack is forced.
            // With a threshold of 10: packs 1-10 can all miss, pack 11 can't.
            if (settings.pityEnabled
                    && !packHasPityRarity
                    && packsSincePityRarity >= settings.pityThreshold) {
                return new SlotPlan(Map.of(settings.pityRarity, 1), SlotType.PITY);
            }
            if (settings.guaranteedSlotEnabled) {
                return new SlotPlan(settings.guaranteedWeights, SlotType.GUARANTEED);
            }
        }
        return new SlotPlan(settings.weights, SlotType.NORMAL);
    }

    /** Open one pack. Every card costs exactly two random numbers: tier, then card. */
    public Pack openPack() {
        List<Pull> pulls = new ArrayList<>();
        boolean packHasPityRarity = false;
        boolean pityTriggered = false;

        for (int slot = 1; slot <= settings.cardsPerPack; slot++) {
            SlotPlan plan = weightsForSlot(slot, packHasPityRarity);
            if (plan.type() == SlotType.PITY) {
                pityTriggered = true;
            }

            Pick pick = weightedPick(plan.weights(), rng);   // stage 1: which tier?
            Card card = pickCardFromTier(pick.rarity());     // stage 2: which card?

            // Bookkeeping: collection and the "NEW!" flag.
            boolean isNew = !collection.containsKey(card.name());
            collection.merge(card.name(), 1, Integer::sum);  // add 1, or start at 1

            if (pick.rarity() == settings.pityRarity) {
                packHasPityRarity = true;
            }
            pulls.add(new Pull(card, pick.roll(), plan.type(), isNew));
        }

        // Update the pity counter AFTER the whole pack is open.
        packsOpened++;
        if (packHasPityRarity) {
            packsSincePityRarity = 0;
        } else {
            packsSincePityRarity++;
            longestDrought = Math.max(longestDrought, packsSincePityRarity);
        }
        if (pityTriggered) {
            pityTriggers++;
        }
        return new Pack(Collections.unmodifiableList(pulls), pityTriggered, packsOpened);
    }

    // =====================================================================
    // Read-only getters for the front ends
    // =====================================================================

    public Settings getSettings() {
        return settings;
    }

    public int getPacksOpened() {
        return packsOpened;
    }

    public int getPacksSincePityRarity() {
        return packsSincePityRarity;
    }

    public int getPityTriggers() {
        return pityTriggers;
    }

    public int getLongestDrought() {
        return longestDrought;
    }

    /** Copies owned of each card. Unmodifiable: front ends can look but not touch. */
    public Map<String, Integer> getCollection() {
        return Collections.unmodifiableMap(collection);
    }

    /** How many different cards the player has. */
    public int getOwnedCount() {
        return collection.size();
    }

    public int getCatalogSize() {
        return catalogSize;
    }
}
