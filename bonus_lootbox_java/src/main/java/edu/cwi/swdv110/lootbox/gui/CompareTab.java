package edu.cwi.swdv110.lootbox.gui;

import edu.cwi.swdv110.lootbox.engine.LootBox;
import edu.cwi.swdv110.lootbox.engine.Pull;
import edu.cwi.swdv110.lootbox.engine.Rarity;
import edu.cwi.swdv110.lootbox.engine.Settings;
import edu.cwi.swdv110.lootbox.engine.Simulation;
import edu.cwi.swdv110.lootbox.engine.SlotType;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.geometry.Insets;
import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Tab 3: the same seed with every preset, side by side.
 *
 * Every column starts from the same seed, and every card costs exactly two
 * random numbers, so row N gets the SAME roll in every column. The number line
 * under the table shows why the cards differ anyway: the roll stays put, the
 * slice boundaries move.
 */
public class CompareTab extends Tab {

    private static final int ROWS = 15;

    /** One row of the table: a slot, its roll, and what each column got. */
    public record Row(int number, double roll, SlotType slotType, List<Pull> pulls) {
    }

    private final Session session;
    private final TableView<Row> tableView = new TableView<>();
    private final Canvas numberLine = new Canvas(940, 200);
    private final List<String> columnNames = new ArrayList<>();
    private final List<Settings> columnSettings = new ArrayList<>();

    public CompareTab(Session session) {
        super("Compare");
        this.session = session;

        Label intro = new Label("Same seed, different weights. Each row uses the SAME random roll in every column. "
                + "Click a row to see where that roll lands on each preset's number line.");
        intro.setWrapText(true);
                tableView.getSelectionModel().selectedItemProperty().addListener((o, old, row) -> drawNumberLine(row));
        VBox.setVgrow(tableView, Priority.ALWAYS);

        VBox root = new VBox(10, intro, tableView, numberLine);
        root.setPadding(new Insets(14));
        setContent(root);

        session.onReset(this::rebuild);
        rebuild();
    }

    private void rebuild() {
        Settings current = session.getSettings();

        // One Settings per column: same seed and rules, different weights.
        columnNames.clear();
        columnSettings.clear();
        for (String preset : Settings.PRESETS.keySet()) {
            Settings s = current.copy();
            s.applyPreset(preset);
            columnNames.add(preset);
            columnSettings.add(s);
        }
        if ("custom".equals(current.presetName) && LootBox.totalWeight(current.weights) > 0) {
            columnNames.add("yours");
            columnSettings.add(current.copy());
        }

        List<List<Pull>> columns = new ArrayList<>();
        for (Settings s : columnSettings) {
            columns.add(Simulation.firstPulls(s, ROWS));
        }

        // Build the table's columns (they change when "yours" comes and goes)
        tableView.getColumns().clear();
        TableColumn<Row, Number> numCol = new TableColumn<>("Card");
        numCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().number()));
        TableColumn<Row, String> rollCol = new TableColumn<>("Roll");
        rollCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(String.format("%.3f", c.getValue().roll())));
        TableColumn<Row, String> slotCol = new TableColumn<>("Slot");
        slotCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue().slotType().name().toLowerCase()));
        // Narrow fixed columns on the left; the preset columns share the rest.
        numCol.setMaxWidth(50);
        rollCol.setMaxWidth(70);
        slotCol.setMaxWidth(100);
        numCol.setMinWidth(50);
        rollCol.setMinWidth(70);
        slotCol.setMinWidth(100);
        tableView.getColumns().add(numCol);
        tableView.getColumns().add(rollCol);
        tableView.getColumns().add(slotCol);

        for (int i = 0; i < columnNames.size(); i++) {
            final int col = i;
            TableColumn<Row, Pull> c = new TableColumn<>(columnNames.get(i));
            c.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().pulls().get(col)));
            c.setCellFactory(tc -> new PullCell());
            // The preset columns share whatever width is left over (and follow window resizes).
            c.prefWidthProperty().bind(tableView.widthProperty().subtract(240).divide(columnNames.size()));
            tableView.getColumns().add(c);
        }

        List<Row> rows = new ArrayList<>();
        for (int r = 0; r < ROWS; r++) {
            List<Pull> rowPulls = new ArrayList<>();
            for (List<Pull> column : columns) {
                rowPulls.add(column.get(r));
            }
            Pull first = rowPulls.get(0);
            rows.add(new Row(r + 1, first.roll(), first.slotType(), rowPulls));
        }
        tableView.getItems().setAll(rows);
        tableView.getSelectionModel().select(0);
    }

    /** Shows the rarity in its color, plus the critter's name. */
    private static class PullCell extends TableCell<Row, Pull> {
        @Override
        protected void updateItem(Pull pull, boolean empty) {
            super.updateItem(pull, empty);
            if (empty || pull == null) {
                setText(null);
                setStyle("");
            } else {
                setText(pull.card().rarity().label() + "  ·  " + pull.card().name());
                setStyle("-fx-text-fill: " + Palette.rarityCss(pull.card().rarity()) + "; -fx-font-weight: bold;");
            }
        }
    }

    /** Draw one number line per column with a marker at the row's roll. */
    private void drawNumberLine(Row row) {
        GraphicsContext g = numberLine.getGraphicsContext2D();
        double w = numberLine.getWidth(), h = numberLine.getHeight();
        g.clearRect(0, 0, w, h);
        if (row == null) return;

        double left = 90, right = w - 10, barH = 22, gap = 10;
        double top = 22;
        g.setFont(Font.font("System", FontWeight.BOLD, 13));
        g.setFill(Palette.CWI_TEAL);
        g.setTextAlign(TextAlignment.LEFT);
        g.setTextBaseline(VPos.CENTER);
        g.fillText(String.format("Card %d: roll %.3f (%s slot)", row.number(), row.roll(),
                row.slotType().name().toLowerCase()), left, 8);

        int n = Math.min(columnSettings.size(), (int) ((h - top) / (barH + gap)));
        for (int i = 0; i < n; i++) {
            Settings s = columnSettings.get(i);
            Map<Rarity, Integer> weights = switch (row.slotType()) {
                case NORMAL -> s.weights;
                case GUARANTEED -> s.guaranteedWeights;
                case PITY -> Map.of(s.pityRarity, 1);
            };
            double y = top + i * (barH + gap);
            g.setFont(Font.font("System", 12));
            g.setFill(Color.web("#333333"));
            g.setTextAlign(TextAlignment.RIGHT);
            g.fillText(columnNames.get(i), left - 8, y + barH / 2);

            // The slices, left to right in Rarity order, each as wide as its share
            double total = LootBox.totalWeight(weights);
            double x = left;
            for (Rarity r : Rarity.values()) {
                double sliceW = (right - left) * weights.getOrDefault(r, 0) / total;
                if (sliceW <= 0) continue;
                g.setFill(Palette.rarity(r));
                g.fillRect(x, y, sliceW, barH);
                g.setStroke(Color.WHITE);
                g.strokeRect(x, y, sliceW, barH);
                if (sliceW > 60) {
                    g.setFill(Color.WHITE);
                    g.setTextAlign(TextAlignment.LEFT);
                    g.fillText(r.label(), x + 5, y + barH / 2);
                }
                x += sliceW;
            }

            // The marker: same x in every row, because it's the same roll
            double mx = left + row.roll() * (right - left);
            g.setFill(Color.BLACK);
            g.fillPolygon(new double[]{mx - 6, mx + 6, mx}, new double[]{y - 4, y - 4, y + 5}, 3);
            g.setStroke(Color.BLACK);
            g.setLineWidth(2);
            g.strokeLine(mx, y, mx, y + barH);
            g.setLineWidth(1);
        }
    }
}
