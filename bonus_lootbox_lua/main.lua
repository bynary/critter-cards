--[[
================================================================================
 main.lua  --  CRITTER CARDS, LÖVE (love2d) version
================================================================================
 Run it:   love .            (from inside this folder)
           love path/to/bonus_lootbox_lua

 This file is ONLY presentation: drawing, buttons, and input. All the loot
 box logic lives in lootbox.lua, and all the odds live in settings.lua; the
 terminal version (cli.lua) uses those exact same files. Compare this file
 with cli.lua to see how one engine can sit behind two totally different
 front ends.

 How a LÖVE program is shaped
   LÖVE calls functions you define on the `love` table:
     love.load()                 once at startup
     love.update(dt)             every frame; dt = seconds since last frame
     love.draw()                 every frame, after update; draw everything
     love.keypressed(key)        when a key goes down
     love.mousepressed(x, y, b)  when a mouse button goes down
   You never call these yourself. LÖVE runs the loop for you.

 Screen layout (1280 x 760, set in conf.lua)
   +---------------------------------------------------------------+
   | header: title + tabs  [1 Open Packs] [2 Simulate] [3 Compare] |
   +-------------+-------------------------------------------------+
   | sidebar:    | main area: whatever the current tab shows       |
   | settings    |                                                 |
   +-------------+-------------------------------------------------+

 Controls
   Space        open a pack            1 / 2 / 3   switch tab
   Up / Down    pick a row (Compare)   Shift+click on a weight +/-  = 10
   Esc          quit
================================================================================
--]]

local Settings = require("settings")
local Cards    = require("cards")
local LootBox  = require("lootbox")

local RARITIES = LootBox.RARITIES

--==============================================================================
-- Layout constants and colors
--==============================================================================

local W, H      = 1280, 760
local HEADER_H  = 60
local SIDEBAR_W = 300
local MAIN_X    = SIDEBAR_W + 16
local MAIN_W    = W - MAIN_X - 16
local COMPARE_CARDS = 15           -- rows in the Compare table

-- Colors are {red, green, blue} from 0 to 1 (LÖVE 11 uses 0-1, not 0-255).
local COLORS = {
    bg          = { 0.08, 0.09, 0.13 },
    panel       = { 0.13, 0.15, 0.20 },
    panelLight  = { 0.19, 0.21, 0.28 },
    text        = { 0.93, 0.94, 0.97 },
    muted       = { 0.60, 0.63, 0.71 },
    accent      = { 0.98, 0.76, 0.26 },
    button      = { 0.23, 0.26, 0.34 },
    buttonHover = { 0.31, 0.35, 0.46 },
    danger      = { 0.95, 0.35, 0.35 },
    white       = { 1, 1, 1 },
    black       = { 0, 0, 0 },
}

local RARITY_COLOR = {
    Common    = { 0.66, 0.69, 0.74 },
    Uncommon  = { 0.38, 0.80, 0.47 },
    Rare      = { 0.32, 0.58, 0.98 },
    Epic      = { 0.70, 0.43, 0.96 },
    Legendary = { 1.00, 0.76, 0.22 },
}

-- How many stars each rarity shows (1 = Common ... 5 = Legendary).
local RARITY_RANK = {}
for i, r in ipairs(RARITIES) do RARITY_RANK[r] = i end

local ELEMENT_COLOR = {
    Water    = { 0.30, 0.62, 0.95 },
    Grass    = { 0.40, 0.78, 0.38 },
    Electric = { 0.98, 0.85, 0.25 },
    Rock     = { 0.66, 0.55, 0.42 },
    Air      = { 0.62, 0.86, 0.92 },
    Fire     = { 0.96, 0.45, 0.22 },
    Light    = { 1.00, 0.93, 0.62 },
    Shadow   = { 0.42, 0.30, 0.60 },
}

--==============================================================================
-- Game state
-- Everything that changes while the program runs lives in this one table,
-- so it's easy to see the whole "state of the world" in one place.
--==============================================================================

local game = {
    tab = "packs",          -- "packs" | "simulate" | "compare"
    time = 0,               -- seconds since start (drives animations)
    edited = false,         -- has the player changed a weight by hand?
    box = nil,              -- the LootBox for the current session
    pack = nil,             -- the most recently opened pack (for display)
    session = nil,          -- running counts for the Packs tab
    sim = nil,              -- results of the last simulation
    compare = nil,          -- results for the Compare tab
    compareRow = 1,         -- which row is selected in the Compare tab
    toast = nil,            -- short message shown at the bottom
}

local fonts = {}

--==============================================================================
-- Small helpers
--==============================================================================

local function setColor(c, alpha)
    love.graphics.setColor(c[1], c[2], c[3], alpha or 1)
end

local function clamp(v, lo, hi)
    if v < lo then return lo elseif v > hi then return hi else return v end
end

local function copyTable(t)
    local c = {}
    for k, v in pairs(t) do c[k] = v end
    return c
end

local function emptyCounts()
    local t = {}
    for _, r in ipairs(RARITIES) do t[r] = 0 end
    return t
end

-- Preset names in a stable, alphabetical order (pairs() has no order).
local function presetNames()
    local names = {}
    for name in pairs(Settings.presets) do table.insert(names, name) end
    table.sort(names)
    return names
end

-- "Legendary" -> "Legendaries", "Rare" -> "Rares"
local function plural(word)
    if word:sub(-1) == "y" then return word:sub(1, -2) .. "ies" end
    return word .. "s"
end

local function presetLabel()
    return Settings.activePreset .. (game.edited and " (edited)" or "")
end

-- Show a short message at the bottom of the screen for a few seconds.
local function toast(text, color)
    game.toast = { text = text, color = color or COLORS.accent, untilTime = game.time + 3 }
end

-- Build the random number source we hand to the engine.
--
-- love.math.newRandomGenerator(seed) gives the SAME sequence for the same
-- seed on Windows, macOS, and Linux. Plain math.random does not promise that
-- across Lua versions. The engine only needs "a function that returns a
-- number in [0, 1)", so we wrap the generator in one (see lootbox.lua).
local function makeRng(seed)
    local generator = love.math.newRandomGenerator(seed)
    return function() return generator:random() end
end

--==============================================================================
-- Tiny immediate-mode UI
--
-- Every frame, love.draw() calls button(...) for each button it wants on
-- screen. button() draws it AND remembers its rectangle in `hitAreas`.
-- When the mouse is clicked, love.mousepressed() checks those rectangles.
-- The list is cleared at the start of every draw, so buttons that aren't
-- drawn this frame can't be clicked.
--==============================================================================

local hitAreas = {}

local function mouseInside(x, y, w, h)
    local mx, my = love.mouse.getPosition()
    return mx >= x and mx < x + w and my >= y and my < y + h
end

local function addHitArea(x, y, w, h, onClick)
    table.insert(hitAreas, { x = x, y = y, w = w, h = h, onClick = onClick })
end

-- opts.active = true draws the button highlighted (e.g. selected tab)
local function button(label, x, y, w, h, onClick, opts)
    opts = opts or {}
    local hover = mouseInside(x, y, w, h)
    if opts.active then
        setColor(COLORS.accent)
    elseif hover then
        setColor(COLORS.buttonHover)
    else
        setColor(COLORS.button)
    end
    love.graphics.rectangle("fill", x, y, w, h, 6, 6)

    local font = opts.font or fonts.small
    love.graphics.setFont(font)
    setColor(opts.active and COLORS.bg or COLORS.text)
    love.graphics.printf(label, x, y + (h - font:getHeight()) / 2, w, "center")

    addHitArea(x, y, w, h, onClick)
end

local function panel(x, y, w, h, title)
    setColor(COLORS.panel)
    love.graphics.rectangle("fill", x, y, w, h, 10, 10)
    if title then
        love.graphics.setFont(fonts.medium)
        setColor(COLORS.text)
        love.graphics.print(title, x + 14, y + 10)
    end
end

local function text(str, x, y, font, color, width, align)
    love.graphics.setFont(font or fonts.body)
    setColor(color or COLORS.text)
    if width then
        love.graphics.printf(str, x, y, width, align or "left")
    else
        love.graphics.print(str, x, y)
    end
end

--==============================================================================
-- Session control
--==============================================================================

local buildCompare  -- defined further down; declared here so newSession can call it

-- Start over from the seed. Called whenever a setting changes, so the
-- current settings + seed ALWAYS fully explain what you see on screen.
local function newSession()
    game.box = LootBox.new(Cards, Settings, makeRng(Settings.seed))
    game.pack = nil
    game.session = { counts = emptyCounts(), slots = 0 }
    game.sim = nil
    game.compare = buildCompare()
end

local function applyPreset(name)
    Settings.activePreset = name
    Settings.weights = copyTable(Settings.presets[name])  -- copy: never edit the preset itself
    game.edited = false
    newSession()
end

local function changeWeight(rarity, delta)
    local old = Settings.weights[rarity] or 0
    Settings.weights[rarity] = math.max(0, old + delta)
    if LootBox.totalWeight(Settings.weights, RARITIES) <= 0 then
        Settings.weights[rarity] = old
        toast("At least one weight has to be above 0.", COLORS.danger)
        return
    end
    game.edited = true
    newSession()
end

local function changeSeed(newSeed)
    Settings.seed = newSeed
    newSession()
    toast("Seed is now " .. newSeed .. ". New session started.")
end

--==============================================================================
-- Opening packs (Packs tab)
--==============================================================================

local function openPacks(count)
    local best = nil
    local pityFired = false
    for i = 1, count do
        local pack, info = game.box:openPack()
        for _, result in ipairs(pack) do
            -- Only "normal" slots use the weights you set, so only they are
            -- fair to compare against the expected odds.
            if result.slotType == "normal" then
                local r = result.card.rarity
                game.session.counts[r] = game.session.counts[r] + 1
                game.session.slots = game.session.slots + 1
            end
            if not best or RARITY_RANK[result.card.rarity] > RARITY_RANK[best.rarity] then
                best = result.card
            end
        end
        if info.pityTriggered then pityFired = true end
        -- Only animate the pack that stays on screen (the last one).
        game.pack = { results = pack, info = info, openedAt = game.time, animate = (i == count) }
    end

    if pityFired then
        toast("Pity timer fired! The last card was forced to be " .. Settings.pity.rarity .. ".")
    elseif count > 1 then
        toast(("Opened %d packs. Best pull: %s (%s)"):format(count, best.name, best.rarity))
    end
end

--==============================================================================
-- Simulation (Simulate tab)
--==============================================================================

local function runSimulation(packCount)
    local started = love.timer.getTime()
    -- A separate box so the simulation never disturbs your Packs-tab session.
    local box = LootBox.new(Cards, Settings, makeRng(Settings.seed))
    local target = Settings.pity.rarity
    local sim = {
        packs = packCount, label = presetLabel(), seed = Settings.seed,
        regular = emptyCounts(), regularSlots = 0,
        all = emptyCounts(), allSlots = 0,
        gaps = {},        -- gaps[n] = how many times a target card came n packs after the previous one
        maxGap = 0,
    }

    for _ = 1, packCount do
        local dryPacksBefore = box.packsSincePityRarity
        local pack = box:openPack()
        local gotTarget = false
        for _, result in ipairs(pack) do
            local r = result.card.rarity
            sim.all[r] = sim.all[r] + 1
            sim.allSlots = sim.allSlots + 1
            if result.slotType == "normal" then
                sim.regular[r] = sim.regular[r] + 1
                sim.regularSlots = sim.regularSlots + 1
            end
            if r == target then gotTarget = true end
        end
        if gotTarget then
            local gap = dryPacksBefore + 1
            sim.gaps[gap] = (sim.gaps[gap] or 0) + 1
            if gap > sim.maxGap then sim.maxGap = gap end
        end
    end

    sim.longestDrought = box.longestDrought
    sim.pityTriggers = box.pityTriggers
    sim.owned, sim.catalogSize = box:collectionProgress()
    sim.seconds = love.timer.getTime() - started
    game.sim = sim
end

--==============================================================================
-- Compare (Compare tab)
-- Replays the SAME seed once per preset and records the first few cards.
--==============================================================================

function buildCompare()
    local columns = {}
    for _, name in ipairs(presetNames()) do
        table.insert(columns, { name = name, weights = Settings.presets[name] })
    end
    if game.edited then
        table.insert(columns, { name = "yours", weights = Settings.weights })
    end

    for _, col in ipairs(columns) do
        -- Same rules as the real game, but with this column's weights.
        local s = copyTable(Settings)
        s.weights = col.weights
        local box = LootBox.new(Cards, s, makeRng(Settings.seed))
        col.results = {}
        while #col.results < COMPARE_CARDS do
            local pack = box:openPack()
            for _, result in ipairs(pack) do
                if #col.results < COMPARE_CARDS then table.insert(col.results, result) end
            end
        end
    end
    return { columns = columns }
end

-- Which weight table a given result was rolled from.
local function weightsUsed(colWeights, result)
    if result.slotType == "guaranteed" then return Settings.guaranteedSlot.weights end
    if result.slotType == "pity" then return { [Settings.pity.rarity] = 1 } end
    return colWeights
end

--==============================================================================
-- Drawing: shapes
--==============================================================================

local function drawStar(cx, cy, r, color)
    setColor(color)
    -- A 5-point star drawn as 10 triangles from the center (LÖVE can't fill
    -- concave polygons directly).
    local pts = {}
    for i = 0, 9 do
        local angle = -math.pi / 2 + i * math.pi / 5
        local radius = (i % 2 == 0) and r or r * 0.45
        pts[#pts + 1] = { cx + math.cos(angle) * radius, cy + math.sin(angle) * radius }
    end
    for i = 1, 10 do
        local a, b = pts[i], pts[i % 10 + 1]
        love.graphics.polygon("fill", cx, cy, a[1], a[2], b[1], b[2])
    end
end

local function drawStars(rarity, cx, y, size)
    local n = RARITY_RANK[rarity]
    local spacing = size * 2.3
    local startX = cx - (n - 1) * spacing / 2
    for i = 1, n do
        drawStar(startX + (i - 1) * spacing, y, size, RARITY_COLOR[rarity])
    end
end

local function nameHash(s)
    local h = 0
    for i = 1, #s do h = (h * 31 + s:byte(i)) % 100003 end
    return h
end

-- Draw a little creature out of basic shapes. The element decides the color
-- and the "feature" (flames, leaf, wings...). A hash of the name adds small
-- variations so two creatures of the same element don't look identical.
local function drawCritter(card, cx, cy, r)
    local c = ELEMENT_COLOR[card.element]
    local e = card.element
    local h = nameHash(card.name)
    local lg = love.graphics
    lg.setLineWidth(math.max(1, r * 0.06))

    -- Things that go BEHIND the body
    if e == "Light" then
        setColor(c, 0.8)
        for i = 0, 11 do
            local a = i * math.pi / 6 + game.time * 0.3
            lg.line(cx + math.cos(a) * r * 1.2, cy + math.sin(a) * r * 1.2,
                    cx + math.cos(a) * r * 1.55, cy + math.sin(a) * r * 1.55)
        end
    elseif e == "Shadow" then
        setColor(c, 0.35)
        lg.circle("fill", cx, cy, r * 1.35 + math.sin(game.time * 2) * r * 0.05)
    elseif e == "Air" then
        setColor({ 0.9, 0.97, 1.0 })
        lg.ellipse("fill", cx - r * 0.95, cy - r * 0.15, r * 0.55, r * 0.28)
        lg.ellipse("fill", cx + r * 0.95, cy - r * 0.15, r * 0.55, r * 0.28)
    elseif e == "Electric" then
        setColor({ 1.0, 0.95, 0.4 })
        lg.setLineWidth(r * 0.14)
        lg.line(cx + r * 0.7, cy + r * 0.3, cx + r * 1.15, cy - r * 0.05,
                cx + r * 0.95, cy - r * 0.15, cx + r * 1.4, cy - r * 0.6)
        lg.setLineWidth(math.max(1, r * 0.06))
    end

    -- Ears: pointy or round, picked by the name hash
    setColor(c)
    if h % 2 == 0 then
        lg.polygon("fill", cx - r * 0.7, cy - r * 0.45, cx - r * 0.45, cy - r * 1.15, cx - r * 0.15, cy - r * 0.7)
        lg.polygon("fill", cx + r * 0.7, cy - r * 0.45, cx + r * 0.45, cy - r * 1.15, cx + r * 0.15, cy - r * 0.7)
    else
        lg.circle("fill", cx - r * 0.55, cy - r * 0.7, r * 0.28)
        lg.circle("fill", cx + r * 0.55, cy - r * 0.7, r * 0.28)
    end

    -- Body: rock creatures are chunky hexagons, everyone else is round
    setColor(c)
    if e == "Rock" then
        local pts = {}
        for i = 0, 5 do
            local a = i * math.pi / 3 + math.pi / 6
            pts[#pts + 1] = cx + math.cos(a) * r
            pts[#pts + 1] = cy + math.sin(a) * r * 0.9
        end
        lg.polygon("fill", pts)
    else
        lg.ellipse("fill", cx, cy, r, r * 0.88)
    end

    -- Lighter belly
    setColor({ math.min(1, c[1] + 0.25), math.min(1, c[2] + 0.25), math.min(1, c[3] + 0.25) })
    lg.ellipse("fill", cx, cy + r * 0.35, r * 0.55, r * 0.4)

    -- Eyes (Shadow critters get glowing red ones)
    local eyeGap = r * (0.3 + (h % 3) * 0.05)
    local eyeY = cy - r * 0.15
    setColor(e == "Shadow" and { 1, 0.3, 0.3 } or COLORS.white)
    lg.circle("fill", cx - eyeGap, eyeY, r * 0.2)
    lg.circle("fill", cx + eyeGap, eyeY, r * 0.2)
    if e ~= "Shadow" then
        setColor({ 0.1, 0.1, 0.15 })
        lg.circle("fill", cx - eyeGap + r * 0.05, eyeY + r * 0.03, r * 0.1)
        lg.circle("fill", cx + eyeGap + r * 0.05, eyeY + r * 0.03, r * 0.1)
    end

    -- Smile
    setColor({ 0.15, 0.12, 0.15 })
    lg.arc("line", "open", cx, cy + r * 0.1, r * 0.17, 0.3, math.pi - 0.3)

    -- Blush for the cute low-rarity critters
    if RARITY_RANK[card.rarity] <= 2 then
        setColor({ 1, 0.5, 0.6 }, 0.6)
        lg.circle("fill", cx - eyeGap - r * 0.15, cy + r * 0.12, r * 0.1)
        lg.circle("fill", cx + eyeGap + r * 0.15, cy + r * 0.12, r * 0.1)
    end

    -- Things that go ON TOP of the body
    if e == "Fire" then
        local flame = { { 1, 0.55, 0.1 }, { 1, 0.85, 0.2 }, { 1, 0.55, 0.1 } }
        for i = -1, 1 do
            local fx = cx + i * r * 0.3
            local flick = math.sin(game.time * 6 + i) * r * 0.08
            setColor(flame[i + 2])
            lg.polygon("fill", fx - r * 0.15, cy - r * 0.75, fx, cy - r * 1.25 - flick, fx + r * 0.15, cy - r * 0.75)
        end
    elseif e == "Water" then
        setColor({ 0.65, 0.85, 1.0 })
        lg.polygon("fill", cx - r * 0.15, cy - r * 0.8, cx, cy - r * 1.3, cx + r * 0.15, cy - r * 0.8)
        lg.circle("fill", cx, cy - r * 0.8, r * 0.15)
    elseif e == "Grass" then
        setColor({ 0.25, 0.6, 0.25 })
        lg.push()
        lg.translate(cx + r * 0.1, cy - r * 0.95)
        lg.rotate(0.5)
        lg.ellipse("fill", 0, 0, r * 0.15, r * 0.35)
        lg.pop()
    elseif e == "Rock" then
        setColor({ 0.5, 0.45, 0.4 })
        lg.circle("fill", cx - r * 0.5, cy - r * 0.55, r * 0.13)
        lg.circle("fill", cx + r * 0.6, cy - r * 0.35, r * 0.1)
    end

    -- Legendaries wear a crown
    if card.rarity == "Legendary" then
        setColor(RARITY_COLOR.Legendary)
        local top = cy - r * 1.0
        lg.polygon("fill", cx - r * 0.35, top, cx - r * 0.35, top - r * 0.3, cx - r * 0.17, top - r * 0.12,
                   cx, top - r * 0.38, cx + r * 0.17, top - r * 0.12, cx + r * 0.35, top - r * 0.3, cx + r * 0.35, top)
    end
    lg.setLineWidth(1)
end

--==============================================================================
-- Drawing: cards
--==============================================================================

local function drawCardBack(x, y, w, h)
    setColor({ 0.17, 0.22, 0.42 })
    love.graphics.rectangle("fill", x, y, w, h, 10, 10)
    setColor({ 0.35, 0.45, 0.8 })
    love.graphics.setLineWidth(3)
    love.graphics.rectangle("line", x + 8, y + 8, w - 16, h - 16, 8, 8)
    -- a diamond and a question mark
    local cx, cy = x + w / 2, y + h / 2
    love.graphics.polygon("line", cx, cy - 44, cx + 32, cy, cx, cy + 44, cx - 32, cy)
    love.graphics.setLineWidth(1)
    text("?", x, cy - fonts.big:getHeight() / 2, fonts.big, { 0.55, 0.65, 1 }, w, "center")
end

local function drawCardFront(result, x, y, w, h)
    local card = result.card
    local rc = RARITY_COLOR[card.rarity]
    local rank = RARITY_RANK[card.rarity]

    setColor(COLORS.panelLight)
    love.graphics.rectangle("fill", x, y, w, h, 10, 10)
    setColor(rc)
    love.graphics.setLineWidth(1 + rank)
    love.graphics.rectangle("line", x, y, w, h, 10, 10)
    love.graphics.setLineWidth(1)

    -- name
    text(card.name, x, y + 10, fonts.medium, COLORS.text, w, "center")

    -- art window, tinted by element
    local ax, ay, aw, ah = x + 10, y + 38, w - 20, h * 0.44
    setColor(ELEMENT_COLOR[card.element], 0.2)
    love.graphics.rectangle("fill", ax, ay, aw, ah, 6, 6)
    drawCritter(card, ax + aw / 2, ay + ah / 2 + 8, math.min(aw, ah) * 0.3)

    -- rarity, stars, element, HP
    local infoY = ay + ah + 8
    text(card.rarity, x, infoY, fonts.small, rc, w, "center")
    drawStars(card.rarity, x + w / 2, infoY + 28, 6)
    text(card.element .. "   " .. card.hp .. " HP", x, infoY + 42, fonts.small, COLORS.muted, w, "center")

    if result.isNew then
        setColor(COLORS.danger)
        love.graphics.rectangle("fill", x + w - 50, y - 8, 50, 20, 6, 6)
        text("NEW!", x + w - 50, y - 6, fonts.tiny, COLORS.white, 50, "center")
    end
end

-- progress: 0 = face down, 1 = fully revealed. In between, the card squashes
-- horizontally to look like it's flipping over.
local function drawCard(result, x, y, w, h, progress)
    local cx = x + w / 2
    local rank = RARITY_RANK[result.card.rarity]

    -- Rare+ cards glow once revealed; Legendary gets spinning light rays too.
    if progress >= 1 and rank >= 3 then
        local pulse = 0.5 + 0.5 * math.sin(game.time * 3)
        if rank == 5 then
            setColor(RARITY_COLOR.Legendary, 0.18)
            local cy = y + h / 2
            for i = 0, 11 do
                local a = i * math.pi / 6 + game.time * 0.6
                love.graphics.polygon("fill", cx, cy,
                    cx + math.cos(a - 0.12) * h * 0.85, cy + math.sin(a - 0.12) * h * 0.85,
                    cx + math.cos(a + 0.12) * h * 0.85, cy + math.sin(a + 0.12) * h * 0.85)
            end
        end
        setColor(RARITY_COLOR[result.card.rarity], 0.15 + 0.15 * pulse * (rank - 2) / 3)
        love.graphics.rectangle("fill", x - 7, y - 7, w + 14, h + 14, 14, 14)
    end

    local scaleX, showFront
    if progress < 0.5 then
        scaleX, showFront = 1 - progress * 2, false
    else
        scaleX, showFront = progress * 2 - 1, true
    end

    love.graphics.push()
    love.graphics.translate(cx, y)
    love.graphics.scale(math.max(scaleX, 0.02), 1)
    if showFront then
        drawCardFront(result, -w / 2, 0, w, h)
    else
        drawCardBack(-w / 2, 0, w, h)
    end
    love.graphics.pop()
end

-- A small card for the collection grid.
local function drawMiniCard(card, count, x, y, w, h)
    if count > 0 then
        setColor(COLORS.panelLight)
        love.graphics.rectangle("fill", x, y, w, h, 5, 5)
        setColor(RARITY_COLOR[card.rarity])
        love.graphics.setLineWidth(2)
        love.graphics.rectangle("line", x, y, w, h, 5, 5)
        love.graphics.setLineWidth(1)
        drawCritter(card, x + w / 2, y + h * 0.45, w * 0.24)
        text("x" .. count, x, y + h - 15, fonts.tiny, COLORS.text, w - 4, "right")
    else
        setColor(COLORS.bg)
        love.graphics.rectangle("fill", x, y, w, h, 5, 5)
        setColor(COLORS.button)
        love.graphics.rectangle("line", x, y, w, h, 5, 5)
        text("?", x, y + h / 2 - 9, fonts.medium, COLORS.button, w, "center")
    end
end

--==============================================================================
-- Drawing: the "number line" (the most important picture in this demo)
--
-- Each rarity gets a slice as wide as its weight. A roll is a point on the
-- line; whatever slice it lands in is what you get. See weightedPick() in
-- lootbox.lua for the same idea in code.
--==============================================================================

local function drawNumberLine(weights, x, y, w, h, marker)
    local total = LootBox.totalWeight(weights, RARITIES)
    setColor(COLORS.bg)
    love.graphics.rectangle("fill", x, y, w, h)
    if total <= 0 then return end

    love.graphics.setFont(fonts.tiny)
    local fh = fonts.tiny:getHeight()
    local cursor = x
    for _, r in ipairs(RARITIES) do
        local weight = weights[r] or 0
        if weight > 0 then
            local segW = weight / total * w
            setColor(RARITY_COLOR[r])
            love.graphics.rectangle("fill", cursor, y, segW, h)
            setColor(COLORS.bg)
            love.graphics.line(cursor, y, cursor, y + h)
            -- Write the name if it fits, otherwise just the first letter.
            local label = nil
            if segW > fonts.tiny:getWidth(r) + 6 then
                label = r
            elseif segW > fonts.tiny:getWidth(r:sub(1, 1)) + 3 then
                label = r:sub(1, 1)
            end
            if label then
                love.graphics.printf(label, cursor, y + (h - fh) / 2, segW, "center")
            end
            cursor = cursor + segW
        end
    end

    if marker then
        local mx = x + marker * w
        setColor(COLORS.white)
        love.graphics.setLineWidth(3)
        love.graphics.line(mx, y - 4, mx, y + h + 4)
        love.graphics.setLineWidth(1)
        love.graphics.polygon("fill", mx - 6, y - 10, mx + 6, y - 10, mx, y - 2)
    end
end

--==============================================================================
-- Header and sidebar
--==============================================================================

local function drawHeader()
    setColor(COLORS.panel)
    love.graphics.rectangle("fill", 0, 0, W, HEADER_H)
    text("CRITTER CARDS", 18, 10, fonts.big, COLORS.accent)
    text("a loot box pattern demo", 20, 40, fonts.tiny, COLORS.muted)

    local tabs = { { "packs", "1  Open Packs" }, { "simulate", "2  Simulate" }, { "compare", "3  Compare" } }
    for i, t in ipairs(tabs) do
        local id = t[1]
        button(t[2], MAIN_X + (i - 1) * 160, 12, 150, 36, function() game.tab = id end,
               { active = game.tab == id, font = fonts.body })
    end
    text("preset: " .. presetLabel() .. "    seed: " .. Settings.seed,
         MAIN_X + 490, 22, fonts.small, COLORS.muted, MAIN_W - 490, "right")
end

local function drawToggle(label, x, y, isOn, onClick)
    text(label, x, y + 6, fonts.small, COLORS.text)
    button(isOn and "ON" or "OFF", x + 196, y, 64, 28, onClick, { active = isOn })
end

local function drawSidebar()
    local x, w = 12, SIDEBAR_W - 24
    setColor(COLORS.panel)
    love.graphics.rectangle("fill", 0, HEADER_H, SIDEBAR_W, H - HEADER_H)

    -- Presets
    local y = HEADER_H + 12
    text("PRESET", x, y, fonts.tiny, COLORS.muted)
    for i, name in ipairs(presetNames()) do
        local col, row = (i - 1) % 2, math.floor((i - 1) / 2)
        button(name, x + col * (w / 2 + 2), y + 18 + row * 34, w / 2 - 2, 30,
               function()
                   applyPreset(name)
                   toast("Switched to '" .. name .. "'. New session started from the seed.")
               end,
               { active = (Settings.activePreset == name and not game.edited) })
    end

    -- Weights
    y = y + 100
    text("WEIGHTS  (relative, not %)", x, y, fonts.tiny, COLORS.muted)
    drawNumberLine(Settings.weights, x, y + 20, w, 22)
    local odds = LootBox.odds(Settings.weights, RARITIES)
    local shift = love.keyboard.isDown("lshift", "rshift")
    local step = shift and 10 or 1
    for i, r in ipairs(RARITIES) do
        local ry = y + 54 + (i - 1) * 34
        setColor(RARITY_COLOR[r])
        love.graphics.rectangle("fill", x, ry + 6, 12, 16, 3, 3)
        text(r, x + 18, ry + 6, fonts.small)
        text(("%.1f%%"):format(odds[r]), x + 92, ry + 6, fonts.small, COLORS.muted, 58, "right")
        button("-", x + 160, ry, 28, 28, function() changeWeight(r, -step) end)
        text(tostring(Settings.weights[r] or 0), x + 188, ry + 6, fonts.small, COLORS.text, 44, "center")
        button("+", x + 232, ry, 28, 28, function() changeWeight(r, step) end)
    end
    text("Hold Shift to change by 10", x, y + 226, fonts.tiny, COLORS.muted)

    -- Rules
    y = y + 252
    text("RULES", x, y, fonts.tiny, COLORS.muted)
    drawToggle("Guaranteed last card", x, y + 18, Settings.guaranteedSlot.enabled, function()
        Settings.guaranteedSlot.enabled = not Settings.guaranteedSlot.enabled
        newSession()
    end)
    drawToggle("Pity timer", x, y + 52, Settings.pity.enabled, function()
        Settings.pity.enabled = not Settings.pity.enabled
        newSession()
    end)
    text("Pity after", x, y + 92, fonts.small)
    button("-", x + 160, y + 86, 28, 28, function()
        Settings.pity.threshold = clamp(Settings.pity.threshold - 1, 1, 99); newSession()
    end)
    text(tostring(Settings.pity.threshold), x + 188, y + 92, fonts.small, COLORS.text, 44, "center")
    button("+", x + 232, y + 86, 28, 28, function()
        Settings.pity.threshold = clamp(Settings.pity.threshold + 1, 1, 99); newSession()
    end)

    -- Seed
    y = y + 130
    text("SEED", x, y, fonts.tiny, COLORS.muted)
    button("-", x, y + 18, 28, 28, function() changeSeed(Settings.seed - 1) end)
    text(tostring(Settings.seed), x + 28, y + 24, fonts.small, COLORS.text, 70, "center")
    button("+", x + 98, y + 18, 28, 28, function() changeSeed(Settings.seed + 1) end)
    button("Random seed", x + 136, y + 18, 124, 28, function() changeSeed(love.math.random(1, 99999)) end)

    text("Changing any setting starts a fresh session from the seed, so the same settings always give the same packs.",
         x, y + 58, fonts.tiny, COLORS.muted, w)
end

--==============================================================================
-- Tab: Open Packs
--==============================================================================

local function drawPacksTab()
    local top = HEADER_H + 12
    button("Open Pack  (Space)", MAIN_X, top, 200, 38, function() openPacks(1) end, { font = fonts.body })
    button("Open 10 Packs", MAIN_X + 212, top, 160, 38, function() openPacks(10) end, { font = fonts.body })
    text(("Packs opened: %d"):format(game.box.packsOpened), MAIN_X + 390, top + 10, fonts.body, COLORS.muted)

    -- The cards
    local n = Settings.cardsPerPack
    local gap = 18
    local cardW = math.min(170, (MAIN_W - (n - 1) * gap) / n)
    local cardH = cardW * 1.38
    local rowW = n * cardW + (n - 1) * gap
    local startX = MAIN_X + (MAIN_W - rowW) / 2
    local cardY = top + 60

    if not game.pack then
        setColor(COLORS.panel)
        love.graphics.rectangle("fill", MAIN_X, cardY, MAIN_W, cardH, 10, 10)
        text("Press SPACE or click Open Pack", MAIN_X, cardY + cardH / 2 - 26, fonts.big, COLORS.muted, MAIN_W, "center")
        text("Each pack has " .. n .. " cards.", MAIN_X, cardY + cardH / 2 + 14, fonts.body, COLORS.muted, MAIN_W, "center")
    else
        for i, result in ipairs(game.pack.results) do
            local x = startX + (i - 1) * (cardW + gap)
            -- Cards flip one after another, 0.18 s apart, each taking 0.35 s.
            local progress = 1
            if game.pack.animate then
                progress = clamp((game.time - game.pack.openedAt - (i - 1) * 0.18) / 0.35, 0, 1)
            end
            drawCard(result, x, cardY, cardW, cardH, progress)
            if progress >= 1 then
                local note = ("roll %.3f"):format(result.roll)
                if result.slotType == "guaranteed" then note = note .. "  guaranteed" end
                if result.slotType == "pity" then note = note .. "  PITY" end
                text(note, x - 10, cardY + cardH + 10, fonts.tiny,
                     result.slotType == "normal" and COLORS.muted or COLORS.accent, cardW + 20, "center")
            end
        end
    end

    -- Bottom left: this session's results vs the expected odds
    local py = cardY + cardH + 36
    local ph = H - py - 12
    local leftW = 460
    panel(MAIN_X, py, leftW, ph, "This session vs expected")
    text("regular slots only: " .. game.session.slots .. " cards", MAIN_X + 14, py + 34, fonts.tiny, COLORS.muted)
    local odds = LootBox.odds(Settings.weights, RARITIES)
    local barX, barW = MAIN_X + 110, leftW - 200
    for i, r in ipairs(RARITIES) do
        local ry = py + 58 + (i - 1) * 46
        local observed = game.session.slots > 0 and game.session.counts[r] / game.session.slots * 100 or 0
        text(r, MAIN_X + 14, ry + 6, fonts.small, RARITY_COLOR[r])
        -- expected: hollow bar; observed: solid bar
        setColor(COLORS.muted)
        love.graphics.rectangle("line", barX, ry, barW * odds[r] / 100, 12)
        setColor(RARITY_COLOR[r])
        love.graphics.rectangle("fill", barX, ry + 16, barW * observed / 100, 12)
        text(("exp %5.1f%%"):format(odds[r]), barX + barW + 8, ry - 2, fonts.tiny, COLORS.muted)
        text(("got %5.1f%%"):format(observed), barX + barW + 8, ry + 14, fonts.tiny, COLORS.text)
    end

    -- Bottom right: pity meter and collection
    local rx, rw = MAIN_X + leftW + 16, MAIN_W - leftW - 16
    panel(rx, py, rw, ph, "Pity meter & collection")
    local dry = game.box.packsSincePityRarity
    if Settings.pity.enabled then
        local t = Settings.pity.threshold
        text(("Packs in a row without a %s: %d   (guaranteed on pack %d)"):format(Settings.pity.rarity, dry, t + 1),
             rx + 14, py + 40, fonts.small, COLORS.text)
        setColor(COLORS.bg)
        love.graphics.rectangle("fill", rx + 14, py + 64, rw - 28, 14, 7, 7)
        local fillW = (rw - 28) * clamp(dry / t, 0, 1)
        if fillW >= 14 then   -- rounded corners need at least 2 x radius of width
            setColor(RARITY_COLOR.Legendary)
            love.graphics.rectangle("fill", rx + 14, py + 64, fillW, 14, 7, 7)
        elseif fillW > 0 then
            setColor(RARITY_COLOR.Legendary)
            love.graphics.circle("fill", rx + 21, py + 71, 7)
        end
    else
        text(("Pity timer OFF. Packs in a row without a %s: %d"):format(Settings.pity.rarity, dry),
             rx + 14, py + 40, fonts.small, COLORS.text)
        text("Nothing limits how long a bad streak can last.", rx + 14, py + 62, fonts.small, COLORS.danger)
    end

    local owned, total = game.box:collectionProgress()
    text(("Collection: %d / %d"):format(owned, total), rx + 14, py + 94, fonts.small, COLORS.text)
    local cols = 9
    local mGap = 6
    local mW = (rw - 28 - (cols - 1) * mGap) / cols
    local mH = mW * 1.3
    for i, card in ipairs(Cards) do
        local col, row = (i - 1) % cols, math.floor((i - 1) / cols)
        drawMiniCard(card, game.box.collection[card.name] or 0,
                     rx + 14 + col * (mW + mGap), py + 120 + row * (mH + mGap), mW, mH)
    end
end

--==============================================================================
-- Tab: Simulate
--==============================================================================

local function drawSimulateTab()
    local top = HEADER_H + 12
    text("Run:", MAIN_X, top + 10, fonts.body)
    local sizes = { 1000, 10000, 100000 }
    local labels = { "1,000 packs", "10,000 packs", "100,000 packs" }
    for i, n in ipairs(sizes) do
        button(labels[i], MAIN_X + 46 + (i - 1) * 150, top, 140, 38, function() runSimulation(n) end, { font = fonts.body })
    end
    text("Opens packs instantly with the current settings and seed, then compares what happened with what the weights predict.",
         MAIN_X + 520, top, fonts.tiny, COLORS.muted, MAIN_W - 520)

    local sim = game.sim
    if not sim then
        panel(MAIN_X, top + 56, MAIN_W, H - top - 68)
        text("Pick a size above to run a simulation.", MAIN_X, H / 2 - 20, fonts.big, COLORS.muted, MAIN_W, "center")
        text("Tip: try 'stingy', then turn the pity timer OFF and run it again.", MAIN_X, H / 2 + 20, fonts.body, COLORS.muted, MAIN_W, "center")
        return
    end

    -- Expected vs observed
    local py, ph = top + 56, 250
    local lw = 520
    panel(MAIN_X, py, lw, ph, "Expected vs observed (regular slots)")
    local odds = LootBox.odds(Settings.weights, RARITIES)
    local barX, barW = MAIN_X + 110, lw - 230
    for i, r in ipairs(RARITIES) do
        local ry = py + 46 + (i - 1) * 40
        local observed = sim.regularSlots > 0 and sim.regular[r] / sim.regularSlots * 100 or 0
        text(r, MAIN_X + 14, ry + 6, fonts.small, RARITY_COLOR[r])
        setColor(COLORS.muted)
        love.graphics.rectangle("line", barX, ry, barW * odds[r] / 100, 11)
        setColor(RARITY_COLOR[r])
        love.graphics.rectangle("fill", barX, ry + 15, barW * observed / 100, 11)
        text(("expected %6.2f%%"):format(odds[r]), barX + barW + 10, ry - 2, fonts.tiny, COLORS.muted)
        text(("observed %6.2f%%"):format(observed), barX + barW + 10, ry + 13, fonts.tiny, COLORS.text)
    end

    -- Summary numbers
    local rx, rw = MAIN_X + lw + 16, MAIN_W - lw - 16
    panel(rx, py, rw, ph, "Results")
    local target = Settings.pity.rarity
    local lines = {
        { "Preset / seed", sim.label .. " / " .. sim.seed },
        { "Packs (cards)", ("%d  (%d)"):format(sim.packs, sim.allSlots) },
        { target .. " cards", tostring(sim.all[target]) },
        { "Avg packs per " .. target, sim.all[target] > 0 and ("%.1f"):format(sim.packs / sim.all[target]) or "-" },
        { "Longest drought", sim.longestDrought .. " packs in a row" },
        { "Pity timer fired", sim.pityTriggers .. " times" },
        { "Collection", sim.owned .. " / " .. sim.catalogSize },
        { "Time taken", ("%.3f s"):format(sim.seconds) },
    }
    for i, line in ipairs(lines) do
        text(line[1], rx + 14, py + 40 + (i - 1) * 25, fonts.small, COLORS.muted)
        text(line[2], rx + 14, py + 40 + (i - 1) * 25, fonts.small, COLORS.text, rw - 28, "right")
    end

    -- Histogram: how many packs between one target card and the next?
    local hy = py + ph + 16
    local hh = H - hy - 12
    panel(MAIN_X, hy, MAIN_W, hh, "Packs between " .. plural(target))
    local maxBins = 60
    local bins = clamp(math.max(sim.maxGap, Settings.pity.enabled and Settings.pity.threshold + 1 or 1), 1, maxBins)
    local counts, maxCount = {}, 0
    for gap, count in pairs(sim.gaps) do
        local b = math.min(gap, bins)            -- anything past the last bin piles into it
        counts[b] = (counts[b] or 0) + count
    end
    for b = 1, bins do maxCount = math.max(maxCount, counts[b] or 0) end

    local cx, cy, cw, ch = MAIN_X + 50, hy + 56, MAIN_W - 80, hh - 110
    if maxCount == 0 then
        text("No " .. target .. " cards appeared in this run.", MAIN_X, cy + ch / 2, fonts.body, COLORS.muted, MAIN_W, "center")
        return
    end
    local bw = cw / bins
    setColor(COLORS.muted)
    love.graphics.line(cx, cy + ch, cx + cw, cy + ch)
    text(tostring(maxCount), MAIN_X + 8, cy - 6, fonts.tiny, COLORS.muted, 38, "right")
    text("0", MAIN_X + 8, cy + ch - 8, fonts.tiny, COLORS.muted, 38, "right")
    for b = 1, bins do
        local count = counts[b] or 0
        local bh = ch * count / maxCount
        setColor(RARITY_COLOR.Legendary)
        love.graphics.rectangle("fill", cx + (b - 1) * bw + 1, cy + ch - bh, math.max(bw - 2, 1), bh)
        if b == 1 or b % 5 == 0 or b == bins then
            local label = (b == bins and sim.maxGap > bins) and (b .. "+") or tostring(b)
            text(label, cx + (b - 1) * bw - 10, cy + ch + 4, fonts.tiny, COLORS.muted, bw + 20, "center")
        end
    end

    local caption
    if Settings.pity.enabled then
        local forced = Settings.pity.threshold + 1    -- the pack the pity timer forces
        local px = cx + (forced - 0.5) * bw
        setColor(COLORS.danger)
        love.graphics.setLineWidth(2)
        for dy = 0, ch, 10 do love.graphics.line(px, cy + dy, px, cy + math.min(dy + 5, ch)) end
        love.graphics.setLineWidth(1)
        text("pity", px + 4, cy, fonts.tiny, COLORS.danger)
        caption = ("The pity timer caps the wait at %d packs, so nothing can land right of the red line. The bar at %d is the pity timer catching unlucky streaks.")
            :format(forced, forced)
    else
        caption = "Pity timer is OFF: the tail stretches as far as luck takes it. Each bar is shorter than the one before because a longer streak needs more misses in a row."
    end
    text("Packs since the previous " .. target .. " (1 = back-to-back packs)", cx, cy + ch + 20, fonts.tiny, COLORS.muted, cw, "center")
    text(caption, MAIN_X + 14, hy + 34, fonts.tiny, COLORS.text, MAIN_W - 28)
end

--==============================================================================
-- Tab: Compare
--==============================================================================

local function drawCompareTab()
    local top = HEADER_H + 12
    local columns = game.compare.columns
    local row = game.compareRow

    text("Same seed, different weights", MAIN_X, top, fonts.medium)
    text(("Every column replays seed %d, so row %d uses the SAME random roll in every column. Only the slices on the number line differ. Click a row (or press Up/Down) to move the white marker.")
            :format(Settings.seed, row),
         MAIN_X, top + 26, fonts.small, COLORS.muted, MAIN_W)

    -- Number lines for the selected row
    local roll = columns[1].results[row].roll
    local slotType = columns[1].results[row].slotType
    local note = ""
    if slotType == "guaranteed" then note = "   (guaranteed slot: every column uses the guaranteed table)" end
    if slotType == "pity" then note = "   (pity slot: forced)" end
    text(("Card #%d   roll = %.3f%s"):format(row, roll, note), MAIN_X, top + 70, fonts.body, COLORS.accent)

    local lineY = top + 106
    for i, col in ipairs(columns) do
        local y = lineY + (i - 1) * 38
        local result = col.results[row]
        text(col.name, MAIN_X, y + 5, fonts.small, COLORS.text)
        drawNumberLine(weightsUsed(col.weights, result), MAIN_X + 100, y, MAIN_W - 230, 24, result.roll)
        text("-> " .. result.card.rarity, MAIN_X + MAIN_W - 120, y + 4, fonts.small, RARITY_COLOR[result.card.rarity])
    end

    -- Table of the first COMPARE_CARDS cards
    local ty = lineY + #columns * 38 + 8
    local rowH = math.min(22, (H - ty - 40) / COMPARE_CARDS)
    local fixedW = 200
    local colW = (MAIN_W - fixedW) / #columns
    text("Card", MAIN_X + 8, ty, fonts.tiny, COLORS.muted)
    text("Roll", MAIN_X + 60, ty, fonts.tiny, COLORS.muted)
    text("Slot", MAIN_X + 120, ty, fonts.tiny, COLORS.muted)
    for i, col in ipairs(columns) do
        text(col.name, MAIN_X + fixedW + (i - 1) * colW, ty, fonts.tiny, COLORS.muted, colW - 6, "center")
    end
    for r = 1, COMPARE_CARDS do
        local y = ty + 18 + (r - 1) * rowH
        local first = columns[1].results[r]
        if r == row then
            setColor(COLORS.panelLight)
            love.graphics.rectangle("fill", MAIN_X, y, MAIN_W, rowH, 4, 4)
        elseif mouseInside(MAIN_X, y, MAIN_W, rowH) then
            setColor(COLORS.panel)
            love.graphics.rectangle("fill", MAIN_X, y, MAIN_W, rowH, 4, 4)
        end
        addHitArea(MAIN_X, y, MAIN_W, rowH, function() game.compareRow = r end)
        text(tostring(r), MAIN_X + 8, y + 3, fonts.tiny)
        text(("%.3f"):format(first.roll), MAIN_X + 60, y + 3, fonts.tiny)
        text(first.slotType == "normal" and "" or first.slotType, MAIN_X + 120, y + 3, fonts.tiny, COLORS.accent)
        for i, col in ipairs(columns) do
            local rarity = col.results[r].card.rarity
            local cx = MAIN_X + fixedW + (i - 1) * colW
            setColor(RARITY_COLOR[rarity])
            love.graphics.rectangle("fill", cx + 3, y + 2, colW - 12, rowH - 4, 4, 4)
            text(rarity, cx + 3, y + 3, fonts.tiny, COLORS.bg, colW - 12, "center")
        end
    end
end

--==============================================================================
-- LÖVE callbacks
--==============================================================================

function love.load()
    love.graphics.setBackgroundColor(COLORS.bg)
    fonts.tiny   = love.graphics.newFont(11)
    fonts.small  = love.graphics.newFont(13)
    fonts.body   = love.graphics.newFont(15)
    fonts.medium = love.graphics.newFont(18)
    fonts.big    = love.graphics.newFont(28)

    applyPreset(Settings.startingPreset)
end

function love.update(dt)
    game.time = game.time + dt
    if game.toast and game.time > game.toast.untilTime then
        game.toast = nil
    end
end

function love.draw()
    hitAreas = {}   -- rebuilt every frame by button() / addHitArea()

    drawHeader()
    drawSidebar()
    if game.tab == "packs" then
        drawPacksTab()
    elseif game.tab == "simulate" then
        drawSimulateTab()
    else
        drawCompareTab()
    end

    if game.toast then
        love.graphics.setFont(fonts.body)
        local tw = fonts.body:getWidth(game.toast.text) + 40
        local tx = MAIN_X + (MAIN_W - tw) / 2
        setColor(COLORS.black, 0.85)
        love.graphics.rectangle("fill", tx, H - 54, tw, 36, 8, 8)
        text(game.toast.text, tx, H - 45, fonts.body, game.toast.color, tw, "center")
    end
end

function love.mousepressed(x, y, mouseButton)
    if mouseButton ~= 1 then return end
    -- Check from last to first, so something drawn on top wins.
    for i = #hitAreas, 1, -1 do
        local a = hitAreas[i]
        if x >= a.x and x < a.x + a.w and y >= a.y and y < a.y + a.h then
            a.onClick()
            return
        end
    end
end

function love.keypressed(key)
    if key == "escape" then
        love.event.quit()
    elseif key == "space" then
        game.tab = "packs"
        openPacks(1)
    elseif key == "1" then
        game.tab = "packs"
    elseif key == "2" then
        game.tab = "simulate"
    elseif key == "3" then
        game.tab = "compare"
    elseif key == "up" and game.tab == "compare" then
        game.compareRow = clamp(game.compareRow - 1, 1, COMPARE_CARDS)
    elseif key == "down" and game.tab == "compare" then
        game.compareRow = clamp(game.compareRow + 1, 1, COMPARE_CARDS)
    end
end
