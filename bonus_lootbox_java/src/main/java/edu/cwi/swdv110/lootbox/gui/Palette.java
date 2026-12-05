package edu.cwi.swdv110.lootbox.gui;

import edu.cwi.swdv110.lootbox.engine.Rarity;
import javafx.scene.paint.Color;

/**
 * Colors for the GUI. They live here, not in the engine, because how a
 * rarity LOOKS is presentation. The console app shows rarities with no colors at all.
 */
public final class Palette {

    private Palette() {
    }

    public static final Color CWI_TEAL = Color.web("#004853");
    public static final Color CWI_TEAL_LIGHT = Color.web("#00707F");
    public static final Color CWI_GOLD = Color.web("#F2A900");

    public static Color rarity(Rarity r) {
        return switch (r) {
            case COMMON -> Color.web("#8E9AA0");
            case UNCOMMON -> Color.web("#3FA34D");
            case RARE -> Color.web("#2F80ED");
            case EPIC -> Color.web("#9B51E0");
            case LEGENDARY -> Color.web("#F2A900");
        };
    }

    /** CSS form of a color, e.g. "#2f80ed", for setStyle(...). */
    public static String css(Color c) {
        return String.format("#%02x%02x%02x",
                (int) Math.round(c.getRed() * 255),
                (int) Math.round(c.getGreen() * 255),
                (int) Math.round(c.getBlue() * 255));
    }

    public static String rarityCss(Rarity r) {
        return css(rarity(r));
    }

    public static Color element(String element) {
        return switch (element) {
            case "Water" -> Color.web("#3A86FF");
            case "Grass" -> Color.web("#5CB85C");
            case "Electric" -> Color.web("#F7C948");
            case "Rock" -> Color.web("#9C7A5B");
            case "Air" -> Color.web("#9ED8F0");
            case "Fire" -> Color.web("#FF7043");
            case "Light" -> Color.web("#FFE680");
            case "Shadow" -> Color.web("#6A4C9C");
            default -> Color.GRAY;
        };
    }
}
