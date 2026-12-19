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
