--[[
================================================================================
 cli.lua  --  CRITTER CARDS, terminal version
================================================================================
 Run it from a terminal:

   lua cli.lua                       interactive menu (start here)
   lua cli.lua  open [preset] [n]    open n packs and print them
   lua cli.lua  simulate [preset] [n]  open n packs silently, print statistics
   lua cli.lua  compare              same seed, every preset, side by side

   presets: standard, stingy, generous, equal   (see settings.lua)

 File map
   settings.lua  the odds (data you are meant to change)
   cards.lua     the creatures (data)
   lootbox.lua   the engine that rolls packs (logic)
   cli.lua       this file: terminal menus and printing (presentation)
   main.lua      the LÖVE version: same engine, graphical presentation

 Keeping data, logic, and presentation in separate files is deliberate: you
 can rebalance the whole game by editing settings.lua without touching any
 code that could break.
================================================================================
--]]

-- Let `require` find the other files even when cli.lua is run from another
-- folder (e.g. `lua bonus_lootbox_lua/cli.lua`).
local scriptDir = (arg and arg[0] or ""):match("(.*[/\\])") or "./"
package.path = scriptDir .. "?.lua;" .. package.path

local Settings = require("settings")
local Cards    = require("cards")
local LootBox  = require("lootbox")

local RARITIES = LootBox.RARITIES

-- Short labels for printing. Stars give a quick visual sense of rarity.
local RARITY_LABEL = {
    Common    = "[C]     ",
    Uncommon  = "[U] *   ",
    Rare      = "[R] **  ",
    Epic      = "[E] *** ",
    Legendary = "[L] ****",
}

--==============================================================================
-- Small helpers
--==============================================================================

-- Make a shallow copy of a table, so editing the active weights never
-- changes the original preset stored in settings.lua.
local function copyTable(t)
    local c = {}
    for k, v in pairs(t) do c[k] = v end
    return c
end

-- Return preset names in alphabetical order (again: pairs() has no order).
local function presetNames()
    local names = {}
    for name in pairs(Settings.presets) do table.insert(names, name) end
    table.sort(names)
    return names
end

-- Switch the active weight table to a named preset.
local function applyPreset(name)
    local preset = Settings.presets[name]
    if not preset then
        return false
    end
    Settings.activePreset = name
    Settings.weights = copyTable(preset)
    return true
end

-- Re-seed the random number generator and build a brand new box.
-- Re-seeding with the same number replays the exact same random sequence.
local function freshBox()
    math.randomseed(Settings.seed)
    return LootBox.new(Cards, Settings)
end

-- A text "bar chart": one '#' per 2 percent.
local function bar(percent)
    return string.rep("#", math.floor(percent / 2 + 0.5))
end

local function prompt(text)
    io.write(text)
    io.flush()
    return io.read()   -- returns nil at end of input (Ctrl+D / piped input ran out)
end

--==============================================================================
-- Printing
--==============================================================================

local function printOdds()
    print()
    print(("Current odds (preset: %s)"):format(Settings.activePreset))
    print("  Rarity      Weight    Chance per card")
    local odds = LootBox.odds(Settings.weights, RARITIES)
    for _, r in ipairs(RARITIES) do
        print(("  %-10s %7s   %6.2f%%  %s"):format(
            r, tostring(Settings.weights[r] or 0), odds[r], bar(odds[r])))
    end
    print(("  Total weight: %s"):format(tostring(LootBox.totalWeight(Settings.weights, RARITIES))))

    if Settings.guaranteedSlot.enabled then
        print()
        print("  Last card in every pack uses the GUARANTEED table:")
        local g = LootBox.odds(Settings.guaranteedSlot.weights, RARITIES)
        for _, r in ipairs(RARITIES) do
            if g[r] > 0 then print(("    %-10s %6.2f%%"):format(r, g[r])) end
        end
    else
        print("  Guaranteed slot: OFF")
    end

    if Settings.pity.enabled then
        print(("  Pity timer: ON  (after %d packs without a %s, the next pack forces one)")
            :format(Settings.pity.threshold, Settings.pity.rarity))
    else
        print("  Pity timer: OFF")
    end
end

local function printPack(box, pack, info)
    print()
    print(("--- Pack #%d ---%s"):format(info.packNumber,
        info.pityTriggered and "   (PITY TIMER triggered!)" or ""))
    for i, result in ipairs(pack) do
        local c = result.card
        local tag = ""
        if result.slotType == "guaranteed" then tag = " <guaranteed slot>" end
        if result.slotType == "pity" then tag = " <PITY>" end
        print(("  %d. %s %-11s %-8s %3d HP   roll=%.3f%s%s"):format(
            i, RARITY_LABEL[c.rarity], c.name, c.element, c.hp,
            result.roll, result.isNew and "  NEW!" or "", tag))
    end
    local owned, total = box:collectionProgress()
    print(("  Collection: %d / %d   |   packs since last %s: %d")
        :format(owned, total, Settings.pity.rarity, box.packsSincePityRarity))
end

--==============================================================================
-- Modes
--==============================================================================

-- Open `n` packs silently and report what happened. With a large n, the
-- observed percentages should get very close to the expected odds (this is
-- the Law of Large Numbers in action).
local function simulate(n)
    local box = freshBox()
    local regularCounts, allCounts = {}, {}
    for _, r in ipairs(RARITIES) do regularCounts[r], allCounts[r] = 0, 0 end
    local regularSlots, allSlots = 0, 0
    local packsToFirstPity = nil

    for _ = 1, n do
        local pack = box:openPack()
        for _, result in ipairs(pack) do
            local r = result.card.rarity
            allCounts[r] = allCounts[r] + 1
            allSlots = allSlots + 1
            if result.slotType == "normal" then
                regularCounts[r] = regularCounts[r] + 1
                regularSlots = regularSlots + 1
            end
            if r == Settings.pity.rarity and not packsToFirstPity then
                packsToFirstPity = box.packsOpened
            end
        end
    end

    local expected = LootBox.odds(Settings.weights, RARITIES)
    print()
    print(("Simulated %d packs (%d cards) with preset '%s', seed %s")
        :format(n, allSlots, Settings.activePreset, tostring(Settings.seed)))
    print()
    print("Regular slots only (compare 'expected' with 'observed'):")
    print("  Rarity      Expected   Observed")
    for _, r in ipairs(RARITIES) do
        local observed = regularSlots > 0 and regularCounts[r] / regularSlots * 100 or 0
        print(("  %-10s  %7.2f%%   %7.2f%%  %s"):format(r, expected[r], observed, bar(observed)))
    end
    print()
    print("All slots (includes guaranteed + pity slots):")
    for _, r in ipairs(RARITIES) do
        print(("  %-10s %7d cards  (%6.2f%%)"):format(r, allCounts[r], allCounts[r] / allSlots * 100))
    end
    print()
    local target = Settings.pity.rarity
    print(("  Total %s cards:         %d"):format(target, allCounts[target]))
    if allCounts[target] > 0 then
        print(("  Average packs per %s:   %.1f"):format(target, n / allCounts[target]))
    end
    print(("  Pack where first %s appeared: %s"):format(target, tostring(packsToFirstPity or "never")))
    print(("  Longest drought (packs in a row without one): %d"):format(box.longestDrought))
    print(("  Pity timer fired: %d times"):format(box.pityTriggers))
    local owned, total = box:collectionProgress()
    print(("  Collection complete: %d / %d"):format(owned, total))
end

-- The key demo: same seed, different weights.
-- Because every preset starts from the same seed, every preset sees the SAME
-- sequence of random rolls. The only thing that differs is where the slice
-- boundaries are on the number line, so the same roll turns into a
-- different rarity.
local function compare(cardsToShow)
    cardsToShow = cardsToShow or 15
    local names = presetNames()
    local savedPreset = Settings.activePreset

    -- Collect the first `cardsToShow` results for each preset.
    local columns = {}
    local rolls = {}
    for _, name in ipairs(names) do
        applyPreset(name)
        local box = freshBox()
        local results = {}
        while #results < cardsToShow do
            local pack = box:openPack()
            for _, result in ipairs(pack) do
                if #results < cardsToShow then table.insert(results, result) end
            end
        end
        columns[name] = results
        -- The rolls are identical across presets; remember them once.
        if #rolls == 0 then
            for i, result in ipairs(results) do rolls[i] = result.roll end
        end
    end
    applyPreset(savedPreset)

    print()
    print(("Same seed (%s), different weight presets. Each row uses the SAME random roll.")
        :format(tostring(Settings.seed)))
    print(("Cards per pack: %d. Slot %d is the guaranteed slot: %s.")
        :format(Settings.cardsPerPack, Settings.cardsPerPack,
                Settings.guaranteedSlot.enabled and "ON" or "OFF"))
    print()
    local header = "  Card  Roll   "
    for _, name in ipairs(names) do header = header .. ("%-12s"):format(name) end
    print(header)
    print("  " .. string.rep("-", #header - 2))
    for i = 1, cardsToShow do
        local line = ("  %4d  %.3f  "):format(i, rolls[i])
        for _, name in ipairs(names) do
            line = line .. ("%-12s"):format(columns[name][i].card.rarity)
        end
        print(line)
    end
    print()
    print("Read across a row: the roll is identical, but each preset slices the")
    print("number line differently, so the same roll becomes a different rarity.")
end

--==============================================================================
-- Interactive menu
--==============================================================================

local function editWeight()
    printOdds()
    local rarity = prompt("\nWhich rarity? (e.g. Legendary): ")
    if not rarity then return end
    -- Accept any capitalization by matching against the known list.
    local match = nil
    for _, r in ipairs(RARITIES) do
        if r:lower() == rarity:lower() then match = r end
    end
    if not match then
        print("Unknown rarity.")
        return
    end
    local value = tonumber(prompt(("New weight for %s: "):format(match)) or "")
    if not value or value < 0 then
        print("Weight must be a number 0 or greater.")
        return
    end
    Settings.weights[match] = value
    Settings.activePreset = Settings.activePreset:gsub(" %(edited%)$", "") .. " (edited)"
    if LootBox.totalWeight(Settings.weights, RARITIES) <= 0 then
        print("Warning: every weight is now 0; packs cannot be opened until one is raised.")
    end
    printOdds()
end

local function choosePreset()
    local names = presetNames()
    print()
    for i, name in ipairs(names) do print(("  %d) %s"):format(i, name)) end
    local choice = tonumber(prompt("Preset number: ") or "")
    if choice and names[choice] then
        applyPreset(names[choice])
        print("Switched to '" .. names[choice] .. "'. (New box started from the seed.)")
        printOdds()
        return true
    end
    print("No change.")
    return false
end

local function menu()
    local box = freshBox()
    print("==============================================")
    print("  CRITTER CARDS  --  a loot box pattern demo")
    print("==============================================")
    printOdds()

    while true do
        print()
        print("  1) Open 1 pack          6) Simulate many packs")
        print("  2) Open 10 packs        7) Compare presets (same seed)")
        print("  3) Show odds            8) Toggle guaranteed slot / pity")
        print("  4) Switch preset        9) Change seed and restart")
        print("  5) Edit one weight      0) Quit")
        local choice = prompt("> ")
        if choice == nil or choice == "0" or choice == "q" then
            print("Bye!")
            break
        elseif choice == "1" or choice == "2" then
            local count = (choice == "1") and 1 or 10
            local ok, err = pcall(function()
                for _ = 1, count do printPack(box, box:openPack()) end
            end)
            if not ok then print("Error: " .. tostring(err)) end
        elseif choice == "3" then
            printOdds()
        elseif choice == "4" then
            if choosePreset() then box = freshBox() end
        elseif choice == "5" then
            editWeight()
            -- Note: we keep the same box, so the collection and pity counter
            -- carry over. The new odds apply from the next pack onward.
        elseif choice == "6" then
            local n = tonumber(prompt("How many packs? [10000]: ") or "") or 10000
            local ok, err = pcall(simulate, math.floor(n))
            if not ok then print("Error: " .. tostring(err)) end
        elseif choice == "7" then
            compare(15)
        elseif choice == "8" then
            local which = prompt("Toggle (g)uaranteed slot or (p)ity timer? ")
            if which == "g" then
                Settings.guaranteedSlot.enabled = not Settings.guaranteedSlot.enabled
            elseif which == "p" then
                Settings.pity.enabled = not Settings.pity.enabled
            end
            printOdds()
        elseif choice == "9" then
            local seed = tonumber(prompt("New seed (number): ") or "")
            if seed then
                Settings.seed = math.floor(seed)
                box = freshBox()
                print("Restarted with seed " .. Settings.seed .. ".")
            end
        else
            print("Please type a number from the menu.")
        end
    end
end

--==============================================================================
-- Entry point
--==============================================================================

applyPreset(Settings.startingPreset)

local command = arg[1]
if command == nil then
    menu()
elseif command == "open" or command == "simulate" then
    local presetName = arg[2] or Settings.startingPreset
    if not applyPreset(presetName) then
        print("Unknown preset '" .. presetName .. "'. Choices: " .. table.concat(presetNames(), ", "))
        os.exit(1)
    end
    if command == "open" then
        local n = tonumber(arg[3]) or 3
        local box = freshBox()
        printOdds()
        for _ = 1, n do printPack(box, box:openPack()) end
    else
        simulate(math.floor(tonumber(arg[3]) or 10000))
    end
elseif command == "compare" then
    compare(tonumber(arg[2]) or 15)
else
    print("Usage: lua cli.lua  [open|simulate [preset] [n] | compare [cards]]")
    os.exit(1)
end
