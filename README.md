# Miles's Additional Filters

A NeoForge 1.21.1 mod ("Additional Terrain", mod id `additional_terrain`) that plugs into
[FreeTerraForged](https://github.com/ETcodehome/FreeTerraForged) (FTF) and adds terrain types, coasts, sea floors, biomes and fixes,
without changing FTF itself. Every hook is a mixin that fails soft: if FTF changes and a hook no longer fits, only that feature
switches off and the game goes on.

Please note that this project makes use of AI code due to various QOL and saving me headaches, TYVM.

**Contents:** [Install](#install) · [What you get by default](#what-you-get-by-default) · [Coasts](#coasts) · [Under water](#under-water) ·
[Terrain types](#terrain-types) · [Biomes](#biomes) · [Fixes](#fixes) · [Customize](#customize) · [Commands](#commands) ·
[The filters](#the-filters) · [Not active yet](#not-active-yet) · [Building](#building)

## Install

| | |
|---|---|
| **Needed** | Minecraft 1.21.1, NeoForge 21.1 or newer, FreeTerraForged **1.0.0090 or newer** (made with 1.0.0106) |
| **Optional** | Still Life **and** Nature's Spirit, together, for our biomes and karst. Lifeforged lets glaciers follow the climate Still Life's biomes have. |

Build the jar ([Building](#building)) and put it in `mods` beside FTF's. Nothing changes in worlds you already have: a world keeps the
settings it was made with, and one made without this mod stays plain FTF.

## What you get by default

- **A new single-player FTF world** gets everything on this page switched on, with every slider at 1, overhangs up to 8 blocks and Coast Variation at 0.5.
  That is so whether or not you open FTF's customizer.
- **A new world on a dedicated server** stays plain FTF. Start the server with `-Dadditional_terrain.defaultsOnServer=true` for the same
  defaults, or copy in the settings pack of a single-player world ([Settings in files](#settings-in-files)).
- **Re-Create** starts from the old world's settings. A world that had none gets the defaults.

Everything follows from the world seed: the same seed, settings and versions give the same land.

### How to read the spawn rules

- Heights are blocks above sea level.
- "Square" means the land is divided into squares of that size, and each square gets at most one try. The chance is for a square that has a fitting place at all.
- Climate numbers run from -1 (arctic) to 1 (tropical).
- "Slider 0 = none" means you can switch that one thing off and keep the rest.

## Coasts

Switch: **Additional Features > Additional Coasts**. Sliders are on the same page and run from 0 to the number given; 1 is normal.

### Cliffs

| Feature | Where and when it appears | Customize |
|---|---|---|
| **Cliff coasts** | In patches a few hundred blocks across, chosen by noise, and along part of the coasts where land 60 or higher lies within 88 blocks of the shore. The land behind must be high enough: most cliffs stand 12 to 26 high, and up to 70 along a few grand stretches. Lower land stays a beach. Land is only cut away, never raised. | `Cliff Coasts` 0-3, `Cliff Height` 0.5-2 |
| **Cliff foot** | Changes along the coast: here a beach, there deep water with fallen rock. | `Shore Rocks` 0-2 |
| **Overhangs** | On sheer faces at least 14 high, in full from 24. Slumped faces have none. The higher the cliff, the deeper the overhang. | `Overhang Depth: Least` 0-15 blocks (0), `Overhang Depth: Most` 0-20 blocks (8). Both 0 = none |
| **Gullies, ribs, uneven edges** | On every cliff face. | `Cliff Erosion` 0-2 |
| **Rock layers** | In all bare rock. | `Rock Layers` 0-2 |
| **Chalk cliffs** | White rock with lines of flint, on some stretches of coast, in climates from cool to mild (about -0.6 to 0.4). Never in frozen or hot country. | `/at chalk` finds them; no slider of their own |

### Headlands, arches and sea stacks

One headland at most per 192 x 192 square, in 60% of the squares that have a cliff coast, and never within 210 blocks of another.
In cool seas (below -0.15) a quarter of them are left out, in frozen seas (below -0.45) six in ten. The land must be at least 11 high, with
open water no deeper than 40 in front. What the headland becomes depends on its height:

| Kind | Share of headlands, land 17 or higher | Notes |
|---|---|---|
| **Sea stacks** | about 62% | Groups of 2 to 8, 28% of the rocks worn down to stumps. On land 11 to 17 high these are the **only** kind. |
| **Bare points** | 13% | 6 in 10 have a hollow worn into one side. |
| **Arches** | 10% | 1.8 times as many on grand stretches (land above 36). Where the land is above 28, three in four have one great wide opening: up to 54 blocks, 76 on grand stretches. |
| **Side caves** | 9% | A cave worn into the headland's side. |
| **Fallen arches** | 6% | The gap, with its rock lying in it. |

| Feature | Where and when it appears | Customize |
|---|---|---|
| **Double arches** | 18% of arches are tried with two openings, half that on grand stretches, and only some find room. Usually one stands over the beach and one over the water. Expect one or two in 10,000 x 10,000 blocks. | `Double Arches` 0-5 |
| **Lopsided arches** | Only on islands: about a third of the island arches. | `Small Islands` and `Big Rocks Off The Coast`, which make more islands to stand on |
| **All arches, whole and fallen** | As above. Needs cliffs: with `Cliff Coasts` at 0 only islands have arches. | `Arches` 0-3 |
| **Stacks** | As above. | `Big Rocks Off The Coast` 0-2 |
| **Headland length** | Mostly 20 to 160 blocks out to sea, 195 at most on grand stretches. | `Headland Length` 0.5-2 |
| **Shore rocks** | Boulders in clusters at cliff feet and in the shallows, rarely on beaches. Always broader than high. | `Shore Rocks` 0-2 |

### Small islands

One try per 720 x 720 square of sea, 50% chance. The island must lie off a coast (its shore clear of the land, its middle within 300 blocks of it)
in water no deeper than 92. The open ocean far out stays empty.

| Island | Share | Size (half its length), height |
|---|---|---|
| **Skerry**: low rocks in a group | 24% | 26-60, rocks up to about 12 high, most much lower |
| **Steep rock** | 28% | 13-27, 13-27 high |
| **Peaked island** | 24% | 32-74, 16-63 high |
| **Low green island** | 13% | 40-105, 5-14 high |
| **Great island** with hills | 11% | 100-165, 26-58 high |
| **Wooded islet** | its own try, 36% of squares, within 170 blocks of the shore | 9-18, 6-13 high |

Steep rocks try for an arch in 30% of cases, peaked and great islands in 25%. Lakes get a few small low islets and rocks, never arches.

**Customize:** `Small Islands` 0-2 for peaked, low, great and wooded ones; `Big Rocks Off The Coast` 0-2 for skerries and steep rocks.
Islands FTF makes itself are not affected.

### Sea caves

In sheer cliff faces, clear of headlands, mouths at least 70 blocks apart.

| Kind | Where and when it appears | Size |
|---|---|---|
| **Tall-cliff caves** | Faces 17 or higher; one try per 144 x 144 square, 80% chance | Cracks, vaults, slots, ragged break-ins, nooks, great halls, long passages and slits; 6 to 58 deep |
| **Low wide caves** | Also in cliffs from 12 high; a second try, 40% chance | About 3 high over the water, 9 to 16 wide, 9 to 24 deep |

Most of the longer ones bend or wind, and none climbs more than about 4 blocks.

**Customize:** `Sea Caves` 0-3 (above 1, lower and less sheer faces get caves too), `Sea Cave Size` 0.5-2.

### Beaches and sand

| Feature | Where and when it appears | Customize |
|---|---|---|
| **Sloping shores** | Every low coast that isn't cliff: the last blocks of land run down into the water, gently on sand, steeper on rock. | `Sea Floor Slope` 0.5-2 |
| **Broad beaches** | Along sandy stretches some hundred blocks long, usually up to 40 to 60 blocks deep, on land below 13. | `Beach Width` 0.5-2 |
| **Dunes** | Only behind broad beaches (from 20 blocks, in full from 36), 8 to 64 blocks in from the water: two ridges about 6 to 7 high, grassed over behind the first, with gaps the wind has blown through. | `Beach Width`: narrow beaches lose them |
| **Sand bars, spits, barrier islands** | Off some stretches of low coast, never in front of cliffs, mostly around 50 blocks out, with a shallow lagoon behind. They stand 1 to 3 blocks out of the water at most. | `Sand Bars` 0-2 |
| **Tombolos** (a sand neck to a rock) | 640 x 640 squares with a low coast, 12% try for one. | `Sand Bars` 0-2 |
| **Tide pools** | Rocky, not sandy, shores where cliffs or steep land stand close behind (9 or more blocks high within 30 blocks), in water shallower than 6.5. 96 x 96 squares, 48% try; before flat land only 1 in 20 of those. A rough, jagged shelf 1 to 4 blocks out of the water, 40 to 75 long, with large and small pools in it. Most carry 1 to 3 jagged rocks or one bigger one, and a few clumps of dried coral and moss. Its rock is the same as in the cliff behind it. | No slider; `/at tidepools` finds them |

### Rivers and waterfalls at the coast

| Feature | Where and when it appears | Customize |
|---|---|---|
| **River mouths** | Every FTF river, glacier meltwater included, that a beach or sand bar would close off: a channel of its own width is worn through to the sea, up to 264 blocks. | Always on with Additional Coasts |
| **Waterfalls off sea cliffs** | Cliffs at least 14 high, within 50 blocks of the sea and 90 or more from a river. They fall 11 blocks or more, and lie about 1,100 blocks apart at the least. | `Cliff Waterfalls` 0-3. FTF's own waterfalls must be on |

Inland waterfalls and valley glaciers are **FTF's own**: set them on FTF's pages.

### How the coastline runs

`Coast Variation` (0-1, new worlds 0.5) lets FTF's control points (deep ocean, shallow ocean, beach, coast) wander from place to place, so one
coast has broad shallows and the next falls off quickly. At 0 they are the same everywhere. It works with FTF's Uplift continents.

Water with land all round it, up to about 6 square kilometres, counts as a lake and gets no arches, sea caves or sand bars.

## Under water

All of it lies within about 190 blocks of the shore, and is part of **Additional Coasts**.

| Feature | Where and when it appears | Customize |
|---|---|---|
| **Depth follows the land** | Before high land (begins at 13, in full at 46) the floor falls 7 to 16 blocks deeper, soon after the shore. Before flat land and beaches it stays shallow for longer. | `Sea Floor Slope` 0.5-2 |
| **Feet of rocks and headlands** | Every headland, stack and rocky islet runs out under water, worn by channels and banks. Some feet are short and steep (about 10 blocks), others long and smooth (60 blocks), often on two sides of the same rock. Over a deep floor they go down steeper. | none |
| **Ledges, hollows, channels, boulders** | Rugged stretches, mostly off cliffs, in water deeper than 2.5. | `Ledges And Reefs` 0-2 |
| **Lagoon and reef** | Sandy stretches in warm seas (from 0.3, in full at 0.5). The lagoon is about 6 deep, the reef around 80 blocks out, with gaps in it. Less and less of it where the floor was deeper than 20, none from 62. | `Ledges And Reefs` 0-2 |
| **Sand on rock** | More in calm shallow water and on gentle slopes, less on steep ones and off mountains. | none |
| **Flooded caves** | At the foot of underwater rises of more than 3.5 blocks, or as holes in rocky floor, 2 to 24 deep. 56 x 56 squares, 42% try. | `Underwater Caves` 0-3 |
| **Corals** | Warm seas only (from 0.3), 3 to 26 deep, most on reefs and rocky floor. | `Corals` 0-3 |
| **Kelp** | Cool seas (about -0.55 to 0.05), 4 to 34 deep, most on rock. | `Kelp And Sea Grass` 0-3 |
| **Sea grass** | All but frozen seas (above -0.5), 2 to 22 deep, in meadows on sand. | `Kelp And Sea Grass` 0-3 |

## Terrain types

Switch: **Additional Features > Additional Terrain**. Each type has its own row on the **Additional Terrain** page.

**How a type gets its place.** The land is split into areas: every mountain range is one, and low ground is split into regions about 2.5 km
across. Each area rolls once among the types that are on and fit its climate and ground. `Rarity` is a type's weight in that roll.
After that, patches of about 500 blocks inside an area can go to another type, by that type's `Sprinkle`.

| Type | Climate | Ground | Rarity | Sprinkle |
|---|---|---|---|---|
| **Base**: FTF's own shapes, finished with our filters | all | mountains, lowlands | 4 | 0 |
| **Realms**: zones behind mountain walls | all | mountains, lowlands | 1 | 5% |
| **Fantasy** | all | mountains, lowlands | 1 | 5% |
| **36 real places**, six per climate ([list](#real-places)) | their own | mountains only | 1 each | 3% each |

With these values a mountain range is Base one time in three, Realms or Fantasy one in twelve each, and each of the six places of its climate one in
twelve. A lowland region is Base two times in three, Realms one in six, Fantasy one in six.

The six climates are Cold Dry, Cold Wet, Temp Dry, Temp Wet, Hot Dry and Hot Wet.

**Customize a type:** on or off; `Rarity` 0-10 (0 = never wins an area); `Sprinkle` 0-1; and **Edit** for its climates, its grounds and its
[filters](#the-filters). To see mostly one type, raise its Rarity and switch others off. To see a place in other climates, tick them under Edit.

## Biomes

Switch: **Additional Features > Additional Biomes**. They need **Still Life and Nature's Spirit**, because they are made of those mods' plants. Without
both, this does nothing and the rest works as usual.

Our biomes take the place of a Still Life biome of the same family, so they only appear where that family's climate is. They follow bands of humidity:
in a family's country about 14% of the bands are one of our lands and 6% a small find. Most are a few hundred blocks across.

| Still Life family | Our lands | Small finds |
|---|---|---|
| Broadleaf forest | Bluebell Wood, Ancient Mosswood | Rustcrest Hills, Witherglade, Duskleaf Forest, Moonpool Glade, Pale Spire Wood, Hollowmoor Wood, Faewood Hollow |
| Temperate rainforest | Ancient Mosswood, Mistpine Highlands | Wildvine Hills, Giantfern Wilds |
| Conifer forest | Mistpine Highlands | Greypine Wood, Stonepine Crags |
| Warm woods and montane meadows | Blossom Dell | Windspire Grasslands, Silvergold Meadow |
| Parkland | Poppy Downs, Blossom Dell | Hearthmeadow |
| Prairie | Poppy Downs | Amber Fields, Whispering Plains |
| Steppe and heath | Heather Moor | Standing Stone Downs, Tallgrass Steppe |
| Tundra | Crimson Tundra | - |
| Desert and dry scrub | Sunstone Garden | - |
| Boreal forest | Golden Larchwood | Grizzled Pinewood, Glasswood |
| Mediterranean | Lavender Hills | - |
| Jungle | Orchid Jungle | Thunderfern Jungle, Jadeleaf Highlands |
| Savanna | Jacaranda Savanna | Thornveld |
| Snowy taiga | Silverfrost Wood | Snowpetal Glades |
| Wetland | Willowmere | Glowcap Marsh |
| Mangroves | - | Mangrove Mire |

In game they are called `still_life_wythers:bluebell_wood` and so on, so `/locate biome still_life_wythers:bluebell_wood` looks for one near you. In the woods
of our own lands trees are small at the edge of the biome and large deep inside.

**Karst towers** come with the same switch. They stand in hot, wet country (Still Life's climate: temperature above 0.85, humidity above 0.29) in
patches around 1,800 blocks apart: limestone towers about 95 blocks apart and up to 120 high. They keep off steep slopes and river channels, shrink
on land above 140 and are gone at 220, and half of those that would stand in the sea are left out. Find them with `/at karst`.

**Glaciers** are FTF's. With Lifeforged installed they follow the climate the biomes have: none start where the temperature at sea level is above
-0.05, so none lie over savanna, desert or warm woods.

## Fixes

Each is a yes/no at the bottom of the **Additional Features** page.

| Fix | What it does, and when |
|---|---|
| **Villages fit the land** (`village_fit`) | Houses that would hang more than 4 blocks over the ground or lie more than 6 in it are left out. A place is taken if 85% of the village fits, or else the best one found, from 55%. Villages keep 14 chunks apart, and other surface structures 9 chunks away. |
| **Strongholds found in the background** (`strongholds_in_background`) | A chunk waits only for a stronghold that could reach it, not for all 128. |
| **Monuments in deep water** (`deep_monuments`) | Ocean monuments only where their floor can lie 26 or more under the sea level. |
| **Server pack order** (`pack_order`) | On a dedicated server FTF's preset pack loads last, as in single player. |
| **High coast is land** (`coast_land_is_land`) | Coast land 36 or higher never gets an ocean biome, so no shipwrecks on hills. Warm shores get no strip of a colder biome. |

Always on, in FTF's worlds: no thin blades of rock and no dead straight walls beside waterfalls; tall falls' streams start in the open; no streams only a few
dozen blocks long; low river banks take the ground of the land beside them instead of a band of bare rock.

## Customize

### In the menu

**Create World > FreeTerraForged > Customize.** The menu on the left lists every page. Two are ours:

1. **Additional Features**: three big switches (Additional Terrain, Additional Coasts, Additional Biomes) that work independently of each other, then the coast
   sliders, then the fixes.
2. **Additional Terrain**: a row per terrain type, with **Edit** for its climates, grounds and filters.

The previews on the right follow your changes. The coast sliders are kept with the FTF preset you have chosen, and come back when you choose it again.
**Settings apply to new land only**: pick them before creating the world.

### All coast sliders

| Slider | Key in files | Range | Normal |
|---|---|---|---|
| Coast Variation | `variation` | 0 to 1 | 0 (new worlds 0.5) |
| Cliff Coasts | `cliffs` | 0 to 3 | 1 |
| Cliff Height | `cliff_height` | 0.5 to 2 | 1 |
| Cliff Erosion | `cliff_erosion` | 0 to 2 | 1 |
| Rock Layers | `rock_layers` | 0 to 2 | 1 |
| Overhang Depth: Least | `overhang_least` | 0 to 15 blocks | 0 |
| Overhang Depth: Most | `overhang_most` | 0 to 20 blocks | 8 |
| Headland Length | `headland_length` | 0.5 to 2 | 1 |
| Arches | `arches` | 0 to 3 | 1 |
| Double Arches | `double_arches` | 0 to 5 | 1 |
| Big Rocks Off The Coast | `sea_stacks` | 0 to 2 | 1 |
| Small Islands | `islands` | 0 to 2 | 1 |
| Shore Rocks | `shore_rocks` | 0 to 2 | 1 |
| Sea Caves | `sea_caves` | 0 to 3 | 1 |
| Sea Cave Size | `cave_size` | 0.5 to 2 | 1 |
| Beach Width | `beach_width` | 0.5 to 2 | 1 |
| Sea Floor Slope | `sea_slope` | 0.5 to 2 | 1 |
| Sand Bars | `sand_bars` | 0 to 2 | 1 |
| Cliff Waterfalls | `cliff_falls` | 0 to 3 | 1 |
| Ledges And Reefs | `sea_ledges` | 0 to 2 | 1 |
| Underwater Caves | `sea_hollows` | 0 to 3 | 1 |
| Corals | `corals` | 0 to 3 | 1 |
| Kelp And Sea Grass | `sea_plants` | 0 to 3 | 1 |

Some starting points:

| For | Set |
|---|---|
| Wild, rocky coasts | Cliff Coasts 2, Cliff Height 1.5, Arches 2, Big Rocks Off The Coast 2, Sea Caves 2 |
| Calm, sandy coasts | Cliff Coasts 0.3, Beach Width 2, Sand Bars 2, Sea Floor Slope 0.5 |
| Tropical islands | Small Islands 2, Corals 2, Ledges And Reefs 1.5, Beach Width 1.5 |
| FTF's own coasts | Additional Coasts: Disabled, Coast Variation 0 |

### Settings in files

| File | What is in it |
|---|---|
| `<world>/datapacks/additional-terrain.zip` | The world's settings. To use them on a server, copy it together with FTF's `freeterraforged-preset.zip` into the new world's `datapacks` folder before the first start. |
| `data/additional_terrain/additional_terrain/extras/world.json`, in that zip | The switches and the coast sliders |
| `data/additional_terrain/additional_terrain/terrain/world.json`, in that zip | The terrain types and their filters |
| `config/additional_terrain/presets/<FTF preset>.json` | The coast sliders kept with that preset |

`extras/world.json` looks like this. A slider that isn't listed is normal; a switch that isn't listed is off.

```json
{
  "features": {
    "sea_arches": true,
    "our_biomes": true,
    "village_fit": true,
    "strongholds_in_background": true,
    "deep_monuments": true,
    "pack_order": true,
    "coast_land_is_land": true
  },
  "coast": {
    "variation": 0.5,
    "cliffs": 1.5,
    "arches": 2.0
  }
}
```

`sea_arches` is the Additional Coasts switch and `our_biomes` is Additional Biomes. Additional Terrain is `"enabled"` in `terrain/world.json`. Changing
these in a world that already has land leaves visible seams where old and new chunks meet.

## Commands

All need cheats (permission level 2). `/at <word>` finds the nearest one, with a link to go there. Use it again for the next one, and `/at <word> reset` to start over.
The search runs in the background and gives up after two minutes.

| Word | Finds | Within (blocks) |
|---|---|---|
| `arch`, `stack` | sea arch, sea stacks | 10,000 |
| `double`, `lopsided`, `broken` | double, lopsided, fallen arch | 16,000 |
| `great` | arch with an opening wider than 40 | 24,000 |
| `cave` | cave in the side of a headland | 16,000 |
| `seacave` | sea cave in a cliff | 16,000 |
| `isle` | one of our islands | 16,000 |
| `sandbar`, `tombolo`, `dunes` | as named | 20,000 |
| `tidepools` | as named | 16,000 |
| `chalk` | chalk cliff | 24,000 |
| `karst` | karst towers | 50,000 |

The long form is `/additional_terrain locate <word>`. For waterfalls and glaciers use FTF's own `/ftf waterfall` and `/ftf glacier`.

## The filters

The terrain filters are set per terrain type on the *Additional Terrain* page: pick a type, open its filters, tick one and move its sliders, or start from one of its ready-made versions.

### The settings of a filter
Every filter has these, besides its own:

| Setting | What it does |
|---|---|
| **Level step strengths** | How large the shapes are. Level 1 makes the biggest forms (16-block cells), level 5 the finest detail (single blocks). A filter can act at several levels at once. |
| **Strength** | 0 is off, 1 is the full effect, and up to 3 carries the same change further |
| **Replace, Max, Min, Average** | How the result meets the land: takes its place, keeps the higher or the lower of the two, or their average |
| **Vary by region** | Lets the settings drift, so no two ranges look quite the same |
| **Invert** | Turns the effect upside down: what it would raise, it lowers |
| **Mask** | Where it acts: everywhere, or only in patches, billows, veins or cells, with their size, coverage and soft edges |
| **Bleed Into Neighbours** | How far it reaches into the next climate or kind of ground |
| **Mask effects** | 21 ways to change the mask itself, such as blur, contrast, distortion or steps |

"WC" in the name of a ready-made version means it was modelled on an example of the terrain tool World Creator. "Real:" means it was fitted to measurements of real landscapes.

### All 65 filters
Click a group to open it.

<details><summary><b>Design</b>: 5 filters that set the general shape</summary>

| Filter | What it does |
|---|---|
| Add / Set | Raises or lowers the land by a number of blocks, or sets it all to one height |
| Flatten | Pulls the land towards one height |
| Curve | Bends the heights: sharper peaks and hollow valleys, or fuller hills |
| Cutoff | Cuts off what stands above a height, which makes tablelands |
| Voronoi | Covers the land with cells that are raised, sunk or each at a height of their own |

</details>

<details><summary><b>Effect</b>: 22 filters that bend, smooth or roughen</summary>

| Filter | What it does |
|---|---|
| Angle Blur | Blurs the land along its own slopes |
| Balloon | Swells or shrinks the land along its slopes |
| Blocks | Turns the land into square tiles, each at its average height |
| Crater | Adds craters, with or without a rim |
| Deflate | Shrinks hills and ridges inwards |
| Denoise | Removes small bumps and keeps the larger steps |
| Distortion | Pushes the land about with noise, so edges fray |
| Hexagons | Like Blocks, with six-sided tiles |
| Inflate | Swells hills and ridges outwards |
| Kuwahara | Smooths like brush strokes and keeps edges crisp |
| Ridged | Sharpens crests and ridges |
| Rugged | Adds roughness that runs in one direction, mostly on slopes |
| Scatter | Scatters mounds, domes, discs or hollows |
| Shore | Shapes the coast: a gentle beach above the water and a shelf below it |
| Smooth | Smooths the land, the finest bumps first |
| Smooth Ridges | Rounds the crests and leaves the valleys alone |
| Spike Removal | Takes out lone spikes and pits |
| Squeeze | Exaggerates rises and dips across one direction, like folds |
| Strata | Draws bands of rock layers that can lie flat, lean or stand |
| Ledges | Hard layers stand out as ledges, soft ones draw back |
| Swirl | Twists the land around scattered centres |
| Washed Off | Wears the land smooth downhill and leaves scalloped slopes |

</details>

<details><summary><b>Noise</b>: 10 kinds of noise</summary>

Each can be added, subtracted, multiplied, or used to push the land about.

| Filter | What it does |
|---|---|
| Billow | Round humps |
| Gabor | Streaks along a slowly turning direction |
| Perlin | Soft, rolling ground |
| Phasor | Waves along a slowly turning direction |
| Ridged | Sharp, branching ridge lines |
| Simplex | Soft bumps, close to Perlin |
| Value | Blotchy bumps |
| Voronoi | Cells |
| Wave | Long, bending waves side by side |
| White | Random height for every block |

</details>

<details><summary><b>Arid</b>: 10 filters for dry and rocky country</summary>

| Filter | What it does |
|---|---|
| Canyon | Cuts smooth floors into low ground and leaves what is above them sharp |
| Chipped | Chips the land away in one direction, which leaves flat, sloping faces |
| Cliffs | Turns slopes into flat shelves with steep walls between them |
| Dunes | Lays sand dunes across the land, shaped by the wind |
| Rocky Cliffs | Breaks slopes into rough steps of rock |
| Rocky Hard | Adds fine, cracked rock with sharp edges |
| Rocky Layers | Adds thin layers of rock to the slopes |
| Rocky Plateaus | Makes flat tops of uneven outline with rough sides |
| Rocky Sharp | Adds sharp points of rock |
| Rocky Wide | Adds broad lumps and slabs of rock |

</details>

<details><summary><b>Terrace</b>: 3 filters that cut steps</summary>

| Filter | What it does |
|---|---|
| Simple | Even steps of one height |
| Irregular | Steps that wander and differ from place to place |
| Steep | Steps only where the ground is steep |

</details>

<details><summary><b>Drift</b>: 3 filters for wind and shifting ground</summary>

| Filter | What it does |
|---|---|
| Angle Break | Shifts the land along its slopes while the direction turns, which makes facets and blades |
| Wind | Blows ground along one direction and leaves the sheltered sides clear |
| Streaks | Fills low ground along one direction, which draws long streaks |

</details>

<details><summary><b>Erosion</b>: 4 filters for running water</summary>

| Filter | What it does |
|---|---|
| Hydraulic | Rain cuts valleys and their sides slide down |
| Ridged Flows | Narrow cuts leave ridges standing between them |
| Rocky | Bare rock: cuts evenly, lays nothing down and leaves the faces rough |
| Soft Flows | Shallow, rounded valleys with wide sides |

</details>

<details><summary><b>Erosion+</b>: 5 filters with more control over water and sediment</summary>

| Filter | What it does |
|---|---|
| Hydraulic Sediment | Hard layers stay as ledges in the valley sides, loose ground piles up below |
| Sediment Flows | Carries ground far: wide valley floors and fans at the foot of slopes |
| Thin Flows | Narrow channels close together |
| Wide Flows | Broad, shallow channels with soft sides |
| Erosion | The full treatment: large valleys with smaller ones branching off |

</details>

<details><summary><b>Sediment</b>: 3 filters for loose ground</summary>

| Filter | What it does |
|---|---|
| Fill Soft | Fills hollows and valley floors softly |
| Mud | Lets mud settle in low ground; it does not stay on steep slopes |
| Talus | Lets loose ground slide down until it rests, which makes slopes of scree |

</details>

The tab **Base Erosion** holds FreeTerraForged's own erosion. It shapes all land before any filter runs.

### Real places
These presets give mountains the shape of a real place. They are scaled to fit a Minecraft world.

| Climate | Places |
|---|---|
| Cold Dry | Mongolian Altai; Khangai, Mongolia; Mongolian steppe; Pamir; Ladakh; Brooks Range, Alaska |
| Cold Wet | Swiss Alps; Southern Alps, NZ; Alaska Range; Norway fjords; Torres del Paine; Iceland highlands |
| Temp Dry | Grand Canyon; Monument Valley; Zion; Cappadocia; Loess Plateau, China; Nevada ranges |
| Temp Wet | Great Smoky Mountains; Zhangjiajie; Scottish Highlands; Blue Mountains, Australia; Japanese Alps; North Cascades |
| Hot Dry | Australian outback; Kata Tjuta, Australia; Bungle Bungles; Hoggar, Sahara; Wadi Rum; Fish River Canyon |
| Hot Wet | Papua volcanoes; Gran Sabana tabletops; Kauai; Roraima tabletops; New Guinea highlands; Western Ghats, India |

## Not active yet

So you don't look for them in vain:

- **Volcanoes, Glaciers, Islands, Cliff coasts** as rows on the Additional Terrain page: they are listed, but have no land of their own yet. The islands and
  cliffs described above come from Additional Coasts.
- **Desert arches, desert stacks and mesa country**: in the code but off, because they don't blend in well enough yet. `-Dadditional_terrain.rockArches=true` switches them
  on for testing (mesa country also needs Lifeforged). Only then do `/at rockarch`, `rockbroken`, `rockstack` and `rockfallen` find anything.

## Building

Java 21. Put the FreeTerraForged jar you build against at `libs/freeterraforged.jar`, then run `./gradlew build`. The mod is then in `build/libs`.

No other mod's files are in this repository. Biomes adapted from other mods (William Wythers' Overhauled Overworld, and two karst biomes from Still Life) are
not included either: the places where they would stand keep the biome they have. Some of our own biomes name plants of those mods; what isn't
installed is left out.

## Credits

- **FreeTerraForged** by its own authors, MIT licensed, not included here.
- **Elevation of the real places**: produced using Copernicus WorldDEM-30 © DLR e.V. 2010-2014 and © Airbus Defence and Space GmbH 2014-2018 provided under COPERNICUS by the European Union and ESA; all rights reserved. The data was cut, scaled and levelled to fit the game. [Places and source](src/main/resources/additional_terrain/realland/CREDITS.txt)

## Licence

MIT, see `LICENSE`, except the elevation data (Copernicus licence).
