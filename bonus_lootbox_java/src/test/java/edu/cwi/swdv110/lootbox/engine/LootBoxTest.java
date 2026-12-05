package edu.cwi.swdv110.lootbox.engine;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.function.DoubleSupplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the loot box engine.
 *
 * Most of these use a FAKE random number generator, e.g. {@code () -> 0.995}.
 * That's the payoff of dependency injection: because LootBox takes its rng as
 * a parameter, a test can decide exactly which numbers come out and know
 * exactly which cards should drop. No luck involved.
 */
class LootBoxTest {

    private static final Map<Rarity, Integer> STANDARD = Settings.PRESETS.get("standard");

    /** An rng that always returns the same number. */
    private static DoubleSupplier always(double value) {
        return () -> value;
    }

    // ---------------------------------------------------------------------
    // weightedPick: the number line
    // ---------------------------------------------------------------------

    @Test
    @DisplayName("A roll at the very start of the line is Common")
    void rollZeroIsCommon() {
        assertEquals(Rarity.COMMON, LootBox.weightedPick(STANDARD, always(0.0)).rarity());
    }

    @Test
    @DisplayName("A roll in the top 1% is Legendary")
    void highRollIsLegendary() {
        assertEquals(Rarity.LEGENDARY, LootBox.weightedPick(STANDARD, always(0.995)).rarity());
    }

    @Test
    @DisplayName("Rolls land in the slice they fall inside (60 | 25 | 10 | 4 | 1)")
    void slicesHaveTheRightBoundaries() {
        assertEquals(Rarity.COMMON, LootBox.weightedPick(STANDARD, always(0.59)).rarity());
        assertEquals(Rarity.UNCOMMON, LootBox.weightedPick(STANDARD, always(0.61)).rarity());
        assertEquals(Rarity.UNCOMMON, LootBox.weightedPick(STANDARD, always(0.84)).rarity());
        assertEquals(Rarity.RARE, LootBox.weightedPick(STANDARD, always(0.86)).rarity());
        assertEquals(Rarity.EPIC, LootBox.weightedPick(STANDARD, always(0.96)).rarity());
    }

    @Test
    @DisplayName("Weights are relative: {3,1} and {300,100} pick the same way")
    void weightsAreRelative() {
        Map<Rarity, Integer> small = Settings.table(3, 1, 0, 0, 0);
        Map<Rarity, Integer> big = Settings.table(300, 100, 0, 0, 0);
        for (double roll = 0; roll < 1; roll += 0.01) {
            assertEquals(LootBox.weightedPick(small, always(roll)).rarity(),
                    LootBox.weightedPick(big, always(roll)).rarity(), "roll " + roll);
        }
    }

    @Test
    @DisplayName("A tier with weight 0 can never be picked")
    void zeroWeightIsSkipped() {
        Map<Rarity, Integer> noCommon = Settings.table(0, 0, 1, 0, 0);
        assertEquals(Rarity.RARE, LootBox.weightedPick(noCommon, always(0.0)).rarity());
        assertEquals(Rarity.RARE, LootBox.weightedPick(noCommon, always(0.999)).rarity());
    }

    @Test
    @DisplayName("All weights 0 is an error, not a silent wrong answer")
    void allZeroThrows() {
        Map<Rarity, Integer> empty = Settings.table(0, 0, 0, 0, 0);
        assertThrows(IllegalArgumentException.class, () -> LootBox.weightedPick(empty, always(0.5)));
    }

    @Test
    @DisplayName("odds() turns weights into percentages that add up to 100")
    void oddsArePercentages() {
        Map<Rarity, Double> odds = LootBox.odds(Settings.PRESETS.get("stingy"));
        assertEquals(90.0, odds.get(Rarity.COMMON), 1e-9);
        assertEquals(0.1, odds.get(Rarity.LEGENDARY), 1e-9);
        assertEquals(100.0, odds.values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
    }

    // ---------------------------------------------------------------------
    // Opening packs: two-stage rolls and the rules
    // ---------------------------------------------------------------------

    @Test
    @DisplayName("Two-stage roll: 0.995 picks Legendary, then the 2nd Legendary (Nocturnyx)")
    void twoStageRoll() {
        LootBox box = new LootBox(Cards.CATALOG, new Settings(), always(0.995));
        Pull first = box.openPack().pulls().get(0);
        assertEquals("Nocturnyx", first.card().name());
        assertEquals(SlotType.NORMAL, first.slotType());
        assertTrue(first.isNew());
    }

    @Test
    @DisplayName("The guaranteed last slot is never Common, even on a roll of 0")
    void guaranteedSlotIsRarePlus() {
        LootBox box = new LootBox(Cards.CATALOG, new Settings(), always(0.0));
        List<Pull> pulls = box.openPack().pulls();
        assertEquals(Rarity.COMMON, pulls.get(0).card().rarity());
        Pull last = pulls.get(pulls.size() - 1);
        assertEquals(SlotType.GUARANTEED, last.slotType());
        assertEquals(Rarity.RARE, last.card().rarity());
    }

    @Test
    @DisplayName("After N dry packs, the pity timer forces a Legendary in pack N + 1, then resets")
    void pityTimerFires() {
        Settings s = new Settings();
        s.pityThreshold = 3;
        LootBox box = new LootBox(Cards.CATALOG, s, always(0.0));   // worst luck possible

        assertFalse(box.openPack().pityTriggered());   // dry pack 1
        assertFalse(box.openPack().pityTriggered());   // dry pack 2
        assertFalse(box.openPack().pityTriggered());   // dry pack 3: still allowed
        Pack fourth = box.openPack();                  // pack 4 can't be dry
        assertTrue(fourth.pityTriggered());
        Pull last = fourth.pulls().get(fourth.pulls().size() - 1);
        assertEquals(SlotType.PITY, last.slotType());
        assertEquals(Rarity.LEGENDARY, last.card().rarity());
        assertEquals(0, box.getPacksSincePityRarity());  // counter reset
        assertEquals(1, box.getPityTriggers());
    }

    @Test
    @DisplayName("With the pity timer off, a drought can go on forever")
    void noPityMeansNoCap() {
        Settings s = new Settings();
        s.pityEnabled = false;
        LootBox box = new LootBox(Cards.CATALOG, s, always(0.0));
        for (int i = 0; i < 50; i++) {
            box.openPack();
        }
        assertEquals(50, box.getLongestDrought());
        assertEquals(0, box.getPityTriggers());
    }

    @Test
    @DisplayName("The collection counts copies, and only the first copy is NEW")
    void collectionCountsCopies() {
        Settings s = new Settings();
        s.guaranteedSlotEnabled = false;
        s.pityEnabled = false;
        LootBox box = new LootBox(Cards.CATALOG, s, always(0.0));   // always Puddlepup
        List<Pull> pulls = box.openPack().pulls();
        assertTrue(pulls.get(0).isNew());
        assertFalse(pulls.get(1).isNew());
        assertEquals(5, box.getCollection().get("Puddlepup"));
        assertEquals(1, box.getOwnedCount());
    }

    // ---------------------------------------------------------------------
    // Seeds and big numbers
    // ---------------------------------------------------------------------

    @Test
    @DisplayName("Same seed + same settings = the same packs")
    void sameSeedSamePacks() {
        assertEquals(Simulation.firstPulls(new Settings(), 50), Simulation.firstPulls(new Settings(), 50));
    }

    @Test
    @DisplayName("Same seed + different weights = the same rolls in every preset")
    void sameSeedSameRolls() {
        Settings stingy = new Settings();
        stingy.applyPreset("stingy");
        List<Pull> a = Simulation.firstPulls(new Settings(), 20);
        List<Pull> b = Simulation.firstPulls(stingy, 20);
        for (int i = 0; i < 20; i++) {
            assertEquals(a.get(i).roll(), b.get(i).roll(), 0.0, "card " + (i + 1));
        }
    }

    @Test
    @DisplayName("Law of Large Numbers: 100,000 packs land close to the odds")
    void bigSimulationMatchesOdds() {
        Simulation.Result r = Simulation.run(new Settings(), 100_000);
        Map<Rarity, Double> odds = LootBox.odds(STANDARD);
        for (Rarity rarity : Rarity.values()) {
            assertEquals(odds.get(rarity), r.observedPercent(rarity), 0.5, rarity.label());
        }
    }

    @Test
    @DisplayName("The pity timer caps the longest drought")
    void pityCapsDrought() {
        Settings s = new Settings();
        s.applyPreset("stingy");
        Simulation.Result on = Simulation.run(s, 20_000);
        s.pityEnabled = false;
        Simulation.Result off = Simulation.run(s, 20_000);
        assertTrue(on.longestDrought() <= s.pityThreshold);
        assertTrue(off.longestDrought() > on.longestDrought());
    }
}
