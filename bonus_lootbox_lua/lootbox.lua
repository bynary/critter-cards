--[[
================================================================================
 lootbox.lua  --  THE LOOT BOX ENGINE
================================================================================
 This module knows HOW to open a pack. It does not know (or care) what the
 odds are; those come in through the `settings` table. Swap the settings and
 the exact same code produces a completely different game economy.

 Public API
   LootBox.RARITIES                      ordered list of rarity names
   LootBox.weightedPick(weights, order, rng)  -> key, rollFraction
   LootBox.odds(weights, order)               -> { [key] = percent }
   LootBox.new(catalog, settings, rng)        -> a box object (has its own state)
   box:openPack()                        -> pack (list of results), info
   box:collectionProgress()              -> owned, total

 Pure Lua with no dependencies: works in plain Lua 5.1-5.4, LuaJIT, and
 LÖVE (which runs LuaJIT). Both the terminal version (cli.lua) and the LÖVE
 version (main.lua) use this exact same file, unchanged. That's the payoff
 of keeping the engine separate from the presentation.

 THE `rng` PARAMETER (dependency injection)
   The engine never calls a specific random library directly. Instead you
   hand it a function `rng()` that returns a number in [0, 1).
     - cli.lua passes `math.random`.
     - main.lua (LÖVE) passes a love.math RandomGenerator, which gives the
       same sequence for the same seed on every OS.
   If you leave `rng` out, it defaults to `math.random`. Injecting the random
   source also makes the engine easy to test: pass a function that returns
   numbers you choose, and you know exactly what should drop.
================================================================================
--]]

local LootBox = {}
LootBox.__index = LootBox   -- lets box objects find methods on LootBox

--------------------------------------------------------------------------------
-- Rarity order, lowest to highest.
--
-- WHY A LIST? Lua's `pairs()` does NOT promise any particular order when it
-- walks a table with string keys, and that order can change between runs or
-- Lua versions. A weighted pick walks the table and stops at the first
-- bucket the roll lands in, so if the walking order changed, the SAME random
-- number could give a DIFFERENT rarity. Walking a fixed list with `ipairs()`
-- keeps the results repeatable.
--------------------------------------------------------------------------------
LootBox.RARITIES = { "Common", "Uncommon", "Rare", "Epic", "Legendary" }

--------------------------------------------------------------------------------
-- Add up all the weights in a table (missing keys count as 0).
--------------------------------------------------------------------------------
function LootBox.totalWeight(weights, order)
    local total = 0
    for _, key in ipairs(order) do
        total = total + (weights[key] or 0)
    end
    return total
end

--------------------------------------------------------------------------------
-- THE CORE ALGORITHM: weighted random selection ("roulette wheel" selection)
--
-- Picture every option as a slice of a number line, as wide as its weight:
--
--   weights:  Common=60   Uncommon=25   Rare=10   Epic=4   Legendary=1
--
--   0                          60          85      95   99 100
--   |-------- Common ----------|-Uncommon--|-Rare--|Epic|L|
--                         ^
--                       roll = 52.3  -> lands in Common
--
-- 1. Add up all the weights            (total = 100)
-- 2. Pick a random number in [0, total) (roll = 52.3)
-- 3. Walk the slices, keeping a running sum. The first slice whose running
--    sum is greater than the roll is the winner.
--
-- Wider slice = more of the number line = more likely to be hit. That's all
-- "weights" means.
--
-- Returns: the chosen key, and where the roll landed as a fraction 0..1
-- (the fraction is only returned so main.lua can show students the roll).
--------------------------------------------------------------------------------
function LootBox.weightedPick(weights, order, rng)
    rng = rng or math.random
    local total = LootBox.totalWeight(weights, order)
    if total <= 0 then
        error("Every weight is 0, so nothing can ever be picked. Check settings.lua.")
    end

    -- rng() returns a float in [0, 1), just like math.random() with no
    -- arguments. Scaling it by `total` gives a float in [0, total).
    --
    -- We deliberately use ONE rng() call per pick, and scale it,
    -- instead of something like math.random(1, total). That way, two different weight tables
    -- given the same seed consume the exact same random numbers, and the
    -- "compare presets" demo can show the same roll landing in different
    -- slices.
    local fraction = rng()
    local roll = fraction * total

    local runningSum = 0
    local lastValid = nil
    for _, key in ipairs(order) do
        local w = weights[key] or 0
        if w > 0 then
            runningSum = runningSum + w
            lastValid = key
            if roll < runningSum then
                return key, fraction
            end
        end
    end

    -- Floating-point rounding could (very rarely) leave us here. Falling back
    -- to the last valid option is the standard safety net.
    return lastValid, fraction
end

--------------------------------------------------------------------------------
-- Convert a weight table into percentages, so odds can be DISCLOSED to the
-- player. (Several countries and both major mobile app stores require games
-- to publish these numbers.)
--------------------------------------------------------------------------------
function LootBox.odds(weights, order)
    local total = LootBox.totalWeight(weights, order)
    local result = {}
    for _, key in ipairs(order) do
        result[key] = (total > 0) and ((weights[key] or 0) / total * 100) or 0
    end
    return result
end

--------------------------------------------------------------------------------
-- Create a new loot box "machine".
--
-- Each box keeps its OWN state (pity counter, collection, stats), so you can
-- create several boxes with different settings and compare them.
--------------------------------------------------------------------------------
function LootBox.new(catalog, settings, rng)
    local self = setmetatable({}, LootBox)
    self.settings = settings
    self.rng = rng or math.random   -- see "THE rng PARAMETER" at the top

    -- Build an index: rarity -> list of cards in that rarity.
    -- Doing this once up front means stage 2 of each roll is a quick lookup.
    self.pools = {}
    for _, rarity in ipairs(LootBox.RARITIES) do
        self.pools[rarity] = {}
    end
    for _, card in ipairs(catalog) do
        local pool = self.pools[card.rarity]
        if not pool then
            error("Card '" .. card.name .. "' has unknown rarity '" .. tostring(card.rarity) .. "'")
        end
        table.insert(pool, card)
    end

    self.catalogSize = #catalog
    self.collection = {}           -- card name -> how many copies owned
    self.packsOpened = 0
    self.packsSincePityRarity = 0  -- the pity counter
    self.pityTriggers = 0
    self.longestDrought = 0        -- most packs in a row without the pity rarity
    return self
end

--------------------------------------------------------------------------------
-- Stage 2 of the roll: pick a specific card from a rarity tier.
-- Every card inside a tier is equally likely here.
--------------------------------------------------------------------------------
function LootBox:pickCardFromTier(rarity)
    local pool = self.pools[rarity]
    if #pool == 0 then
        error("Rolled rarity '" .. rarity .. "' but there are no cards of that rarity in cards.lua")
    end
    -- Why not `math.random(1, #pool)`? In Lua 5.4 that call may quietly use
    -- MORE THAN ONE random number internally, and how many depends on #pool.
    -- That would knock different presets "out of sync" in the compare demo.
    -- One rng() call, scaled to the pool size, always uses exactly
    -- one random number, so every card always costs exactly two rolls.
    local index = math.floor(self.rng() * #pool) + 1
    return pool[index]
end

--------------------------------------------------------------------------------
-- Decide which weight table a particular slot in the pack should use.
-- Returns: weights, reason   (reason is "normal", "guaranteed", or "pity")
--------------------------------------------------------------------------------
function LootBox:weightsForSlot(slot, packHasPityRarity)
    local s = self.settings
    local isLastSlot = (slot == s.cardsPerPack)

    if isLastSlot then
        -- Pity check comes first because it is the strongest guarantee.
        -- Allow `threshold` dry packs in a row; the NEXT pack is forced.
        -- With a threshold of 10: packs 1-10 can all miss, pack 11 can't.
        if s.pity.enabled
           and not packHasPityRarity
           and self.packsSincePityRarity >= s.pity.threshold then
            return { [s.pity.rarity] = 1 }, "pity"
        end

        if s.guaranteedSlot.enabled then
            return s.guaranteedSlot.weights, "guaranteed"
        end
    end

    return s.weights, "normal"
end

--------------------------------------------------------------------------------
-- Open one pack.
--
-- Returns:
--   pack : list of { card = <card table>, roll = 0..1, slotType = string,
--                    isNew = boolean }
--   info : { pityTriggered = boolean, packNumber = number }
--------------------------------------------------------------------------------
function LootBox:openPack()
    local s = self.settings
    local pack = {}
    local packHasPityRarity = false
    local pityTriggered = false

    for slot = 1, s.cardsPerPack do
        local weights, slotType = self:weightsForSlot(slot, packHasPityRarity)
        if slotType == "pity" then pityTriggered = true end

        -- Stage 1: which rarity?
        local rarity, rollFraction = LootBox.weightedPick(weights, LootBox.RARITIES, self.rng)
        -- Stage 2: which card of that rarity?
        local card = self:pickCardFromTier(rarity)

        -- Bookkeeping: collection + "NEW!" flag.
        local isNew = (self.collection[card.name] == nil)
        self.collection[card.name] = (self.collection[card.name] or 0) + 1

        if rarity == s.pity.rarity then
            packHasPityRarity = true
        end

        table.insert(pack, {
            card     = card,
            roll     = rollFraction,
            slotType = slotType,
            isNew    = isNew,
        })
    end

    -- Update the pity counter AFTER the whole pack is opened.
    self.packsOpened = self.packsOpened + 1
    if packHasPityRarity then
        self.packsSincePityRarity = 0
    else
        self.packsSincePityRarity = self.packsSincePityRarity + 1
        if self.packsSincePityRarity > self.longestDrought then
            self.longestDrought = self.packsSincePityRarity
        end
    end
    if pityTriggered then
        self.pityTriggers = self.pityTriggers + 1
    end

    return pack, { pityTriggered = pityTriggered, packNumber = self.packsOpened }
end

--------------------------------------------------------------------------------
-- How many different cards has the player collected?
--------------------------------------------------------------------------------
function LootBox:collectionProgress()
    local owned = 0
    for _ in pairs(self.collection) do
        owned = owned + 1
    end
    return owned, self.catalogSize
end

return LootBox
