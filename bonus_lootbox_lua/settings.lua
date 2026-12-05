--[[
================================================================================
 settings.lua  --  THE KNOBS YOU ARE MEANT TO TURN
================================================================================
 Everything that controls *how likely* each card is lives in this one file.
 The game logic (lootbox.lua) never hard-codes a probability; it only reads
 these tables. That separation is the heart of the loot box pattern:

     "The code decides HOW to roll. The data decides WHAT the odds are."

 Things to try:
   1. Change a weight in one of the presets below and re-run `lua main.lua`.
   2. Change `seed` and notice that the card sequence changes.
   3. Keep the SAME seed but switch presets (menu option 7) and notice that
      the same random numbers now produce different cards.
   4. Turn the pity timer off and simulate 10,000 packs. How long is the
      longest drought without a Legendary now?

 IMPORTANT: weights are *relative*, not percentages. They do NOT have to add
 up to 100. A weight of 2 is simply twice as likely as a weight of 1.
   { Common = 3, Rare = 1 }   -> Common 75%, Rare 25%
   { Common = 300, Rare = 100 } -> exactly the same odds
================================================================================
--]]

local Settings = {}

-- The random seed. The same seed + the same settings = the exact same packs
-- every run. That makes the program repeatable, which is great for teaching
-- and essential for testing. Set it to `os.time()` for a different result
-- every run.
Settings.seed = 42

-- How many cards come in one pack.
Settings.cardsPerPack = 5

-- Which preset is active when the program starts (must be a key in `presets`).
Settings.startingPreset = "standard"

--------------------------------------------------------------------------------
-- WEIGHT PRESETS
-- Each preset is a different "drop table." Rarity names must match the
-- rarities used in cards.lua. A weight of 0 means "can never drop."
--------------------------------------------------------------------------------
Settings.presets = {
    -- A typical, fairly balanced table. Legendary = 1 / 100 = 1% per card.
    standard = {
        Common    = 60,
        Uncommon  = 25,
        Rare      = 10,
        Epic      = 4,
        Legendary = 1,
    },

    -- A "stingy" table like you might find in an aggressive monetized game.
    -- Total weight = 1000, so Legendary = 1 / 1000 = 0.1% per card.
    stingy = {
        Common    = 900,
        Uncommon  = 80,
        Rare      = 15,
        Epic      = 4,
        Legendary = 1,
    },

    -- A generous "event weekend" table.
    generous = {
        Common    = 30,
        Uncommon  = 30,
        Rare      = 20,
        Epic      = 12,
        Legendary = 8,
    },

    -- Every rarity is equally likely (20% each). Useful as a baseline:
    -- compare it with the others to see what weighting actually does.
    equal = {
        Common    = 1,
        Uncommon  = 1,
        Rare      = 1,
        Epic      = 1,
        Legendary = 1,
    },
}

--------------------------------------------------------------------------------
-- GUARANTEED SLOT
-- Many real card games promise "at least one Rare or better in every pack."
-- When enabled, the LAST card of each pack is rolled from this table instead
-- of the normal one. Notice there is no Common or Uncommon entry here, so
-- those rarities simply cannot appear in that slot.
--------------------------------------------------------------------------------
Settings.guaranteedSlot = {
    enabled = true,
    weights = {
        Rare      = 75,
        Epic      = 20,
        Legendary = 5,
    },
}

--------------------------------------------------------------------------------
-- PITY TIMER (a.k.a. "bad luck protection")
-- If the player opens `threshold` packs in a row without seeing `rarity`,
-- the last card of the NEXT pack is forced to be `rarity`. This caps the worst
-- possible losing streak, no matter how low the weights are.
--------------------------------------------------------------------------------
Settings.pity = {
    enabled   = true,
    threshold = 10,          -- 10 dry packs allowed; pack 11 is guaranteed
    rarity    = "Legendary",
}

return Settings
