package edu.cwi.swdv110.lootbox.engine;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * THE DROP TABLES AND RULES: the playground for students.
 *
 * Part 2 (drop tables) and part 4 (rules) of the loot box pattern. Change the
 * numbers here and the same engine produces a completely different game
 * economy. No engine code has to change.
 *
 * <h2>Weights are relative</h2>
 * The chance of a tier is {@code weight / total weight}. The weights do NOT
 * have to add up to 100: {Common=3, Rare=1} and {Common=300, Rare=100} both
 * give 75% / 25%.
 *
 * <h2>Why EnumMap?</h2>
 * {@link EnumMap} is a Map built for enum keys. It is fast, and it iterates in
 * the enum's declared order (Common first, Legendary last), so the number line
 * is always laid out the same way.
 *
 * This class is mutable so the GUI's sidebar can edit it. The GUI always
 * gives a new {@link LootBox} its own {@link #copy()}, so changing a setting
 * never alters a session that's already running.
 */
public class Settings {

    // ---------------------------------------------------------------------
    // Presets: four ready-made drop tables to compare.
    // LinkedHashMap keeps the insertion order, so menus list them as written.
    // ---------------------------------------------------------------------
    public static final Map<String, Map<Rarity, Integer>> PRESETS;

    static {
        Map<String, Map<Rarity, Integer>> p = new LinkedHashMap<>();
        //                    Common Uncommon Rare Epic Legendary
        p.put("standard", table(60, 25, 10, 4, 1));    // typical: 1% Legendary
        p.put("stingy",   table(900, 80, 15, 4, 1));   // 0.1% Legendary: long droughts
        p.put("generous", table(30, 30, 20, 12, 8));   // event / "welcome back" odds
        p.put("equal",    table(1, 1, 1, 1, 1));       // every tier 20%: no rarity at all
        PRESETS = Collections.unmodifiableMap(p);
    }

    /** Builds an EnumMap in Common → Legendary order. */
    public static EnumMap<Rarity, Integer> table(int common, int uncommon, int rare, int epic, int legendary) {
        EnumMap<Rarity, Integer> m = new EnumMap<>(Rarity.class);
        m.put(Rarity.COMMON, common);
        m.put(Rarity.UNCOMMON, uncommon);
        m.put(Rarity.RARE, rare);
        m.put(Rarity.EPIC, epic);
        m.put(Rarity.LEGENDARY, legendary);
        return m;
    }

    // ---------------------------------------------------------------------
    // The settings themselves (with their default values)
    // ---------------------------------------------------------------------

    /** Same seed → same packs, every run. Change it to get a new sequence. */
    public long seed = 42;

    public int cardsPerPack = 5;

    /** Name of the preset the weights came from, or "custom" once edited. */
    public String presetName = "standard";

    /** The normal drop table, used by every slot except (sometimes) the last one. */
    public EnumMap<Rarity, Integer> weights = new EnumMap<>(PRESETS.get("standard"));

    /**
     * Guaranteed slot: the LAST card of every pack uses this table instead.
     * It has no Common or Uncommon, which is how "at least one Rare per pack!" works.
     */
    public boolean guaranteedSlotEnabled = true;
    public EnumMap<Rarity, Integer> guaranteedWeights = table(0, 0, 75, 20, 5);

    /**
     * Pity timer (bad-luck protection): after {@code pityThreshold} packs in a
     * row without a {@code pityRarity} card, the NEXT pack's last slot is forced
     * to be one. With the default of 10, pack 11 is guaranteed a Legendary.
     */
    public boolean pityEnabled = true;
    public int pityThreshold = 10;
    public Rarity pityRarity = Rarity.LEGENDARY;

    // ---------------------------------------------------------------------

    /** Switch the normal weights to a named preset. */
    public void applyPreset(String name) {
        Map<Rarity, Integer> preset = PRESETS.get(name);
        if (preset == null) {
            throw new IllegalArgumentException("Unknown preset '" + name + "'. Try one of " + PRESETS.keySet());
        }
        weights = new EnumMap<>(preset);
        presetName = name;
    }

    /** Change one weight. The weights no longer match a preset, so they become "custom". */
    public void setWeight(Rarity rarity, int weight) {
        weights.put(rarity, Math.max(0, weight));
        presetName = matchingPreset();
    }

    /** Returns the preset these weights match, or "custom". */
    public String matchingPreset() {
        for (Map.Entry<String, Map<Rarity, Integer>> e : PRESETS.entrySet()) {
            if (e.getValue().equals(weights)) {
                return e.getKey();
            }
        }
        return "custom";
    }

    /**
     * A deep copy. The maps are copied too; otherwise the copy and the
     * original would share (and both see changes to) the same map objects.
     */
    public Settings copy() {
        Settings s = new Settings();
        s.seed = seed;
        s.cardsPerPack = cardsPerPack;
        s.presetName = presetName;
        s.weights = new EnumMap<>(weights);
        s.guaranteedSlotEnabled = guaranteedSlotEnabled;
        s.guaranteedWeights = new EnumMap<>(guaranteedWeights);
        s.pityEnabled = pityEnabled;
        s.pityThreshold = pityThreshold;
        s.pityRarity = pityRarity;
        return s;
    }
}
