# Diagonal Doors

A door that sits diagonally in its block, with a post in each of the two opposite corners.

**Minecraft 1.21.1 · NeoForge 21.1+ · by MrRumpell · MIT**

Closed and open are two separate blocks that swap on use or on a redstone change, so the door
never lags a frame behind or falls out of sync. Twelve variants: eleven woods and iron.

## Doors

Oak (`diagonaldoors:diagonaldoor`), spruce, birch, jungle, acacia, dark oak, mangrove, cherry,
bamboo, crimson, warped, and iron.

The oak door keeps the id `diagonaldoors:diagonaldoor` from the original KubeJS version, so
worlds that used it still load.

## Using it

| What you do | What happens |
| --- | --- |
| Right-click the leaf, empty hand or not | Opens and closes. A block in your hand still opens the door; it does not get placed. |
| Sneak + right-click a **post** with a block in hand | Paints that post with that block. |
| Sneak + right-click a **post** with an empty hand | Paints it back to the door's own wood. |
| Sneak + right-click the **leaf** with an empty hand or a diagonal door | Swaps which post the door hinges on. The model does not rotate — only the hinge moves. |
| Redstone signal on or off | Opens and closes. |

**Placing:** the closed leaf faces you, so you can walk straight through the half you can see.
Hold sneak while placing and the open door ends up behind the posts instead of in front of them,
which is what you want when the doorway is on the other side.

**Iron door:** redstone only. It takes no right-clicks at all, same as the vanilla one.

## Crafting

Shapeless: one vanilla door of the same wood makes one diagonal door. An iron door makes the
iron diagonal door. They are also all in the Diagonal Doors creative tab, and each has its
recipe unlock advancement.

## Installing

1. Minecraft 1.21.1 with NeoForge 21.1 or newer.
2. Drop `DiagonalDoors-1.0.0.jar` into your `mods` folder.
3. Runs on client or server. Only the post painting needs the client, and that part is guarded.

## Building from source

```bash
python3 generate_assets.py   # blockstates, models, lang, recipes, loot tables
./build.sh                   # javac + zip, installs into the dev instance
./release.sh                 # same, and leaves release/DiagonalDoors-<version>.jar
```

`build.sh` compiles against the jars an existing NeoForge install already has, so there is no
Gradle setup and no internet needed. Point the paths at the top of the script at your own
instance to install somewhere else.

## License

MIT, see [LICENSE](LICENSE).
