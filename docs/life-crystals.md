# Life and resurrection crystals (mi_mod 1.2.15)

Both items are registered by the mod and have no crafting recipes.

## Life Crystal

Item ID: `mi_mod:life_crystal`

Give one with:

```mcfunction
/give @s mi_mod:life_crystal 1
```

A living, non-spectator player can right-click to consume it and gain one remaining life. The item is not consumed if the permadeath system is inactive or the player is already at the configured maximum (`permadeath.livesPerPlayer`). Eliminated players cannot use this item.

## Resurrection Crystal

Item ID: `mi_mod:resurrection_crystal`

Give one with:

```mcfunction
/give @s mi_mod:resurrection_crystal 1
```

A living player right-clicks to open a selector containing currently connected eliminated players. Selecting a player revives that player in Survival with exactly one remaining life. The crystal is consumed only after a successful resurrection; opening or closing the selector does not consume it.

The resurrection selector currently lists online eliminated players. It does not show offline players.


## Creative inventory

All registered player-facing Mi Mod items are grouped in the dedicated creative tab named **Mi Mod - Objetos** (Spanish) / **Mi Mod Items** (English). Add new registered items to the `MI_MOD_TAB` display-items list in `MiModMod.java`.
