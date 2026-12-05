package edu.cwi.swdv110.lootbox.engine;

/**
 * The five rarity tiers, lowest to highest.
 *
 * <h2>Why an enum?</h2>
 * The order of the tiers matters. The weighted pick lays the tiers out on a
 * number line in this order and walks them from left to right. If the order
 * ever changed, the same random number would land on a different tier.
 *
 * <ul>
 *   <li>{@code Rarity.values()} always returns the constants in the order they
 *       are declared below, on every run and every JVM.</li>
 *   <li>An {@link java.util.EnumMap} keyed by {@code Rarity} also iterates in
 *       that declared order.</li>
 *   <li>A plain {@link java.util.HashMap} makes <b>no</b> promise about order.
 *       That's the same trap as Lua's {@code pairs()}, and why the engine never
 *       walks a HashMap when picking.</li>
 * </ul>
 *
 * The enum holds no colors or drawing code. How a rarity <i>looks</i> is the
 * GUI's job (see {@code gui.Palette}).
 */
public enum Rarity {
    COMMON("Common"),
    UNCOMMON("Uncommon"),
    RARE("Rare"),
    EPIC("Epic"),
    LEGENDARY("Legendary");

    private final String label;

    Rarity(String label) {
        this.label = label;
    }

    /** The name to show players, e.g. "Legendary". */
    public String label() {
        return label;
    }

    /** Lets you type "rare" or "Legendary" in the console. */
    public static Rarity fromLabel(String text) {
        for (Rarity r : values()) {
            if (r.label.equalsIgnoreCase(text.trim())) {
                return r;
            }
        }
        throw new IllegalArgumentException("Unknown rarity: " + text);
    }

    @Override
    public String toString() {
        return label;
    }
}
