# Mines update 1.2.18

## Sigil of the Mines

The existing item ID remains `mi_mod:dungeon_sigil`, so previously obtained sigils stay compatible. Its shaped recipe remains:

```
R I R
I A I
R I R
```

- R: Redstone Dust
- I: Iron Ingot
- A: Amethyst Shard

Result: one Sigil of the Mines.

## Full mineshaft redesign

- All 14 built-in Mines room templates are regenerated with rough-hewn deepslate, timber support frames, overhead beams, hanging lanterns, rails in transit rooms, rubble and cobweb details.
- Existing room functions remain: ore deposits, enemy arenas, parkour, intersections, storage, lift shaft, rail gallery, cavern, smeltery and flooded gallery.
- The larger two-level Parkour room and its raised north exit remain intact.
- Built-in templates with the original dimensions are updated automatically. Room templates whose bounds were customized by the owner are preserved.

## Mirror portal template

- An editable 9×9×9 template named `portal_minas` is created in the Mirror, with a timber-and-deepslate arch, copper details, hanging lanterns, rails and a 3×4 active gate surface.
- The template is registered in the gate pool and fills only the probability percentage not already assigned to other custom gates.
- Existing custom gate templates and their configured chances are preserved.

## Sigil placement and Creative mode

- When the gate cannot fit because the footprint is obstructed or lacks solid support, the player receives an action-bar warning explaining that the area must be cleared.
- Survival cooldown remains five minutes.
- Creative mode bypasses the cooldown check and does not add a new cooldown, so Creative players can place multiple gates in succession.
