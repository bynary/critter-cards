package edu.cwi.swdv110.lootbox.gui;

import edu.cwi.swdv110.lootbox.engine.Card;
import edu.cwi.swdv110.lootbox.engine.Pull;
import edu.cwi.swdv110.lootbox.engine.Rarity;
import edu.cwi.swdv110.lootbox.engine.SlotType;
import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.SequentialTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.util.Duration;

/**
 * One card on the table. It starts face down; {@link #reveal} flips it over.
 *
 * The flip is a cheap trick: squash the card to 0 width (scaleX 1 → 0), swap
 * the back for the front while nobody can see it, then stretch it back out
 * (scaleX 0 → 1).
 */
public class CardView extends StackPane {

    public static final double WIDTH = 150, HEIGHT = 214;

    private Animation running;

    public CardView() {
        setPrefSize(WIDTH, HEIGHT);
        setMinSize(WIDTH, HEIGHT);
        setMaxSize(WIDTH, HEIGHT);
        showEmpty();
    }

    /** A dashed outline where a card will go. */
    public void showEmpty() {
        stop();
        getStyleClass().setAll("card-slot");
        setEffect(null);
        getChildren().clear();
    }

    /** The face-down card back. */
    public void showBack() {
        stop();
        getStyleClass().setAll("card-back");
        setEffect(null);
        Label mark = new Label("?");
        mark.getStyleClass().add("card-back-mark");
        Label name = new Label("CRITTER\nCARDS");
        name.getStyleClass().add("card-back-name");
        VBox box = new VBox(4, mark, name);
        box.setAlignment(Pos.CENTER);
        getChildren().setAll(box);
    }

    /** Flip to the front after {@code delay}, then call {@code onShown} (may be null). */
    public void reveal(Pull pull, Duration delay, Runnable onShown) {
        showBack();
        ScaleTransition shrink = new ScaleTransition(Duration.millis(140), this);
        shrink.setFromX(1);
        shrink.setToX(0);
        shrink.setOnFinished(e -> drawFront(pull));
        ScaleTransition grow = new ScaleTransition(Duration.millis(140), this);
        grow.setFromX(0);
        grow.setToX(1);
        running = new SequentialTransition(new PauseTransition(delay), shrink, grow);
        running.setOnFinished(e -> {
            if (onShown != null) onShown.run();
        });
        running.play();
    }

    /** Show the front straight away (no animation). */
    public void showFront(Pull pull) {
        stop();
        drawFront(pull);
    }

    /** Build the card face. Leaves scaleX alone so it works in the middle of a flip. */
    private void drawFront(Pull pull) {
        Card card = pull.card();
        Rarity rarity = card.rarity();
        String color = Palette.rarityCss(rarity);
        getStyleClass().setAll("card-front");
        setStyle("-fx-border-color: " + color + ";");

        // Top: name and HP
        Label name = new Label(card.name());
        name.getStyleClass().add("card-name");
        Label hp = new Label(card.hp() + " HP");
        hp.getStyleClass().add("card-hp");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox top = new HBox(name, spacer, hp);
        top.setAlignment(Pos.CENTER_LEFT);

        // Middle: the drawing, on a background tinted with the rarity color
        Canvas art = new Canvas(WIDTH - 16, 104);
        var g = art.getGraphicsContext2D();
        g.setFill(Palette.rarity(rarity).interpolate(Color.WHITE, 0.82));
        g.fillRoundRect(0, 0, art.getWidth(), art.getHeight(), 10, 10);
        CritterArt.draw(g, card, art.getWidth() / 2, art.getHeight() * 0.56, 62);

        // Rarity ribbon
        Label ribbon = new Label(rarity.label().toUpperCase() + "  ·  " + card.element());
        ribbon.getStyleClass().add("card-ribbon");
        ribbon.setStyle("-fx-background-color: " + color + ";");
        ribbon.setMaxWidth(Double.MAX_VALUE);

        // Bottom: where the roll landed, which table was used, NEW badge
        String slot = switch (pull.slotType()) {
            case GUARANTEED -> "guaranteed slot";
            case PITY -> "PITY TIMER";
            default -> "normal slot";
        };
        Label roll = new Label(String.format("roll %.3f · %s", pull.roll(), slot));
        roll.getStyleClass().add("card-roll");
        if (pull.slotType() == SlotType.PITY) roll.getStyleClass().add("card-roll-pity");

        VBox face = new VBox(4, top, art, ribbon, roll);
        face.setPadding(new Insets(6, 8, 6, 8));
        BorderPane wrapper = new BorderPane(face);
        getChildren().setAll(wrapper);

        if (pull.isNew()) {
            Label badge = new Label("NEW!");
            badge.getStyleClass().add("new-badge");
            StackPane.setAlignment(badge, Pos.TOP_RIGHT);
            StackPane.setMargin(badge, new Insets(-10, -10, 0, 0));
            getChildren().add(badge);
        }

        // Rare and better cards glow in their rarity color
        if (rarity.compareTo(Rarity.RARE) >= 0) {
            DropShadow glow = new DropShadow(rarity == Rarity.LEGENDARY ? 38 : 22, Palette.rarity(rarity));
            glow.setSpread(rarity == Rarity.LEGENDARY ? 0.45 : 0.25);
            setEffect(glow);
        } else {
            setEffect(new DropShadow(6, Color.rgb(0, 0, 0, 0.25)));
        }
    }

    /** Stop a flip that's still running (e.g. the player opened another pack). */
    public void stop() {
        if (running != null) {
            running.stop();
            running = null;
        }
        setScaleX(1);
        setStyle("");
    }
}
