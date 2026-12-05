package edu.cwi.swdv110.lootbox.gui;

import edu.cwi.swdv110.lootbox.engine.Card;
import edu.cwi.swdv110.lootbox.engine.Rarity;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.ArcType;

/**
 * Draws a critter with shapes, so the project needs no image files.
 *
 * The body color comes from the element. The ear style comes from the card's
 * name (its hashCode), so every critter looks a little different but always
 * the same each time it's drawn. Rarer critters get extra decoration.
 */
public final class CritterArt {

    private CritterArt() {
    }

    /**
     * @param g    where to draw
     * @param card which critter
     * @param cx   center x
     * @param cy   center y
     * @param s    size in pixels (roughly the body's width)
     */
    public static void draw(GraphicsContext g, Card card, double cx, double cy, double s) {
        Color body = Palette.element(card.element());
        Color dark = body.darker();
        Color belly = body.interpolate(Color.WHITE, 0.55);
        int style = Math.floorMod(card.name().hashCode(), 3);   // 0, 1 or 2
        double w = s, h = s * 0.82;

        // Rarity halo behind the critter
        if (card.rarity().compareTo(Rarity.RARE) >= 0) {
            Color glow = Palette.rarity(card.rarity());
            for (int i = 3; i >= 1; i--) {
                g.setFill(glow.deriveColor(0, 1, 1, 0.12 * i));
                double r = w * (0.55 + 0.1 * (4 - i));
                g.fillOval(cx - r, cy - r * 0.95, r * 2, r * 1.9);
            }
        }

        // Ground shadow
        g.setFill(Color.rgb(0, 0, 0, 0.18));
        g.fillOval(cx - w * 0.42, cy + h * 0.38, w * 0.84, h * 0.18);

        // Air critters have wings; draw them behind the body
        if (card.element().equals("Air")) {
            g.setFill(Color.WHITE);
            g.setStroke(dark);
            g.setLineWidth(s * 0.02);
            g.fillOval(cx - w * 0.78, cy - h * 0.25, w * 0.42, h * 0.32);
            g.strokeOval(cx - w * 0.78, cy - h * 0.25, w * 0.42, h * 0.32);
            g.fillOval(cx + w * 0.36, cy - h * 0.25, w * 0.42, h * 0.32);
            g.strokeOval(cx + w * 0.36, cy - h * 0.25, w * 0.42, h * 0.32);
        }

        // Ears (shape depends on the name)
        g.setFill(dark);
        double earY = cy - h * 0.38;
        switch (style) {
            case 0 -> {   // pointy
                g.fillPolygon(new double[]{cx - w * 0.38, cx - w * 0.30, cx - w * 0.12},
                        new double[]{earY + h * 0.15, earY - h * 0.22, earY + h * 0.02}, 3);
                g.fillPolygon(new double[]{cx + w * 0.38, cx + w * 0.30, cx + w * 0.12},
                        new double[]{earY + h * 0.15, earY - h * 0.22, earY + h * 0.02}, 3);
            }
            case 1 -> {   // round
                g.fillOval(cx - w * 0.42, earY - h * 0.12, w * 0.24, w * 0.24);
                g.fillOval(cx + w * 0.18, earY - h * 0.12, w * 0.24, w * 0.24);
            }
            default -> {  // antennae
                g.setStroke(dark);
                g.setLineWidth(s * 0.035);
                g.strokeLine(cx - w * 0.12, earY + h * 0.05, cx - w * 0.24, earY - h * 0.2);
                g.strokeLine(cx + w * 0.12, earY + h * 0.05, cx + w * 0.24, earY - h * 0.2);
                g.fillOval(cx - w * 0.30, earY - h * 0.27, w * 0.12, w * 0.12);
                g.fillOval(cx + w * 0.18, earY - h * 0.27, w * 0.12, w * 0.12);
            }
        }

        // Element accessory on top of the head
        drawElementMark(g, card.element(), cx, cy - h * 0.42, s);

        // Body and belly
        g.setFill(body);
        g.fillOval(cx - w / 2, cy - h / 2, w, h);
        g.setStroke(dark);
        g.setLineWidth(s * 0.025);
        g.strokeOval(cx - w / 2, cy - h / 2, w, h);
        g.setFill(belly);
        g.fillOval(cx - w * 0.26, cy + h * 0.02, w * 0.52, h * 0.38);

        // Rock critters have spots
        if (card.element().equals("Rock")) {
            g.setFill(dark);
            g.fillOval(cx - w * 0.38, cy - h * 0.18, w * 0.1, w * 0.08);
            g.fillOval(cx + w * 0.28, cy - h * 0.05, w * 0.12, w * 0.09);
            g.fillOval(cx + w * 0.12, cy - h * 0.36, w * 0.08, w * 0.06);
        }

        // Eyes (Shadow critters have glowing eyes)
        double eyeY = cy - h * 0.12, eyeDx = w * 0.17, eyeR = s * 0.11;
        boolean shadow = card.element().equals("Shadow");
        for (int side = -1; side <= 1; side += 2) {
            double ex = cx + side * eyeDx;
            g.setFill(shadow ? Color.web("#FFE14D") : Color.WHITE);
            g.fillOval(ex - eyeR, eyeY - eyeR, eyeR * 2, eyeR * 2);
            g.setFill(shadow ? Color.web("#3B1F66") : Color.web("#1E1E1E"));
            double p = eyeR * 0.55;
            g.fillOval(ex - p + eyeR * 0.2, eyeY - p + eyeR * 0.1, p * 2, p * 2);
            g.setFill(Color.WHITE);
            g.fillOval(ex + eyeR * 0.15, eyeY - eyeR * 0.35, eyeR * 0.45, eyeR * 0.45);
        }

        // Smile and cheeks
        g.setStroke(Color.web("#1E1E1E"));
        g.setLineWidth(s * 0.025);
        g.strokeArc(cx - w * 0.08, cy - h * 0.02, w * 0.16, h * 0.12, 200, 140, ArcType.OPEN);
        g.setFill(Color.web("#FF8FA3", 0.55));
        g.fillOval(cx - w * 0.36, cy + h * 0.0, w * 0.12, h * 0.08);
        g.fillOval(cx + w * 0.24, cy + h * 0.0, w * 0.12, h * 0.08);

        // Legendaries get a crown
        if (card.rarity() == Rarity.LEGENDARY) {
            double cw = w * 0.36, top = cy - h * 0.78, base = cy - h * 0.5;
            g.setFill(Palette.CWI_GOLD);
            g.fillPolygon(new double[]{cx - cw / 2, cx - cw / 2, cx - cw / 4, cx, cx + cw / 4, cx + cw / 2, cx + cw / 2},
                    new double[]{base, top + h * 0.06, base - h * 0.1, top, base - h * 0.1, top + h * 0.06, base}, 7);
            g.setStroke(Palette.CWI_GOLD.darker());
            g.setLineWidth(s * 0.015);
            g.strokePolygon(new double[]{cx - cw / 2, cx - cw / 2, cx - cw / 4, cx, cx + cw / 4, cx + cw / 2, cx + cw / 2},
                    new double[]{base, top + h * 0.06, base - h * 0.1, top, base - h * 0.1, top + h * 0.06, base}, 7);
        }
    }

    private static void drawElementMark(GraphicsContext g, String element, double x, double y, double s) {
        switch (element) {
            case "Fire" -> {
                g.setFill(Color.web("#FF7043"));
                g.fillPolygon(new double[]{x - s * 0.12, x, x + s * 0.12}, new double[]{y + s * 0.08, y - s * 0.25, y + s * 0.08}, 3);
                g.setFill(Color.web("#FFD54F"));
                g.fillPolygon(new double[]{x - s * 0.06, x, x + s * 0.06}, new double[]{y + s * 0.08, y - s * 0.12, y + s * 0.08}, 3);
            }
            case "Water" -> {
                g.setFill(Color.web("#1C5DC9"));
                g.fillPolygon(new double[]{x - s * 0.1, x + s * 0.05, x + s * 0.12}, new double[]{y + s * 0.08, y - s * 0.2, y + s * 0.08}, 3);
            }
            case "Grass" -> {
                g.setStroke(Color.web("#2E7D32"));
                g.setLineWidth(s * 0.03);
                g.strokeLine(x, y + s * 0.08, x, y - s * 0.08);
                g.setFill(Color.web("#66BB6A"));
                g.fillOval(x, y - s * 0.2, s * 0.18, s * 0.1);
                g.fillOval(x - s * 0.18, y - s * 0.15, s * 0.18, s * 0.1);
            }
            case "Electric" -> {
                g.setStroke(Color.web("#E0A800"));
                g.setLineWidth(s * 0.04);
                g.strokePolyline(new double[]{x - s * 0.04, x + s * 0.06, x - s * 0.04, x + s * 0.06},
                        new double[]{y + s * 0.08, y - s * 0.02, y - s * 0.1, y - s * 0.22}, 4);
            }
            case "Light" -> {
                g.setStroke(Color.web("#FFC107"));
                g.setLineWidth(s * 0.035);
                g.strokeOval(x - s * 0.2, y - s * 0.2, s * 0.4, s * 0.12);
            }
            case "Shadow" -> {
                g.setFill(Color.web("#2B1747"));
                g.fillPolygon(new double[]{x - s * 0.22, x - s * 0.3, x - s * 0.1}, new double[]{y + s * 0.1, y - s * 0.18, y + s * 0.06}, 3);
                g.fillPolygon(new double[]{x + s * 0.22, x + s * 0.3, x + s * 0.1}, new double[]{y + s * 0.1, y - s * 0.18, y + s * 0.06}, 3);
            }
            default -> {
                // Rock and Air: no head mark (spots and wings are drawn elsewhere)
            }
        }
    }
}
