## Elemental sword
The titanium ingot, solar crystal and ancient solar crystal are individual 16×16 RGBA PNGs with binary alpha, centered silhouettes and 5–8 opaque colors. Titanium uses neutral gray facets. The nugget and diagonal stick follow that scale. Framed elements use centered 32×32 pixel art, a dark stepped outline and 16 frames stacked vertically. Run tools/element_items.py to rebuild the sprites and preview them at integer scales.

Existing fire, water, ice and grass signs are individual 16×16 RGBA PNGs with hard transparency, 4–7 colors and centered symbols. The HUD uses those originals and separate 32×32 pixel glyphs with shaded frames. The 3D sword points along local +Y with the grip below the central gem. Its facets and animation are rendered in code.

The existing titanium arc uses a 128×192 RGBA strip and the chain uses a 16×16 tile. Ocean Eye uses a 256×256 RGBA atlas with a soft edge. Rows 0–127 span the centre to the outer rim, 128–207 hold the wave from foam to base, and two 16×16 spray sprites start at row 208. Rebuild with tools/ocean_atlas.py.

Volcano Heart, Absolute Zero and Forest Awakening each use one 256×384 RGBA PNG. The top square is a ground projection centred at (128,128). The lower left holds the surface material, with the tip at the top. The four lower right tiles hold fragments or petals, light, secondary detail and the pulse. Rebuild with tools/ultimate_atlases.py.
