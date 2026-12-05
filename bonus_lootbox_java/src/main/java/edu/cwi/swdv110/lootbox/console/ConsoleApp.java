package edu.cwi.swdv110.lootbox.console;

import edu.cwi.swdv110.lootbox.engine.Cards;
import edu.cwi.swdv110.lootbox.engine.LootBox;
import edu.cwi.swdv110.lootbox.engine.Pack;
import edu.cwi.swdv110.lootbox.engine.Pull;
import edu.cwi.swdv110.lootbox.engine.Rarity;
import edu.cwi.swdv110.lootbox.engine.Settings;
import edu.cwi.swdv110.lootbox.engine.Simulation;
import edu.cwi.swdv110.lootbox.engine.SlotType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

/**
 * Critter Cards in the terminal. No JavaFX needed.
 *
 * This class is ONLY presentation: it reads input and prints. Every rule of
 * the loot box lives in the engine package.
 *
 * <pre>
 *   (no arguments)              interactive menu
 *   open [preset] [n]           open n packs (default 1)
 *   simulate [preset] [n]       open n packs silently, print statistics (default 10000)
 *   compare [cards]             same seed, every preset, side by side (default 10)
 * </pre>
 * Run from the project folder after {@code mvn compile}:
 * <pre>  java -cp target/classes edu.cwi.swdv110.lootbox.console.ConsoleApp compare</pre>
 */
public class ConsoleApp {

    private final Settings settings = new Settings();
    private LootBox box;
    private final Scanner in = new Scanner(System.in);

    public static void main(String[] args) {
        new ConsoleApp().run(args);
    }

    private void run(String[] args) {
        if (args.length == 0) {
            menu();
            return;
        }
        String command = args[0].toLowerCase();
        try {
            switch (command) {
                case "open" -> {
                    if (args.length > 1) settings.applyPreset(args[1]);
                    int n = args.length > 2 ? Integer.parseInt(args[2]) : 1;
                    freshBox();
                    for (int i = 0; i < n; i++) printPack(box.openPack());
                }
                case "simulate" -> {
                    if (args.length > 1) settings.applyPreset(args[1]);
                    simulate(args.length > 2 ? Integer.parseInt(args[2]) : 10_000);
                }
                case "compare" -> compare(args.length > 1 ? Integer.parseInt(args[1]) : 10);
                default -> usage();
            }
        } catch (IllegalArgumentException e) {   // also catches NumberFormatException
            System.out.println(e.getMessage());
            usage();
        }
    }

    private static void usage() {
        System.out.println("Usage: ConsoleApp [open [preset] [n] | simulate [preset] [n] | compare [cards]]");
        System.out.println("Presets: " + String.join(", ", Settings.PRESETS.keySet()));
    }

    /** Settings changed, so start a new session from the seed. */
    private void freshBox() {
        box = new LootBox(Cards.CATALOG, settings.copy(), LootBox.seededRng(settings.seed));
    }

    // ---------------------------------------------------------------------
    // Printing helpers
    // ---------------------------------------------------------------------

    /** A text bar: 1 # per 2%. */
    private static String bar(double percent) {
        return "#".repeat((int) Math.round(percent / 2));
    }

    private static String onOff(boolean b) {
        return b ? "ON" : "OFF";
    }

    private void printOdds() {
        System.out.printf("%nDrop odds (preset '%s', seed %d)%n", settings.presetName, settings.seed);
        System.out.println("  Rarity      Weight   Chance");
        Map<Rarity, Double> odds = LootBox.odds(settings.weights);
        for (Rarity r : Rarity.values()) {
            System.out.printf("  %-10s %7d  %6.2f%%  %s%n", r, settings.weights.get(r), odds.get(r), bar(odds.get(r)));
        }
        System.out.printf("  Total      %7d%n", LootBox.totalWeight(settings.weights));
        if (settings.guaranteedSlotEnabled) {
            Map<Rarity, Double> g = LootBox.odds(settings.guaranteedWeights);
            System.out.printf("  Last card: Rare %.0f%%, Epic %.0f%%, Legendary %.0f%%%n",
                    g.get(Rarity.RARE), g.get(Rarity.EPIC), g.get(Rarity.LEGENDARY));
        }
        System.out.printf("  Guaranteed slot: %s   Pity timer: %s (after %d dry packs)%n",
                onOff(settings.guaranteedSlotEnabled), onOff(settings.pityEnabled), settings.pityThreshold);
    }

    private void printPack(Pack pack) {
        System.out.printf("%n=== Pack #%d ===%s%n", pack.packNumber(),
                pack.pityTriggered() ? "   ** PITY TIMER! **" : "");
        int slot = 1;
        for (Pull p : pack.pulls()) {
            String tag = switch (p.slotType()) {
                case GUARANTEED -> "  (guaranteed slot)";
                case PITY -> "  (pity)";
                default -> "";
            };
            System.out.printf("  %d. %-10s %-9s %-9s HP %3d  roll %.3f%s%s%n", slot++,
                    p.card().rarity(), p.card().name(), p.card().element(), p.card().hp(),
                    p.roll(), p.isNew() ? "  NEW!" : "", tag);
        }
        System.out.printf("  Collection %d/%d   packs without a %s: %d%n", box.getOwnedCount(),
                box.getCatalogSize(), settings.pityRarity, box.getPacksSincePityRarity());
    }

    private void simulate(int packs) {
        Simulation.Result r = Simulation.run(settings.copy(), packs);
        Map<Rarity, Double> odds = LootBox.odds(settings.weights);
        System.out.printf("%nSimulated %d packs (%d normal-slot cards) with preset '%s', seed %d%n",
                packs, r.normalCards(), settings.presetName, settings.seed);
        System.out.println("  Rarity      Expected   Observed");
        for (Rarity rarity : Rarity.values()) {
            System.out.printf("  %-10s  %7.2f%%   %7.2f%%%n", rarity, odds.get(rarity), r.observedPercent(rarity));
        }
        System.out.println("  (Guaranteed/pity slots use other tables, so they're left out above.)");
        System.out.printf("  A %s every %.1f packs on average%n", settings.pityRarity, r.averageGap());
        System.out.printf("  Longest drought (packs in a row without one): %d%n", r.longestDrought());
        System.out.printf("  Pity timer: %s, fired %d times%n", onOff(settings.pityEnabled), r.pityTriggers());
    }

    /**
     * Every preset starts from the same seed, so row N uses the SAME roll in
     * every column. Only the slice boundaries differ.
     */
    private void compare(int cards) {
        List<String> names = new ArrayList<>(Settings.PRESETS.keySet());
        List<List<Pull>> columns = new ArrayList<>();
        for (String name : names) {
            Settings s = settings.copy();
            s.applyPreset(name);
            columns.add(Simulation.firstPulls(s, cards));
        }

        System.out.printf("%nSame seed (%d), different weights%n", settings.seed);
        StringBuilder header = new StringBuilder("  Card  Roll ");
        for (String n : names) header.append(String.format("  %-10s", n));
        System.out.println(header);
        System.out.println("  " + "-".repeat(header.length() - 2));
        for (int i = 0; i < cards; i++) {
            StringBuilder row = new StringBuilder(String.format("  %4d  %.3f", i + 1, columns.get(0).get(i).roll()));
            for (List<Pull> col : columns) row.append(String.format("  %-10s", col.get(i).card().rarity()));
            SlotType type = columns.get(0).get(i).slotType();
            if (type != SlotType.NORMAL) row.append("  <- ").append(type.name().toLowerCase()).append(" slot");
            System.out.println(row);
        }
    }

    // ---------------------------------------------------------------------
    // Interactive menu
    // ---------------------------------------------------------------------

    private void menu() {
        freshBox();
        System.out.println("Critter Cards: a loot box pattern demo");
        while (true) {
            System.out.printf("%n[preset: %s | seed %d | guaranteed %s | pity %s]%n", settings.presetName,
                    settings.seed, onOff(settings.guaranteedSlotEnabled), onOff(settings.pityEnabled));
            System.out.println("  1) Open a pack          5) Edit one weight");
            System.out.println("  2) Show odds            6) Change seed");
            System.out.println("  3) Simulate packs       7) Toggle guaranteed slot");
            System.out.println("  4) Choose preset        8) Toggle pity timer");
            System.out.println("  9) Compare presets      0) Quit");
            String choice = prompt("> ");
            if (choice == null) return;               // end of input (Ctrl+D)
            try {
                switch (choice) {
                    case "1" -> printPack(box.openPack());
                    case "2" -> printOdds();
                    case "3" -> simulate(Integer.parseInt(promptOr("How many packs? [10000] ", "10000")));
                    case "4" -> {
                        settings.applyPreset(promptOr("Preset " + Settings.PRESETS.keySet() + ": ", "standard"));
                        freshBox();
                        printOdds();
                    }
                    case "5" -> {
                        Rarity r = Rarity.fromLabel(promptOr("Which rarity? ", ""));
                        settings.setWeight(r, Integer.parseInt(promptOr("New weight for " + r + ": ", "0")));
                        freshBox();
                        printOdds();
                    }
                    case "6" -> {
                        settings.seed = Long.parseLong(promptOr("Seed: ", "42"));
                        freshBox();
                    }
                    case "7" -> {
                        settings.guaranteedSlotEnabled = !settings.guaranteedSlotEnabled;
                        freshBox();
                    }
                    case "8" -> {
                        settings.pityEnabled = !settings.pityEnabled;
                        freshBox();
                    }
                    case "9" -> compare(10);
                    case "0", "q" -> {
                        return;
                    }
                    default -> System.out.println("Pick 0-9.");
                }
            } catch (IllegalArgumentException e) {
                System.out.println("Oops: " + e.getMessage());
            }
        }
    }

    private String prompt(String text) {
        System.out.print(text);
        return in.hasNextLine() ? in.nextLine().trim() : null;
    }

    private String promptOr(String text, String fallback) {
        String s = prompt(text);
        return (s == null || s.isEmpty()) ? fallback : s;
    }
}
