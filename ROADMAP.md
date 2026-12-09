# Port roadmap

One branch per target. `main` is the reference build. Never change a released
block id, NBT key or blockstate property name on a branch that is published.

## Status

| Target                     | Branch              | State       | Notes |
| -------------------------- | ------------------- | ----------- | ----- |
| NeoForge 1.21.1            | `main`               | released    | 1.0.0, CurseForge |
| NeoForge 1.21.4            | `neoforge-1.21.4`    | released    | 1.0.0+1.21.4 |
| Forge 1.21.1               | `forge-1.21.1`       | built       | needs a Forge 1.21.1 test instance |
| Fabric 1.21.1              | `fabric-1.21.1`      | next        | loader rewrite, assets unchanged |
| Forge 1.21.4               | `forge-1.21.4`       | later       | loader port of `neoforge-1.21.4` |
| Fabric 1.21.4              | `fabric-1.21.4`      | later       | loader rewrite, assets unchanged |
| Forge 1.20.1               | `forge-1.20.1`       | later       | old interaction API, no data components |
| Fabric 1.20.1              | `fabric-1.20.1`      | later       | both of the above |
| NeoForge 1.21.5            | `neoforge-1.21.5`    | later       | render type moves into the model JSON |
| NeoForge 1.21.6 and up     | `neoforge-1.21.6`    | later       | new rendering system, our post renderer |
| NeoForge 26.x              | `neoforge-26.x`      | later       | Java 25, calendar version numbers |

## What a port actually is

The door code is loader-neutral. Only three files know the loader:

- `DiagonalDoors.java` - registration, creative tab, client check
- `ClientSetup.java` - block entity renderer registration
- `DoorEntityTypes.java` - how the block entity type is built

Everything else is vanilla Minecraft API. A loader port rewrites those three
and leaves the shapes, the hinge maths, redstone and camo alone.

A game-version port is the opposite: the loader stays, the Minecraft API calls
move. See the commit messages on `neoforge-1.21.4` for the list of what 1.21.4
changed.

## Build routes

- **NeoForge 1.21.x** - `./build.sh`, plain `javac` against the jars in the
  MultiMC libraries folder. No Gradle needed, because NeoForge runs on Mojang's
  official names.
- **Forge 1.21.1** - `./gradlew build`, ForgeGradle 7 with the official
  mappings. The output is `build/libs/DiagonalDoorsJava-1.0.0.jar`. Forge 1.21.1
  turned out to be official-named too, but its build still needs Gradle because
  ForgeGradle fetches and patches the game.
- **Fabric** - Gradle is required. Fabric runs on intermediary names, so a
  plain `javac` build produces a jar that cannot run.

## Order, and why

1. **Forge 1.21.1** - same game version as `main`, so the game API is already
   correct. NeoForge is a fork of Forge, so the loader layer is mostly a rename.
2. **Fabric 1.21.1** - same game version again, but the loader layer is a
   rewrite rather than a rename. 1.21.1 is still the most used modded version.
3. **Forge 1.21.4 / Fabric 1.21.4** - repeats of the first two on the newer
   game version, now that its assets and API changes are known.
4. **Forge 1.20.1 / Fabric 1.20.1** - big audience, but the code needs the old
   single `use(...)` interaction, old block entity NBT, and older recipes.
5. **NeoForge 1.21.5** - small, one version up.
6. **NeoForge 1.21.6 and up** - the rendering change. Expensive once, then
   1.21.7 through 1.21.11 and 26.x follow it.
7. **26.x** - Java 25, four-part NeoForge versions, calendar version numbers.

## Release naming

Mod version stays `1.0.0` while the features do not change. The file name
carries the game version: `DiagonalDoors-1.0.0+1.21.4.jar`.
