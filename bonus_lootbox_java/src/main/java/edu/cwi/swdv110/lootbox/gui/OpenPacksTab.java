package edu.cwi.swdv110.lootbox.gui;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import edu.cwi.swdv110.lootbox.engine.Card;
import edu.cwi.swdv110.lootbox.engine.Cards;
import edu.cwi.swdv110.lootbox.engine.LootBox;
import edu.cwi.swdv110.lootbox.engine.Pack;
import edu.cwi.swdv110.lootbox.engine.Rarity;
import edu.cwi.swdv110.lootbox.engine.Settings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Tab;
import javafx.scene.effect.ColorAdjust;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

/**
 * Tab 1: open packs one at a time and watch the cards flip over.
 *
 * Below the cards: this session's results next to the expected odds, the pity
 * meter, and the collection. Everything here is read from the {@link Session};
 * this class never decides what drops.
 */
public class OpenPacksTab extends Tab {

    private final Session session;
    private final List<CardView> cardViews = new ArrayList<>();
    private final HBox table = new HBox(18);
    private final Label status = new Label();
    private final Map<Rarity, Label> expectedLabels = new EnumMap<>(Rarity.class);
    private final Map<Rarity, Label> observedLabels = new EnumMap<>(Rarity.class);
    private final Map<Rarity, Rectangle> observedBars = new EnumMap<>(Rarity.class);
    private final Label sessionCaption = new Label();
    private final ProgressBar pityBar = new ProgressBar(0);
    private final Label pityLabel = new Label();
    private final Label collectionLabel = new Label();
    private final FlowPane collectionPane = new FlowPane(6, 6);
    private final Button openButton = new Button("Open a pack  (Space)");

    public OpenPacksTab(Session session) {
        super("Open Packs");
        this.session = session;

        openButton.getStyleClass().add("big-button");
        openButton.setOnAction(e -> openOne());
        Button openTen = new Button("Open 10 packs");
        openTen.setOnAction(e -> openMany(10));
        status.getStyleClass().add("status");
        HBox controls = new HBox(10, status, openButton, openTen);
        controls.setAlignment(Pos.CENTER_RIGHT);

        table.setAlignment(Pos.CENTER);
        table.setPadding(new Insets(18, 0, 18, 0));
        table.getStyleClass().add("table-felt");

        HBox panels = new HBox(14, sessionPanel(), pityPanel(), collectionPanel());
        HBox.setHgrow(panels.getChildren().get(2), Priority.ALWAYS);

        VBox root = new VBox(12, table, panels, controls);
        root.setPadding(new Insets(14));
        setContent(root);

        session.onReset(this::rebuild);
        rebuild();
    }

    /** The button the Space key presses. */
    public Button getOpenButton() {
        return openButton;
    }

    // ---------------------------------------------------------------------
    // Opening packs
    // ---------------------------------------------------------------------

    private void openOne() {
        Pack pack = tryOpen();
        if (pack == null) return;
        ensureCardViews(pack.pulls().size());
        for (int i = 0; i < pack.pulls().size(); i++) {
            // Each card waits a little longer than the one before it.
            cardViews.get(i).reveal(pack.pulls().get(i), Duration.millis(120 + 260 * i), null);
        }
        showStatus(pack);
        refreshStats();
    }

    private void openMany(int count) {
        Pack last = null;
        int pity = 0;
        for (int i = 0; i < count; i++) {
            Pack p = tryOpen();
            if (p == null) return;
            if (p.pityTriggered()) pity++;
            last = p;
        }
        ensureCardViews(last.pulls().size());
        for (int i = 0; i < last.pulls().size(); i++) {
            cardViews.get(i).showFront(last.pulls().get(i));
        }
        status.setText("Opened " + count + " packs (showing #" + last.packNumber() + ")"
                + (pity > 0 ? "  ·  pity timer fired " + pity + "×" : ""));
        refreshStats();
    }

    /** Opens a pack, or shows the problem (e.g. every weight is 0) and returns null. */
    private Pack tryOpen() {
        try {
            return session.openPack();
        } catch (RuntimeException ex) {
            status.setText(ex.getMessage());
            status.getStyleClass().add("status-error");
            return null;
        }
    }

    private void showStatus(Pack pack) {
        status.getStyleClass().remove("status-error");
        status.setText("Pack #" + pack.packNumber()
                + (pack.pityTriggered() ? "  ·  PITY TIMER: the last card was forced to Legendary" : ""));
    }

    private void ensureCardViews(int n) {
        if (cardViews.size() == n) return;
        cardViews.clear();
        for (int i = 0; i < n; i++) cardViews.add(new CardView());
        table.getChildren().setAll(cardViews);
    }

    /** Settings changed: empty table, fresh stats. */
    private void rebuild() {
        ensureCardViews(session.getSettings().cardsPerPack);
        for (CardView v : cardViews) v.showBack();
        status.getStyleClass().remove("status-error");
        status.setText("New session, seed " + session.getSettings().seed + ". Open a pack!");
        refreshStats();
    }

    // ---------------------------------------------------------------------
    // The three panels under the cards
    // ---------------------------------------------------------------------

    private VBox sessionPanel() {
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(5);
        grid.addRow(0, small("Rarity"), small("Expected"), small("This session"), new Label());
        int row = 1;
        for (Rarity r : Rarity.values()) {
            Label name = new Label(r.label());
            name.setStyle("-fx-text-fill: " + Palette.rarityCss(r) + "; -fx-font-weight: bold;");
            Label exp = new Label();
            Label obs = new Label();
            Rectangle bar = new Rectangle(0, 10, Palette.rarity(r));
            expectedLabels.put(r, exp);
            observedLabels.put(r, obs);
            observedBars.put(r, bar);
            grid.addRow(row++, name, exp, obs, bar);
        }
        sessionCaption.getStyleClass().add("caption");
        sessionCaption.setWrapText(true);
        VBox panel = panel("This session vs. the odds", grid, sessionCaption);
        panel.setPrefWidth(360);
        return panel;
    }

    private VBox pityPanel() {
        pityBar.setPrefWidth(200);
        pityBar.getStyleClass().add("pity-bar");
        pityLabel.setWrapText(true);
        Label note = new Label("Bad-luck protection: after enough dry packs, the last card is forced "
                + "to be a Legendary. This caps the longest losing streak.");
        note.setWrapText(true);
        note.getStyleClass().add("caption");
        VBox panel = panel("Pity meter", pityBar, pityLabel, note);
        panel.setPrefWidth(240);
        return panel;
    }

    private VBox collectionPanel() {
        collectionPane.setPrefWrapLength(400);
        return panel("Collection", collectionLabel, collectionPane);
    }

    private static Label small(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("caption");
        return l;
    }

    private static VBox panel(String title, javafx.scene.Node... children) {
        Label t = new Label(title);
        t.getStyleClass().add("section");
        VBox box = new VBox(8, t);
        box.getChildren().addAll(children);
        box.getStyleClass().add("panel");
        box.setPadding(new Insets(10, 12, 10, 12));
        return box;
    }

    private void refreshStats() {
        Settings s = session.getSettings();
        LootBox box = session.getBox();

        // Session vs expected (normal slots only, so it matches the weights)
        Map<Rarity, Double> odds = LootBox.odds(s.weights);
        int n = session.getNormalCards();
        for (Rarity r : Rarity.values()) {
            double observed = n == 0 ? 0 : session.getNormalCount(r) * 100.0 / n;
            expectedLabels.get(r).setText(String.format("%.1f%%", odds.get(r)));
            observedLabels.get(r).setText(n == 0 ? "-" : String.format("%.1f%% (%d)", observed, session.getNormalCount(r)));
            observedBars.get(r).setWidth(Math.min(90, observed * 0.9));
        }
        sessionCaption.setText(n == 0
                ? "Counts normal slots only (the last slot uses its own table)."
                : n + " normal-slot cards so far. Small samples are streaky; try Simulate for 100,000 packs.");

        // Pity meter
        int dry = box.getPacksSincePityRarity();
        if (s.pityEnabled) {
            pityBar.setProgress(Math.min(1.0, dry / (double) s.pityThreshold));
            pityLabel.setText(dry + " of " + s.pityThreshold + " packs without a Legendary"
                    + (dry >= s.pityThreshold ? "\nNext pack is guaranteed one!" : "")
                    + (box.getPityTriggers() > 0 ? "\nPity has fired " + box.getPityTriggers() + "×" : ""));
        } else {
            pityBar.setProgress(0);
            pityLabel.setText("Pity timer is OFF\n" + dry + " packs without a Legendary"
                    + "\nLongest drought so far: " + box.getLongestDrought());
        }

        // Collection: owned critters in color, the rest as dark silhouettes
        collectionLabel.setText(box.getOwnedCount() + " / " + box.getCatalogSize() + " critters found");
        collectionPane.getChildren().clear();
        for (Card card : Cards.CATALOG) {
            collectionPane.getChildren().add(collectionTile(card, box.getCollection().getOrDefault(card.name(), 0)));
        }
    }

    private StackPane collectionTile(Card card, int copies) {
        Canvas c = new Canvas(54, 50);
        var g = c.getGraphicsContext2D();
        CritterArt.draw(g, card, 27, 28, 28);
        if (copies == 0) {
            c.setEffect(new ColorAdjust(0, -1, -0.85, 0));   // gray it out
            c.setOpacity(0.35);
        }
        Label name = new Label(copies == 0 ? "???" : card.name());
        name.getStyleClass().add("tile-name");
        VBox v = new VBox(0, c, name);
        v.setAlignment(Pos.CENTER);
        StackPane tile = new StackPane(v);
        tile.getStyleClass().add("tile");
        tile.setStyle("-fx-border-color: " + (copies == 0 ? "#D5DEE0" : Palette.rarityCss(card.rarity())) + ";");
        if (copies > 1) {
            Label badge = new Label("×" + copies);
            badge.getStyleClass().add("tile-count");
            StackPane.setAlignment(badge, Pos.TOP_RIGHT);
            tile.getChildren().add(badge);
        }
        return tile;
    }
}
