package edu.cwi.swdv110.lootbox.engine;

/**
 * One creature in the catalog.
 *
 * A {@code record} is a short way to write an immutable data class: Java
 * generates the constructor, the getters ({@code name()}, {@code rarity()}...),
 * {@code equals}, {@code hashCode} and {@code toString} for you.
 *
 * @param name    the creature's name, also used as its id in the collection
 * @param element Water, Fire, Grass... (only used for flavor and drawing)
 * @param rarity  which tier it drops from
 * @param hp      hit points (flavor; rarer critters are tougher)
 */
public record Card(String name, String element, Rarity rarity, int hp) {
}
