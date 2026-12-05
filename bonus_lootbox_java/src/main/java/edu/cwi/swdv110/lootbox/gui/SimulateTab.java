package edu.cwi.swdv110.lootbox.gui;

import edu.cwi.swdv110.lootbox.engine.LootBox;
import edu.cwi.swdv110.lootbox.engine.Rarity;
import edu.cwi.swdv110.lootbox.engine.Settings;
import edu.cwi.swdv110.lootbox.engine.Simulation;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.Map;

/**
 * Tab 2: open thousands of packs at once.
 *
 * <ul>
 *   <li>Left chart: expected vs. observed odds. With 100,000 packs the bars
 *       nearly match (the Law of Large Numbers).</li>
 *   <li>Right chart: a histogram of "packs between Legendaries". With the pity
 *       timer on, nothing goes past the threshold, and the threshold bar
 *       (red) gets a spike: those are the players the pity timer rescued.</li>
 * </ul>
 */
public class SimulateTab extends Tab {

    /** Gaps longer than this share one "40+" bar. */
    private static final int MAX_BIN = 40;

    private final Session session;
    private final Label summary = new Label();
    private final BarChart<String, Number> oddsChart;
    private final BarChart<String, Number> gapChart;

    public SimulateTab(Session session) {
        super("Simulate");
        this.session = session;

        HBox buttons = new HBox(10);
        buttons.setAlignment(Pos.CENTER_LEFT);
        for (int n : new int[]{1_000, 10_000, 100_000}) {
            Button b = new Button(String.format("Open %,d packs", n));
            b.setOnAction(e -> run(n));
            buttons.getChildren().add(b);
        }

        oddsChart = new BarChart<>(new CategoryAxis(), percentAxis());
        oddsChart.setTitle("Expected (gray) vs. observed (color), normal slots");
        oddsChart.setAnimated(false);
        oddsChart.setLegendVisible(false);
        oddsChart.setCategoryGap(18);
        oddsChart.setBarGap(2);

        CategoryAxis gapAxis = new CategoryAxis();
        gapAxis.setLabel("Packs it took to get the next Legendary");
        NumberAxis countAxis = new NumberAxis();
        countAxis.setLabel("How often");
        gapChart = new BarChart<>(gapAxis, countAxis);
        gapChart.setTitle("Packs between Legendaries (last bar = 40 or more)");
        gapChart.setAnimated(false);
        gapChart.setLegendVisible(false);
        gapChart.setCategoryGap(2);
        gapChart.setBarGap(0);

        HBox charts = new HBox(10, oddsChart, gapChart);
        HBox.setHgrow(oddsChart, Priority.ALWAYS);
        HBox.setHgrow(gapChart, Priority.ALWAYS);
        oddsChart.setPrefWidth(380);
        gapChart.setPrefWidth(560);
        VBox.setVgrow(charts, Priority.ALWAYS);

        summary.getStyleClass().add("summary");
        summary.setWrapText(true);
        Label tip = new Label("Try it: pick the \"stingy\" preset, simulate with the pity timer ON, "
                + "then turn it OFF and simulate again. Watch the longest drought.");
        tip.setWrapText(true);
        tip.getStyleClass().add("callout");

        VBox root = new VBox(12, buttons, summary, charts, tip);
        root.setPadding(new Insets(14));
        setContent(root);

        session.onReset(this::clear);
        clear();
    }

    private static NumberAxis percentAxis() {
        NumberAxis a = new NumberAxis();
        a.setLabel("% of cards");
        return a;
    }

    private void clear() {
        oddsChart.getData().clear();
        gapChart.getData().clear();
        summary.setText("Settings: preset '" + session.getSettings().presetName + "', seed "
                + session.getSettings().seed + ". Pick how many packs to open.");
    }

    private void run(int packs) {
        Settings s = session.getSettings().copy();
        Simulation.Result r;
        try {
            r = Simulation.run(s, packs);
        } catch (RuntimeException ex) {
            summary.setText(ex.getMessage());
            return;
        }

        // ---- Expected vs observed --------------------------------------
        Map<Rarity, Double> odds = LootBox.odds(s.weights);
        XYChart.Series<String, Number> expected = new XYChart.Series<>();
        XYChart.Series<String, Number> observed = new XYChart.Series<>();
        for (Rarity rarity : Rarity.values()) {
            expected.getData().add(new XYChart.Data<>(rarity.label(), odds.get(rarity)));
            observed.getData().add(new XYChart.Data<>(rarity.label(), r.observedPercent(rarity)));
        }
        oddsChart.getData().setAll(expected, observed);
        // The chart creates a Node for each bar when the data is added; now we can color them.
        for (XYChart.Data<String, Number> d : expected.getData()) {
            color(d.getNode(), "#C9D1D4");
        }
        for (XYChart.Data<String, Number> d : observed.getData()) {
            color(d.getNode(), Palette.rarityCss(Rarity.fromLabel(d.getXValue())));
        }

        // ---- Histogram of gaps -----------------------------------------
        int[] bins = new int[MAX_BIN + 1];       // index 1..40 (40 = "40+")
        for (int gap : r.gaps()) {
            bins[Math.min(gap, MAX_BIN)]++;
        }
        XYChart.Series<String, Number> hist = new XYChart.Series<>();
        for (int i = 1; i <= MAX_BIN; i++) {
            hist.getData().add(new XYChart.Data<>(i == MAX_BIN ? MAX_BIN + "+" : String.valueOf(i), bins[i]));
        }
        gapChart.getData().setAll(hist);
        for (int i = 0; i < hist.getData().size(); i++) {
            boolean pityBar = s.pityEnabled && i + 1 == Math.min(s.pityThreshold + 1, MAX_BIN);   // the forced pack
            color(hist.getData().get(i).getNode(), pityBar ? "#D64545" : Palette.css(Palette.CWI_TEAL_LIGHT));
        }

        // ---- Summary ---------------------------------------------------
        double perPack = r.gaps().size() * 100.0 / packs;
        summary.setText(String.format(
                "%,d packs with '%s'. A Legendary every %.1f packs on average (%.1f%% of packs had one). "
                        + "Longest drought: %d packs. Pity timer %s%s.",
                packs, s.presetName, r.averageGap(), perPack, r.longestDrought(),
                s.pityEnabled ? "ON (red bar = pack " + (s.pityThreshold + 1) + ", the forced one)" : "OFF",
                s.pityEnabled ? String.format(", fired %,d times", r.pityTriggers()) : ""));
    }

    private static void color(Node bar, String css) {
        if (bar != null) {
            bar.setStyle("-fx-bar-fill: " + css + ";");
        }
    }
}
