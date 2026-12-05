# Critter Cards: A Loot Box Pattern Demo (Lua)

A small card game that opens "packs" of made-up creatures. It's here to show
how a **loot box** works under the hood, and how **changing the weights**
changes which cards turn up.

It comes with two front ends that share the same engine:

* a **LÖVE (love2d) game** with animated card flips, live settings, charts,
  and a visual side-by-side comparison
* a **terminal version** for plain Lua

> Bonus content for SWDV-110. Needs [LÖVE 11.x](https://love2d.org) for the
> game, or any Lua 5.1+ / LuaJIT for the terminal version.

---

## Quick start

### LÖVE version

```bash
cd bonus_lootbox_lua
love .
```

On macOS, if `love` isn't on your PATH, use
`/Applications/love.app/Contents/MacOS/love .` (or drag the folder onto the
LÖVE app). On Windows, drag the folder onto `love.exe`.

| Tab | What it shows |
|-----|---------------|
| **1 Open Packs** | Cards flip over one at a time; rarer cards glow. Shows each card's roll, this session's results against the expected odds, the pity meter, and your collection. |
| **2 Simulate** | Opens 1,000 / 10,000 / 100,000 packs at once. Expected vs observed bars, plus a histogram of *packs between Legendaries* (the pity timer shows up as a red line and a spike). |
| **3 Compare** | Replays the same seed with every preset. A white marker shows the same roll landing in different slices of each preset's number line. If you've edited weights, a "yours" column appears too. |

The left sidebar changes the settings live: presets, each weight (+/-, hold
Shift for ±10), the guaranteed slot, the pity timer and its threshold, and the
seed. Any change starts a fresh session from the seed.

Keys: `Space` open a pack, `1` `2` `3` switch tabs, `Up`/`Down` pick a row
in Compare, `Esc` quit.

### Terminal version

```bash
cd bonus_lootbox_lua
lua cli.lua                      # interactive menu
lua cli.lua open standard 3      # open 3 packs with the "standard" odds
lua cli.lua simulate stingy 10000    # open 10,000 packs, print statistics
lua cli.lua compare              # same seed, every preset, side by side
```

Presets: `standard`, `stingy`, `generous`, `equal` (defined in `settings.lua`).

> The two versions use different random number generators (LÖVE's
> `love.math` vs Lua's `math.random`), so seed 42 gives different packs in
> each. Inside either version, the same seed always gives the same packs. The
> sample output below comes from the terminal version on Lua 5.4.

## Files

| File | Role | Change it? |
|------|------|------------|
| `settings.lua` | The odds: weight presets, guaranteed slot, pity timer, seed | **Yes, this is the playground** |
| `cards.lua` | The creature catalog (name, element, rarity, HP) | Yes, add creatures |
| `lootbox.lua` | The engine: weighted random pick, opening packs | Read it carefully |
| `main.lua` | LÖVE front end: drawing, buttons, animation | Optional |
| `conf.lua` | LÖVE window settings (read before `main.lua`) | Optional |
| `cli.lua` | Terminal front end: menus and printing | Optional |

Data (odds and cards), logic (the engine), and presentation (the front ends)
each get their own file. Game designers can rebalance the whole economy in
`settings.lua` without touching code that could break.

The best evidence that this separation works: `lootbox.lua` is used
**unchanged** by both the LÖVE game and the terminal program. Neither front
end knows how a pack is rolled, and the engine doesn't know whether it's
being drawn on screen or printed.

---

## What is the loot box pattern?

A loot box is a container whose contents are picked at random from a **drop
table**: a list of possible rewards, each with a **weight**. The player knows
what *could* drop but not what *will* drop. Trading card booster packs,
gacha games, and loot chests in shooters all run on the same pattern.

The pattern has four parts:

1. **A catalog** of rewards (`cards.lua`)
2. **A drop table** of weights (`settings.lua`)
3. **A weighted random picker** that turns a random number into a reward (`lootbox.lua`)
4. **Rules layered on top**: pack size, guaranteed slots, pity timers (`lootbox.lua` + `settings.lua`)

### 1. Weights are relative, not percentages

```lua
standard = { Common = 60, Uncommon = 25, Rare = 10, Epic = 4, Legendary = 1 }
```

The chance of each option is `weight / total weight`. Here the total is 100,
so Legendary is 1/100 = 1%. The weights **don't have to add up to 100**:
`{ Common = 3, Rare = 1 }` and `{ Common = 300, Rare = 100 }` both give
75% / 25%. This makes adding a new tier easy: you give it a weight and the
other percentages shrink to make room. Nothing has to be re-balanced by hand
to hit 100.

### 2. The weighted random pick ("roulette wheel selection")

Lay every option on a number line, each one as wide as its weight:

```
weights:  Common=60   Uncommon=25   Rare=10   Epic=4   Legendary=1

0                          60          85      95   99 100
|-------- Common ----------|-Uncommon--|-Rare--|Epic|L|
                      ^
                    roll = 52.3  -> Common
```

1. Add up all the weights (`total = 100`).
2. Pick a random number from 0 up to (but not including) `total`.
3. Walk the options in order, keeping a running sum. The first option whose
   running sum is greater than the roll wins.

A wider slice covers more of the number line, so it gets hit more often.
That's all a weight is. See `LootBox.weightedPick` in `lootbox.lua`.

### 3. Two-stage rolls

Individual cards don't have their own drop chance. Instead:

* **Stage 1:** roll a *rarity tier* using the weights → `"Rare"`
* **Stage 2:** pick one card from that tier, all equally likely → `"Glimmoth"`

Most real games do it this way because designers can add a new card without
re-tuning every other card's odds. Try this: add a fourth Rare card to
`cards.lua`. The chance of getting *a* Rare stays at 10%, but the chance of
getting *Glimmoth specifically* drops from 10%/3 to 10%/4.

### 4. Rules on top of the randomness

* **Guaranteed slot:** the last card in every pack is rolled from a separate
  table that has no Common or Uncommon entries, which is how "at least one
  Rare per pack!" works.
* **Pity timer (bad-luck protection):** if a player goes `threshold` packs
  in a row without a Legendary, the last card of the next pack is forced to
  be one. With the default threshold of 10, packs 1 to 10 can all miss, but
  pack 11 is guaranteed a Legendary. This caps the worst possible losing
  streak. Run `simulate stingy` with pity ON and then OFF
  (menu option 8) and compare the *longest drought* line.

---

## How changing the weights changes the card sequence

Computers don't produce truly random numbers. `math.randomseed(42)` starts a
**pseudo-random** sequence that is the same every time you use seed 42. So:

* **Same seed + same weights** → exactly the same packs, every run. (Useful for
  testing and for reproducing bugs.)
* **Different seed** → a different sequence of rolls → different packs.
* **Same seed + different weights** → *the same rolls*, but they land in
  different slices, so they become different cards.

The `compare` mode shows that third point. Every preset starts from the same
seed, so every row uses the identical roll:

```
  Card  Roll   equal       generous    standard    stingy
  -------------------------------------------------------------
     1  0.931  Legendary   Legendary   Rare        Uncommon
     2  0.547  Rare        Uncommon    Common      Common
     3  0.617  Epic        Rare        Uncommon    Common
     4  0.964  Legendary   Legendary   Epic        Uncommon
     5  0.275  Rare        Rare        Rare        Rare       <- guaranteed slot
```

A roll of 0.931 is a Legendary under `equal` (the top 20% of the line is
Legendary) but only an Uncommon under `stingy` (Common alone covers the first
90%). The random numbers didn't change. Only the slice boundaries did. Row 5
is the guaranteed slot, which uses its own table, so it's the same in every
column.

### Why the code is careful about random calls

The engine doesn't call a random library itself. `LootBox.new(catalog,
settings, rng)` takes an `rng` function that returns a number in [0, 1).
`cli.lua` passes `math.random`; `main.lua` passes a
`love.math.newRandomGenerator(seed)`, which gives the same sequence on every
operating system. Handing a component the thing it depends on, instead of
letting it reach out and grab it, is called **dependency injection**. It also
makes testing easy: pass in a fake `rng` that returns numbers you choose, and
you know exactly which cards should come out.

Two more details in `lootbox.lua` keep the comparison honest:

* **Fixed iteration order.** Lua's `pairs()` doesn't guarantee an order for
  string keys. If Common and Rare swapped places on the number line between
  runs, the same roll would give a different card. The engine walks a fixed
  list (`LootBox.RARITIES`) with `ipairs()` instead.
* **Exactly one random number per decision.** The code uses
  `rng() * total` rather than `math.random(1, n)`. In Lua 5.4,
  `math.random(1, n)` can quietly use more than one random number, and how
  many depends on `n`. That would pull different presets out of step with
  each other, and the comparison would stop being fair.

### Law of Large Numbers

Open 5 packs and the results look streaky. Open 10,000 and the observed
percentages land very close to the expected odds:

```
Simulated 10000 packs (50000 cards) with preset 'standard', seed 42
  Rarity      Expected   Observed
  Common        60.00%     60.09%
  Uncommon      25.00%     24.89%
  Rare          10.00%      9.95%
  Epic           4.00%      4.03%
  Legendary      1.00%      1.04%
```

Something to discuss: *individual players* live in the streaky small-sample
world, while *the developer* sees the smooth large-sample world.

---

## Experiments for students

1. **Rebalance:** Make Legendary about 2% in `standard` without changing any
   other weight. (Hint: what does the total become?)
2. **Drought hunting:** Turn the pity timer off and simulate the `stingy`
   preset. What is the longest drought? Now try `threshold = 5`.
3. **Zero weight:** Set Epic to `0`. Can an Epic still appear? (Check the
   guaranteed slot.) How would you remove Epics from every slot?
4. **New tier:** Add a `Mythic` rarity above Legendary. Which files do you
   have to touch? (`LootBox.RARITIES`, the presets, `cards.lua`, the colors
   in `main.lua`, and the labels in `cli.lua`.) Why does the order of
   `RARITIES` matter?
5. **Duplicate protection:** Many games lower the weight of cards you already
   own. Change `pickCardFromTier` so that unowned cards are twice as likely.
   (Hint: you can call `weightedPick` on the cards themselves.)
6. **Make it yours (LÖVE):** Give each element its own sound with
   `love.audio`, or make Legendary pulls shake the screen. Notice that you
   don't have to touch `lootbox.lua` at all.
7. **Expected cost:** If one pack costs $2, how much does the average player
   spend to get *one specific* Legendary under `stingy` with pity on? Use the
   simulator to check your math.

---

## A note on ethics

Loot boxes reward players on a **variable-ratio schedule**: you don't know
which pull will pay out. Behavioral psychology has long linked that schedule
to persistent, compulsive behavior, and it's also how slot machines work.
Because of this:

* Apple's App Store and Google Play require apps with paid loot boxes to
  disclose the odds.
* Several countries regulate or restrict paid loot boxes. Check current law
  for your market, because these rules keep changing.

That's why `LootBox.odds()` exists and why the menu has a "Show odds" option:
**disclosing your drop rates is part of implementing this pattern
responsibly.** As developers you control the weights, so you're the ones
accountable for what they do to players.

---

## License

MIT. See [LICENSE](../LICENSE) at the top of the repository.
