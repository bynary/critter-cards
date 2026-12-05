# Critter Cards

A small card game about made-up creatures that shows how the **loot box
pattern** works: a catalog, a weighted drop table, a weighted random picker,
and rules on top (guaranteed slots and a pity timer). Change the weights and
watch which cards turn up.

Written as bonus material for an intermediate programming course (SWDV-110).
The same game is here twice, so you can compare how each language handles it.

| Folder | Language | Front ends | Run it |
|--------|----------|------------|--------|
| [`bonus_lootbox_lua`](bonus_lootbox_lua) | Lua | LÖVE (love2d) game + terminal | `love .` or `lua cli.lua` |
| [`bonus_lootbox_java`](bonus_lootbox_java) | Java 17 | JavaFX game + console, JUnit tests | `mvn javafx:run` / `mvn test` |

Each folder has its own README that walks through the pattern, the math, and
a list of experiments to try.

## What both versions share

* **Separate data, logic and presentation.** One engine runs both front ends
  unchanged.
* **Roulette-wheel selection** over a fixed order of rarities, using exactly
  one random number per decision.
* **Two-stage rolls**: pick a rarity tier, then a card within it.
* **Dependency injection** of the random number source, so tests can pass in
  numbers they choose.
* **Seeds** for repeatable results, and a "compare" view that replays one seed
  under every preset.

> The two versions use different random number generators, so the same seed
> gives different packs in Lua and Java. The rules are identical: with the
> default pity threshold of 10, packs 1 to 10 can all miss a Legendary, and
> pack 11 is guaranteed one.

## A note on ethics

Paid loot boxes reward players on a variable-ratio schedule, the same one slot
machines use. App stores require apps to disclose their odds, and several
countries regulate them. Both versions show their drop rates for that reason.

## License

[MIT](LICENSE). Use it, change it, and share it in your own classes.
