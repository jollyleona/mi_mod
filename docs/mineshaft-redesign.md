# Mines update 1.2.17

## Sigil of the Mines

The existing item ID remains `mi_mod:dungeon_sigil`, so previously obtained sigils stay compatible. Its new shaped recipe is:

```
R I R
I A I
R I R
```

- R: Redstone Dust
- I: Iron Ingot
- A: Amethyst Shard

Result: one Sigil of the Mines.

## Mineshaft room update

- The built-in Parkour room is enlarged to 21×18×25 blocks.
- Its north doorway is elevated nine blocks above the lower floor.
- The room contains a rising sequence of platforms and an upper landing that meets the raised doorway.
- The existing tunnel builder interpolates the floor and clearance between the elevated doorway and the connected room.
- Built-in editable Mirror templates receive timber support posts, beams, hanging lanterns and high corner cobwebs.
- One-time migration markers avoid repeatedly applying the new layout. Parkour templates with custom bounds are preserved.
