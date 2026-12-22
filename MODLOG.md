## River footbridges

`caveborn:river_bridge` uses Fabric 1.21.10 surface features. After a 1-in-8 rarity filter, `RiverBridgeFeature` checks the channel, approaches and footings within the writable 3×3 chunks before placing anything. `BridgeTimber` samples inland because a river biome often covers the shore.

Run `gradlew.bat --offline -PgameTests runGameTest` on JDK 21. The flat test world has sea level at its lower limit, so `RiverBridgeTest` builds an elevated frozen river. It checks an obstructed span, the biome filter, maple banks, width, curvature and step heights.

The original bank search accepted both sides of a small inlet. The `inletOnOneBank` regression test reproduced the problem. The bridge requires a continuous five-block-wide channel for 16 blocks in both directions.

On seed 42, the same 29 river sites yielded two bridges with the 1-in-24 filter and five with the 1-in-8 filter. All five crossed the river in overhead views under `build/bridge-frequency/run/screenshots`. Both original crossings remained. The ratio varies with terrain.

## Elemental sword
The titanium ingot, solar crystal and ancient solar crystal are individual 16×16 RGBA PNGs with binary alpha, centered silhouettes and 5–8 opaque colors. Titanium uses neutral gray facets. The nugget and diagonal stick follow that scale. Framed elements use centered 32×32 pixel art, a dark stepped outline and 16 frames stacked vertically. Run tools/element_items.py to rebuild the sprites and preview them at integer scales.

Existing fire, water, ice and grass signs are individual 16×16 RGBA PNGs with hard transparency, 4–7 colors and centered symbols. The HUD uses those originals and separate 32×32 pixel glyphs with shaded frames. The 3D sword points along local +Y with the grip below the central gem. Its facets and animation are rendered in code.

The existing titanium arc uses a 128×192 RGBA strip and the chain uses a 16×16 tile. Ocean Eye uses a 256×256 RGBA atlas with a soft edge. Rows 0–127 span the centre to the outer rim, 128–207 hold the wave from foam to base, and two 16×16 spray sprites start at row 208. Rebuild with tools/ocean_atlas.py.

Volcano Heart, Absolute Zero and Forest Awakening each use one 256×384 RGBA PNG. The top square is a ground projection centred at (128,128). The lower left holds the surface material, with the tip at the top. The four lower right tiles hold fragments or petals, light, secondary detail and the pulse. Rebuild with tools/ultimate_atlases.py.

## Miners’ city gates

On Fabric 1.21.10, `CityGate` stores travel and direction on `caveborn:city_door` and `caveborn:city_gate`. The last seal raises the 13×6 town hall grille from floor offsets 1–6 to 7–12. `CityBuilder.hallRig` keeps the columns solid, clears the crossbeams and installs three chains. The one-time retrofit matches the original embedded bars and roof beams.

The motor saves and synchronizes a bit mask per column. A flood fill from the top row finds attached bars. Scheduled ticks move their collision shapes by 1/8 block. `caveborn:moving_bars` reserves the swept cells. The east motor keeps the mask while open, so a closing cycle preserves holes.

Rendering each block independently exposed the end caps at every joint. `CityGateRenderer` draws a two-sided grille with the iron bars sprite. The east gate retracts behind the lintel. The hall grille travels into the overhead guides as the chains wind up. Each gate uses client time between server updates to prevent backwards jumps.

Run `gradlew.bat -I tools/miners_city/test.gradle runClient` with JDK 21. The canal camera uses spectator mode, so the test must return to creative mode before using the motor. The test checks power, clearance, collision, reversal, closing, seals and summoning the King during travel. See `build/city/run/screenshots/*gate-*.png` and `*hall-rising.png`.

## Solar armor resonance

Use the existing Fabric 1.21.10 anvil component, server combat mixins, player attachments and Bestiary screens. The nine sets share slot checks and keep their effects independent of the held weapon. Reuse the bronze axe jump input and the city miner rig. Validate with isolated Fabric GameTests and the client lab.

ArmorSet lists the 36 accepted items. SolarArmor handles tier effects, timers and counterattacks. SolarPhantom uses caveborn:solar_double and caveborn:solar_miner. A same-tick test must check the invisibility status effect before the entity visibility flag updates. The in-game screenshots led to wider tab gaps, moving the set rules under the icons and placing miners beside the player.

Use gradlew.bat -I tools/solar_armor/test.gradle runClient with JDK 21. The isolated test passed 80 checks including anvil cost, mixed armor, third hits, dodge healing, revival, soul summons and zero-point jumping and gliding. See build/armor/run/screenshots. The remapped 1.21.10 jar and both 1132-key localizations passed validation.

Netherite grants 3 armor at two infused pieces. The netherite titanium set reaches the vanilla armor attribute cap of 30 before infusion. LivingEntityMixin applies its four-piece bonus to getArmor after the cap. A 98-point hit in the client lab dealt 35.28 damage without this bonus and 19.6 with it. SolarAvatar uses separate rage, activation and cooldown timers. SolarWings attaches both wing types to the player model’s torso as a feature renderer. WingMotionTest measures 121 running poses across the yaw wrap and checks position and velocity continuity when a landing interrupts opening at simulated frame intervals of 30, 60, 120 and 144 fps. ArmorHud shows rage, the active timer and cooldown.

ArmorFeedback synchronizes private counters with the wearer, aura strength with observers and 15 combat triggers with nearby clients. ArmorEffects draws the nine set auras and short bursts. The client lab checks charge, soul and shard synchronization and cleanup. WandererWings draws a pair of articulated feathered wings for the full leather set. The test checks the synced opening on double jump, folding after landing and copper chain lightning against three targets. Inspect 0001_mixed.png, 0010_wings-folded.png, 0011_wings-open.png, 0013_avatar.png, 0014_sun.png and 0018_lightning.png in build/armor/run/screenshots. The lab uses an integrated server. It runs caveborn clearcooldown against equipped and unequipped armor, checks shard restoration and HUD timers, and verifies that Solar Zenith preserves points on removal and expiry. Spending resumes after the eight-second window.

## Enrichment table

The Fabric 1.21.10 block entity for `caveborn:enrichment_table` keeps working with the menu closed. EnrichmentRecipe supplies the server, slot hints and Bestiary with the same five inputs. The center becomes `caveborn:enriched_egg_shell` on tick 1800.

Run `gradlew.bat -PgameTests runGameTest` with JDK 21. EnrichmentTableTest checks the crafting recipe, glowstone dust, interruption, save and restore, consumption and absence of enchantment glint. The center item selects the recipe and its four hints. The shell model layers an animated highlight over the original shell texture. The disposable client world in `build/enrichment` verifies Shift-click, progress synchronization, the recipe view and the Russian and English articles.

EnrichmentTableRenderer animates the input, four beams and sparks on the client. The server sends the visible item on chunk load and when the display changes. The integrated client test closed the menu, interrupted and resumed the process, then checked that the effects disappeared on completion. See `build/enrichment/run/screenshots/*world-*.png`.

## Zombie spawn egg

ElementLoot adds a 1% player-credited drop to the zombie loot table. A shapeless recipe turns one `caveborn:zombie_particle`, rotten flesh, enriched crystal dust and blue dye into `caveborn:zombie_element`. EnrichmentRecipe combines the element, three more particles and the enriched shell to produce `minecraft:zombie_spawn_egg`. A completed operation retains 1800 ticks until the inventory changes, so a shell can serve as the next input without reporting completion or allowing hopper extraction during processing.

The server tests exercise seeded loot rolls, crafting and both consecutive cycles. The client lab verified progress, automatic spawner compatibility and both languages. See `build/enrichment/run/screenshots/0010_zombie-active.png` and `0012_book.png`. Run `tools/element_items.py` to regenerate the animated sprites.

## Skeleton spawn egg

Ordinary skeletons now have a 1% chance to drop `caveborn:skeleton_particle` on player kills. Combine one particle with a bone, white dye and enriched crystal dust to craft `caveborn:skeleton_element`. Place it above the enriched shell with three more particles in the remaining slots. After 90 seconds the table produces `minecraft:skeleton_spawn_egg`.

The table cycles through recipes for the same shell until an ingredient selects one. It rejects mixed zombie and skeleton ingredients. Both languages use the same naming pattern as the other elements. All 17 server tests passed. The client lab verified both translations, the recipe hints, the finished egg and automatic spawner compatibility. See `build/enrichment/run/screenshots/0011_skeleton-active.png` and `0013_book.png`.

## Looting and mob particles

Zombie and skeleton particles use the vanilla Looting bonus. The base chance on player kills is 1%. Looting I, II and III raise it to 2%, 3% and 4% respectively. The server tests sample 10,000 rolls per mob and level with the netherite titanium sword and verify that uncredited kills give no particles.

## Engineering bench

The client uses the caveborn:mechanism special item model and layered world geometry for the engineering equipment. WeaponParts bakes the moving parts. MechanismFx passes server shot endpoints to WeaponEffects. The isolated client verified the held poses and release effects for eight weapons, the armor and the bench. Hiding the HUD also hides held items, so the first-person test keeps it on. The latest captures are in build/engineering-check/isolated/screenshots.

The existing Fabric 1.21.10 project uses Yarn mappings. BenchHandler validates the inventory and caveborn:engineering_bench on the server. Engineering.PLANS supplies the ten bench recipes and bestiary pages. The module lives on the weapon as caveborn:weapon_module. Run java tools/EngineeringArt.java to regenerate the pixel art.

The test client used build/engineering-check/isolated. Its screenshots show the bench and module socket. Combat checks covered all eight weapons, logging, heat, armor penetration, a ram, a wall breach and the crystal's healing and recovery. The first client run exposed unescaped percent signs in bestiary text. The next armor probe counted unrelated damage at the default spawn position. Moved its target to the test platform and measured health immediately before and after each hit. The final client run passed.
