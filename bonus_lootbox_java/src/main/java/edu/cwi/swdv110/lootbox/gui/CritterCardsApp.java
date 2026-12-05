package edu.cwi.swdv110.lootbox.gui;

import javafx.application.Application;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TabPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Critter Cards: a loot box pattern demo (JavaFX front end).
 *
 * Stage (window) → Scene → BorderPane:
 * <pre>
 *   top    : header (title, subtitle, Restart button)
 *   left   : SettingsPanel (presets, weights, rules, seed)
 *   center : TabPane (Open Packs, Simulate, Compare)
 * </pre>
 * All of these share one {@link Session}. None of them decide what drops;
 * that's the engine's job.
 *
 * Run with: mvn javafx:run   (In VS Code, run Launcher.java, not this class.)
 */
public class CritterCardsApp extends Application {

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        Session session = new Session();

        Label title = new Label("Critter Cards");
        title.getStyleClass().add("app-title");
        Label subtitle = new Label("SWDV-110 bonus · the loot box pattern · change the weights on the left and watch what drops");
        subtitle.getStyleClass().add("app-subtitle");
        VBox titles = new VBox(2, title, subtitle);

        // Restart: a fresh session with the CURRENT settings and seed
        // (clears the packs, collection, pity counter and stats).
        Button restart = new Button("RESET");
        restart.getStyleClass().add("restart-button");
        restart.setOnAction(e -> session.reset());
        // Don't take keyboard focus when clicked. Otherwise the next Space
        // press would "click" Restart again instead of opening a pack.
        restart.setFocusTraversable(false);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);       // pushes Restart to the right edge
        HBox header = new HBox(12, titles, spacer, restart);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("app-header");

        OpenPacksTab openTab = new OpenPacksTab(session);
        TabPane tabs = new TabPane(openTab, new SimulateTab(session), new CompareTab(session));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        BorderPane root = new BorderPane();
        root.setTop(header);
        root.setLeft(new SettingsPanel(session));
        root.setCenter(tabs);

        Scene scene = new Scene(root, 1300, 820);
        scene.getStylesheets().add(getClass().getResource("styles.css").toExternalForm());

        // Space opens a pack while the Open Packs tab is showing.
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.SPACE), () -> {
            if (tabs.getSelectionModel().getSelectedItem() == openTab) {
                openTab.getOpenButton().fire();
            }
        });

        stage.setTitle("Critter Cards: a loot box pattern demo");
        stage.setScene(scene);
        stage.show();
    }
}
