--[[
 conf.lua  --  LÖVE reads this file BEFORE main.lua to set up the window.
 See https://love2d.org/wiki/Config_Files for every option.
--]]
function love.conf(t)
    t.identity = "critter_cards"      -- save-folder name (screenshots etc.)
    t.version = "11.4"                -- LÖVE version this was written for (works on 11.x)
    t.window.title = "Critter Cards - a loot box pattern demo"
    t.window.width = 1280
    t.window.height = 760
    t.window.resizable = false
    t.window.msaa = 4                 -- smoother edges on circles and lines

    -- We don't use these modules, so skip loading them.
    t.modules.joystick = false
    t.modules.physics = false
end
