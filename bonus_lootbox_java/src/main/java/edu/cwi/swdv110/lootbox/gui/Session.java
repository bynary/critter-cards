package edu.cwi.swdv110.lootbox.gui;

import edu.cwi.swdv110.lootbox.engine.Cards;
import edu.cwi.swdv110.lootbox.engine.LootBox;
import edu.cwi.swdv110.lootbox.engine.Pack;
import edu.cwi.swdv110.lootbox.engine.Pull;
import edu.cwi.swdv110.lootbox.engine.Rarity;
import edu.cwi.swdv110.lootbox.engine.Settings;
import edu.cwi.swdv110.lootbox.engine.SlotType;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The GUI's shared state: the settings being edited and the current play session.
 *
 * The sidebar changes the settings and calls {@link #reset()}. Every tab
 * registers a listener with {@link #onReset(Runnable)} and redraws itself.
 * That's the <b>observer pattern</b>: the sidebar doesn't need to know which
 * tabs exist, and the tabs don't need to know about the sidebar.
 */
public class Session {

    private final Settings settings = new Settings();
    private final List<Runnable> resetListeners = new ArrayList<>();
    private final Map<Rarity, Integer> normalCounts = new EnumMap<>(Rarity.class);
    private int normalCards;
    private LootBox box;

    public Session() {
        startFresh();
    }

    /** The live settings. Edit them, then call {@link #reset()}. */
    public Settings getSettings() {
        return settings;
    }

    public LootBox getBox() {
        return box;
    }

    /** Start a new session from the seed and tell every listener. */
    public void reset() {
        startFresh();
        for (Runnable listener : resetListeners) {
            listener.run();
        }
    }

    public void onReset(Runnable listener) {
        resetListeners.add(listener);
    }

    private void startFresh() {
        // The box gets a COPY: editing the sidebar can't change a running session.
        box = new LootBox(Cards.CATALOG, settings.copy(), LootBox.seededRng(settings.seed));
        for (Rarity r : Rarity.values()) {
            normalCounts.put(r, 0);
        }
        normalCards = 0;
    }

    /** Open a pack and update this session's statistics. */
    public Pack openPack() {
        Pack pack = box.openPack();
        for (Pull p : pack.pulls()) {
            if (p.slotType() == SlotType.NORMAL) {
                normalCounts.merge(p.card().rarity(), 1, Integer::sum);
                normalCards++;
            }
        }
        return pack;
    }

    public int getNormalCount(Rarity r) {
        return normalCounts.get(r);
    }

    public int getNormalCards() {
        return normalCards;
    }
}
