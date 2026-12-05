# Critter Cards: A Loot Box Pattern Demo (Java)

The Java version of the Lua/LÖVE Critter Cards demo (`../bonus_lootbox_lua`).
It's a small card game that opens "packs" of made-up creatures, to show how a
**loot box** works under the hood and how **changing the weights** changes
which cards turn up.

It comes with two front ends that share the same engine:

* a **JavaFX game** with card flips, live settings, charts and a side-by-side
  comparison
* a **console version** in plain Java (no JavaFX needed)

> Bonus content for SWDV-110. Needs JDK 17+ and Maven. Same project setup as
> the Week 7 JavaFX demo.

---

## Quick start

### JavaFX game

```bash
cd bonus_lootbox_java
mvn javafx:run
```

In VS Code, run **`Launcher.java`** (in the `gui` package), not
`CritterCardsApp.java`. Running the Application class directly gives
"JavaFX runtime components are missing".

| Tab | What it shows |
|-----|---------------|
| **Open Packs** | Cards flip over one at a time, and Rare or better cards glow. Each card shows its roll and which table it came from. Below: this session vs. the expected odds, the pity meter, and your collection. |
| **Simulate** | Opens 1,000 / 10,000 / 100,000 packs at once. Expected vs. observed bars, plus a histogram of *packs between Legendaries*. With the pity timer on, the threshold bar (red) spikes and nothing goes past it. |
| **Compare** | Replays the same seed with every preset. Click a row to see the same roll land in a different slice of each preset's number line. If you've edited the weights, a "yours" column appears too. |

The left sidebar changes the settings live: presets, each weight (arrows or
type a number), the guaranteed slot, the pity timer and its threshold, and the
seed. Any change starts a fresh session from the seed. Press `Space` to open a
pack.

### Console version

```bash
mvn compile
java -cp target/classes edu.cwi.swdv110.lootbox.console.ConsoleApp                       # menu
java -cp target/classes edu.cwi.swdv110.lootbox.console.ConsoleApp open standard 3       # 3 packs
java -cp target/classes edu.cwi.swdv110.lootbox.console.ConsoleApp simulate stingy 10000 # statistics
java -cp target/classes edu.cwi.swdv110.lootbox.console.ConsoleApp compare               # side by side
```

Or run `ConsoleApp.java` from VS Code. Presets: `standard`, `stingy`,
`generous`, `equal`.

### Tests

```bash
mvn test
```

16 JUnit tests in `LootBoxTest.java`. Read them: each one is a short, exact
statement of a rule of the loot box.

> Both Java front ends use `java.util.Random`, so seed 42 gives **the same
> packs** in the console and in the JavaFX game. They're different from the
> Lua version's packs, because Lua uses a different random number generator.

---

## Files

```
src/main/java/edu/cwi/swdv110/lootbox/
  engine/     the loot box (plain Java, no JavaFX)
    Rarity.java       the five tiers, in a fixed order (enum)
    Card.java         one creature (record)
    Cards.java        the catalog of 17 creatures
    Settings.java     the drop tables, presets and rules   <- the playground
    LootBox.java      weighted pick + opening packs        <- read carefully
    SlotType.java, Pull.java, Pack.java   result types
    Simulation.java   big batches and the compare helper
  console/
    ConsoleApp.java   menus and printing
  gui/
    CritterCardsApp.java, Launcher.java   start-up
    Session.java      shared state + "settings changed" listeners
    SettingsPanel.java, OpenPacksTab.java, SimulateTab.java, CompareTab.java
    CardView.java     a card with the flip animation
    CritterArt.java   draws the critters with shapes (no image files)
    Palette.java      rarity and element colors
src/main/resources/.../gui/styles.css   CWI colors
src/test/java/.../engine/LootBoxTest.java
```

The packages enforce the separation of **data** (Cards, Settings),
**logic** (LootBox) and **presentation** (console, gui). Nothing in `engine`
imports JavaFX or prints anything, which is why the same `LootBox` class runs
both front ends and the tests, unchanged.

### Lua → Java

| Lua | Java | Why it matters |
|-----|------|----------------|
| `LootBox.RARITIES` list + `ipairs` | `enum Rarity` + `Rarity.values()` | A fixed order for the number line |
| table `{Common = 60, ...}` | `EnumMap<Rarity, Integer>` | Iterates in enum order (a `HashMap` would not) |
| `rng` function | `DoubleSupplier` (`new Random(42)::nextDouble`) | Dependency injection |
| `error(...)` | `throw new IllegalArgumentException(...)` | Bad settings fail loudly |
| table `{card=..., roll=...}` | `record Pull(...)` | Immutable result objects |
| `math.floor(rng() * n) + 1` | `(int) (rng.getAsDouble() * n)` | Java indexes from 0 |

---

## What is the loot box pattern?

A loot box is a container whose contents are picked at random from a **drop
table**: a list of possible rewards, each with a **weight**. The player knows
what *could* drop but not what *will* drop. Trading card booster packs,
gacha games and loot chests in shooters all run on the same pattern.

The pattern has four parts:

1. **A catalog** of rewards (`Cards.java`)
2. **A drop table** of weights (`Settings.java`)
3. **A weighted random picker** that turns a random number into a reward (`LootBox.weightedPick`)
4. **Rules layered on top**: pack size, guaranteed slots, pity timers (`LootBox.weightsForSlot`)

### 1. Weights are relative, not percentages

```java
p.put("standard", table(60, 25, 10, 4, 1));   // Common, Uncommon, Rare, Epic, Legendary
```

The chance of each option is `weight / total weight`. Here the total is 100,
so Legendary is 1/100 = 1%. The weights **don't have to add up to 100**:
`{Common=3, Rare=1}` and `{Common=300, Rare=100}` both give 75% / 25%
(there's a test for that). Adding a new tier is easy: give it a weight and the
other percentages shrink to make room.

### 2. The weighted random pick ("roulette wheel selection")

```
weights:  Common=60   Uncommon=25   Rare=10   Epic=4   Legendary=1

0                          60          85      95   99 100
|-------- Common ----------|-Uncommon--|-Rare--|Epic|L|
                      ^
                    roll = 52.3  -> Common
```

1. Add up all the weights (`total = 100`).
2. Pick a random number from 0 up to (but not including) `total`.
3. Walk the options **in a fixed order**, keeping a running sum. The first
   option whose running sum is greater than the roll wins.

```java
double fraction = rng.getAsDouble();          // 0 <= fraction < 1
double roll = fraction * total;
int runningSum = 0;
for (Rarity r : Rarity.values()) {
    int w = weights.getOrDefault(r, 0);
    if (w > 0) {
        runningSum += w;
        if (roll < runningSum) return new Pick(r, fraction);
    }
}
```

A wider slice covers more of the number line, so it gets hit more often.
That's all a weight is.

### 3. Two-stage rolls

Individual cards don't have their own drop chance:

* **Stage 1:** roll a *rarity tier* using the weights → `RARE`
* **Stage 2:** pick one card from that tier, all equally likely → `Glimmoth`

Designers can add a card without re-tuning every other card's odds. Add a
fourth Rare to `Cards.java`: the chance of *a* Rare stays 10%, but the chance
of *Glimmoth specifically* drops from 10%/3 to 10%/4.

### 4. Rules on top of the randomness

* **Guaranteed slot:** the last card of every pack uses a separate table with
  no Common or Uncommon, which is how "at least one Rare per pack!" works.
* **Pity timer (bad-luck protection):** after `pityThreshold` packs in a row
  without a Legendary, the next pack's last card is forced to be one. With the
  default threshold of 10, packs 1 to 10 can all miss, but pack 11 is
  guaranteed a Legendary. This caps the worst possible losing streak.

---

## How changing the weights changes the card sequence

`new Random(42)` starts a **pseudo-random** sequence that is the same every
time you use seed 42. So:

* **Same seed + same weights** → exactly the same packs, every run.
* **Different seed** → different rolls → different packs.
* **Same seed + different weights** → *the same rolls*, landing in different
  slices, so they become different cards.

The `compare` command shows the third point:

```
Same seed (42), different weights
  Card  Roll    standard    stingy      generous    equal
  -----------------------------------------------------------
     1  0.728  Uncommon    Common      Rare        Epic
     2  0.309  Common      Common      Uncommon    Uncommon
     3  0.666  Uncommon    Common      Rare        Epic
     4  0.369  Common      Common      Uncommon    Uncommon
     5  0.464  Rare        Rare        Rare        Rare        <- guaranteed slot
     6  0.919  Rare        Uncommon    Epic        Legendary
```

A roll of 0.919 is a Legendary under `equal` (the top 20% of the line) but
only an Uncommon under `stingy` (Common alone covers the first 90%). The
random numbers didn't change; only the slice boundaries did.

### Why the code is careful about random calls

* **Dependency injection.** `LootBox` never creates its own `Random`. Its
  constructor takes a `DoubleSupplier`. The apps pass
  `new Random(seed)::nextDouble`; the tests pass `() -> 0.995` and know that
  the first card **must** be Nocturnyx.
* **Fixed iteration order.** The picker walks `Rarity.values()`, never a
  `HashMap`, whose order isn't guaranteed. If Common and Rare swapped places
  on the number line, the same roll would give a different card.
* **Exactly one random number per decision.** The code scales one
  `nextDouble()` instead of calling `nextInt(total)`. Every card costs exactly
  two random numbers (tier, then card), so different presets stay in step and
  the comparison is fair.

### Law of Large Numbers

```
Simulated 100000 packs (400000 normal-slot cards) with preset 'stingy', seed 42
  Rarity      Expected   Observed
  Common        90.00%     89.95%
  Uncommon       8.00%      8.02%
  Rare           1.50%      1.49%
  Epic           0.40%      0.44%
  Legendary      0.10%      0.11%
  A Legendary every 8.5 packs on average
  Longest drought (packs in a row without one): 10
  Pity timer: ON, fired 6750 times
```

Turn the pity timer off and the longest drought for `stingy` jumps to 158
packs. Individual players live in the streaky small-sample world; the
developer sees the smooth large-sample world.

---

## Experiments for students

1. **Rebalance:** Make Legendary about 2% in `standard` without changing any
   other weight. (Hint: what does the total become?)
2. **Drought hunting:** Turn the pity timer off and simulate `stingy`. What is
   the longest drought? Now try a threshold of 5.
3. **Zero weight:** Set Epic to 0. Can an Epic still appear? (Check the
   guaranteed slot.) How would you remove Epics from every slot?
4. **New tier:** Add `MYTHIC` above `LEGENDARY`. Which files do you have to
   touch? (`Rarity`, `Settings.table` and the presets, `Cards`, and
   `Palette.rarity`. The compiler will point out the `switch` you missed.)
   Why does the order of the enum constants matter?
5. **Duplicate protection:** Change `pickCardFromTier` so cards you don't own
   yet are twice as likely. (Hint: it's another weighted pick, over cards.)
6. **Write a test first:** Before doing #5, write a JUnit test with a fake
   rng that proves it works. Then make it pass.
7. **Expected cost:** If a pack costs $2, how much does the average player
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

That's why `LootBox.odds()` exists and the sidebar shows every percentage:
**disclosing your drop rates is part of implementing this pattern
responsibly.** As developers you control the weights, so you're the ones
accountable for what they do to players.

---

## License

MIT. See [LICENSE](../LICENSE) at the top of the repository.
