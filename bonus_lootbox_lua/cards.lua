--[[
================================================================================
 cards.lua  --  THE CARD CATALOG
================================================================================
 This is pure DATA: every creature that can come out of a pack.

 Note what is NOT here: there are no drop chances on individual cards.
 Each card only says which rarity TIER it belongs to. The odds live on the
 tiers (see settings.lua). This is called a "two-stage roll":

   Stage 1: roll a rarity tier using the weights   -> e.g. "Rare"
   Stage 2: pick one card from that tier at random -> e.g. "Glimmoth"

 A consequence worth discussing with students: adding a NEW Rare card does
 not change the chance of pulling *a* Rare, but it lowers the chance of
 pulling any *specific* Rare (the tier's chance is split more ways).

 All creatures are invented for this example.
================================================================================
--]]

local Cards = {
    -- name            element      rarity        hp
    -- ---- Common (6) ---------------------------------------------------------
    { name = "Puddlepup",   element = "Water",    rarity = "Common",    hp = 40  },
    { name = "Mossmunch",   element = "Grass",    rarity = "Common",    hp = 45  },
    { name = "Sparkit",     element = "Electric", rarity = "Common",    hp = 35  },
    { name = "Pebblor",     element = "Rock",     rarity = "Common",    hp = 50  },
    { name = "Fluffwing",   element = "Air",      rarity = "Common",    hp = 30  },
    { name = "Ashmouse",    element = "Fire",     rarity = "Common",    hp = 40  },

    -- ---- Uncommon (4) -------------------------------------------------------
    { name = "Torrentoad",  element = "Water",    rarity = "Uncommon",  hp = 70  },
    { name = "Thornback",   element = "Grass",    rarity = "Uncommon",  hp = 75  },
    { name = "Voltferret",  element = "Electric", rarity = "Uncommon",  hp = 65  },
    { name = "Cinderfox",   element = "Fire",     rarity = "Uncommon",  hp = 70  },

    -- ---- Rare (3) -----------------------------------------------------------
    { name = "Glimmoth",    element = "Light",    rarity = "Rare",      hp = 90  },
    { name = "Granitusk",   element = "Rock",     rarity = "Rare",      hp = 110 },
    { name = "Gustwyrm",    element = "Air",      rarity = "Rare",      hp = 95  },

    -- ---- Epic (2) -----------------------------------------------------------
    { name = "Abyssquid",   element = "Water",    rarity = "Epic",      hp = 130 },
    { name = "Blazewyrm",   element = "Fire",     rarity = "Epic",      hp = 140 },

    -- ---- Legendary (2) ------------------------------------------------------
    { name = "Solarion",    element = "Light",    rarity = "Legendary", hp = 180 },
    { name = "Nocturnyx",   element = "Shadow",   rarity = "Legendary", hp = 170 },
}

return Cards
