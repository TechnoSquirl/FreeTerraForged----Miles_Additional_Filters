# Tower karst: waiting for the filter stack (Task 2.1)

These are the old Still Life add-on's karst files, moved here unchanged except for the package (`addterrain.biomes.karst`). They are
**not compiled**: they need fork-only parts of FreeTerraForged that come back with the filter stack's port (Task 2.1, worktree
`addterrain-stack`), and with the zones (phase 3) for `Giants`.

The compiled side is ready for them: `addterrain.biomes.KarstLand` (the interface) and `addterrain.biomes.KarstHook.install(...)`.
Once a `KarstLand` is installed, its biomes join the world's possible biomes and its `biome(...)` runs after our lands in every biome
pick (`OurBiomeTable.apply`). Until then `tower_karst` and `karst_valley` are in the pack but placed nowhere.

What each file needs (fork names; 2.1 decides the new ones):

| File | Needs |
|---|---|
| `KarstAddon` | The fork's `LandAddon` / `LandAddons` (register, `open(Land)`, rock, early/late chunk passes, `/ftf` name and info). Becomes the `KarstLand` to install, plus whatever 2.1's stack calls. |
| `Karst` | `TerrainStack.ClimateSource` (`regions`, `BIOME_T`, `CLIMATE_BLEND`), `StackTiles.biomeClimate()`, `Filterable` (the tile it shapes: `shape(tile)` inside StackTiles, after all filters), `LandAddon.World` (biome, hosts, mayPlace, nearest). Its `biome(...)` called `WythersPatches.at` then `KarstBiome.limit`: now `OurBiomeTable` does the first, `KarstLand.biome` the second. |
| `KarstBiome` | `ctx.filters.stackTiles().addonAt(x, z)` (the towers as built), `ctx.heightmap.applyRaw`, `TestPlots`, `BiomeDither.water`, and `Karst.karstCountryPoint` / `karstRisePoint`. |
| `KarstPasses`, `KarstFlora` | `Cell.addon` / `Cell.addonWater` (fork-only fields: where the add-on's land is), `ctx.filteredChunkCache`, `FTFBlockTags.ROCK`; run as the fork's `ChunkPasses` early and late passes. |
| `StillLifeProvinces` | The fork's rock beds (`StrataRule`, `LandAddon.Provinces`): Still Life's four province noises for the rock under the land. |
| `Giants` | The mood zones (`Themes`, `ThemeBiome`): the great trees and mushrooms of the moods. Phase 3 (zones), not 2.1. |

`WythersPatches.aside(x, z, along)` (used by `KarstBiome`) is public in the compiled `addterrain.biomes.WythersPatches`.
