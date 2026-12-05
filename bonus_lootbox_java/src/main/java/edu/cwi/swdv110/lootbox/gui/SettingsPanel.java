package edu.cwi.swdv110.lootbox.gui;

import edu.cwi.swdv110.lootbox.engine.LootBox;
import edu.cwi.swdv110.lootbox.engine.Rarity;
import edu.cwi.swdv110.lootbox.engine.Settings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/**
 * The left sidebar: every setting the student can play with.
 *
 * Each control writes into {@link Session#getSettings()} and then calls
 * {@link Session#reset()}, so a change always starts a fresh session from the
 * seed. That keeps cause and effect easy to see.
 */
public class SettingsPanel extends ScrollPane {

    private final Session session;
    private final Map<String, ToggleButton> presetButtons = new LinkedHashMap<>();
    private final ToggleGroup presetGroup = new ToggleGroup();
    private final Map<Rarity, Spinner<Integer>> weightSpinners = new EnumMap<>(Rarity.class);
    private final Map<Rarity, Label> percentLabels = new EnumMap<>(Rarity.class);
    private final Label totalLabel = new Label();
    private final Spinner<Integer> pitySpinner = new Spinner<>(1, 50, 10);
    private final TextField seedField = new TextField();

    /**
     * True while WE are setting control values in code. Without this flag,
     * setting a spinner's value would fire its listener, which would reset the
     * session again (and again...).
     */
    private boolean updating = false;

    public SettingsPanel(Session session) {
        this.session = session;
        Settings s = session.getSettings();

        VBox content = new VBox(10);
        content.setPadding(new Insets(14));
        content.getStyleClass().add("sidebar");

        // ---- Presets ---------------------------------------------------
        FlowPane presets = new FlowPane(6, 6);
        for (String name : Settings.PRESETS.keySet()) {
            ToggleButton b = new ToggleButton(name);
            b.setToggleGroup(presetGroup);
            b.getStyleClass().add("preset-button");
            b.setOnAction(e -> {
                session.getSettings().applyPreset(name);
                changed();
            });
            presetButtons.put(name, b);
            presets.getChildren().add(b);
        }

        // ---- Weights ---------------------------------------------------
        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(6);
        int row = 0;
        for (Rarity r : Rarity.values()) {
            Circle dot = new Circle(6, Palette.rarity(r));
            Label name = new Label(r.label());
            Spinner<Integer> spinner = new Spinner<>(0, 100_000, s.weights.get(r));
            spinner.setEditable(true);          // type a number, or use the arrows
            spinner.setPrefWidth(92);
            spinner.valueProperty().addListener((obs, oldV, newV) -> {
                if (updating || newV == null) return;
                session.getSettings().setWeight(r, newV);
                changed();
            });
            Label pct = new Label();
            pct.getStyleClass().add("percent");
            pct.setMinWidth(52);
            weightSpinners.put(r, spinner);
            percentLabels.put(r, pct);
            grid.addRow(row++, dot, name, spinner, pct);
        }
        totalLabel.getStyleClass().add("caption");
        Label weightsNote = new Label("Chance = weight ÷ total. The weights don't need to add up to 100.");
        weightsNote.setWrapText(true);
        weightsNote.getStyleClass().add("caption");

        // ---- Rules -----------------------------------------------------
        CheckBox guaranteed = new CheckBox("Last card is Rare or better");
        guaranteed.setSelected(s.guaranteedSlotEnabled);
        guaranteed.setOnAction(e -> {
            session.getSettings().guaranteedSlotEnabled = guaranteed.isSelected();
            changed();
        });
        Label pityNote = new Label("...dry packs in a row. The next pack's last card is a Legendary.");
        pityNote.setWrapText(true);
        pityNote.getStyleClass().add("caption");
        Label guaranteedNote = new Label("Guaranteed slot table: Rare 75 · Epic 20 · Legendary 5");
        guaranteedNote.setWrapText(true);
        guaranteedNote.getStyleClass().add("caption");

        CheckBox pity = new CheckBox("Pity timer");
        pity.setSelected(s.pityEnabled);
        pity.setOnAction(e -> {
            session.getSettings().pityEnabled = pity.isSelected();
            pitySpinner.setDisable(!pity.isSelected());
            changed();
        });
        pitySpinner.setPrefWidth(70);
        pitySpinner.setEditable(true);
        pitySpinner.valueProperty().addListener((obs, o, n) -> {
            if (updating || n == null) return;
            session.getSettings().pityThreshold = n;
            changed();
        });
        HBox pityRow = new HBox(8, new Label("Force a Legendary after"), pitySpinner);
        pityRow.setAlignment(Pos.CENTER_LEFT);

        // ---- Seed ------------------------------------------------------
        seedField.setPrefColumnCount(8);
        seedField.setOnAction(e -> applySeed());                         // Enter
        seedField.focusedProperty().addListener((o, was, is) -> {       // or click away
            if (!is) applySeed();
        });
        Button randomSeed = new Button("Random seed");
        randomSeed.setOnAction(e -> {
            seedField.setText(String.valueOf(new Random().nextInt(100_000)));
            applySeed();
        });
        HBox seedRow = new HBox(8, seedField, randomSeed);
        seedRow.setAlignment(Pos.CENTER_LEFT);
        Label seedNote = new Label("Same seed + same settings = the same packs, every time.");
        seedNote.setWrapText(true);
        seedNote.getStyleClass().add("caption");

        content.getChildren().addAll(
                heading("Preset"), presets,
                heading("Weights"), grid, totalLabel, weightsNote,
                heading("Rules"), guaranteed, guaranteedNote, pity, pityRow, pityNote,
                heading("Seed"), seedRow, seedNote);

        setContent(content);
        setFitToWidth(true);
        setPrefWidth(300);
        setMinWidth(300);
        setHbarPolicy(ScrollBarPolicy.NEVER);
        getStyleClass().add("settings-scroll");

        session.onReset(this::refresh);
        refresh();
    }

    private static Label heading(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("section");
        return l;
    }

    private void applySeed() {
        try {
            long seed = Long.parseLong(seedField.getText().trim());
            if (seed != session.getSettings().seed) {
                session.getSettings().seed = seed;
                changed();
            }
        } catch (NumberFormatException ex) {
            seedField.setText(String.valueOf(session.getSettings().seed));   // undo bad input
        }
    }

    private void changed() {
        session.reset();   // reset() calls refresh() through the listener
    }

    /** Copy the settings back into the controls. */
    private void refresh() {
        updating = true;
        Settings s = session.getSettings();
        Map<Rarity, Double> odds = LootBox.odds(s.weights);
        for (Rarity r : Rarity.values()) {
            weightSpinners.get(r).getValueFactory().setValue(s.weights.get(r));
            percentLabels.get(r).setText(String.format("%.2f%%", odds.get(r)));
        }
        totalLabel.setText("Total weight: " + LootBox.totalWeight(s.weights)
                + ("custom".equals(s.presetName) ? "   (custom)" : ""));
        ToggleButton selected = presetButtons.get(s.presetName);
        presetGroup.selectToggle(selected);          // null = none selected (custom)
        pitySpinner.getValueFactory().setValue(s.pityThreshold);
        seedField.setText(String.valueOf(s.seed));
        updating = false;
    }
}
