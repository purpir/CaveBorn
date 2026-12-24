package ru.purpir.world;

import java.util.Locale;

enum BridgeVariant {
    INTACT,
    MISSING_LANTERNS,
    BROKEN_RAIL,
    EXPOSED_SIDES,
    MISSING_PLANKS,
    ROTTEN_CENTER,
    CRUMBLED_EDGE,
    NARROW_BEAM,
    SPLIT_DECK,
    DIAGONAL_BREAK,
    TWIN_BREAKS,
    COLLAPSED_SPAN,
    HALF_BRIDGE,
    RUINED,
    BURNED,
    FALLEN_TREE,
    OVERGROWN;

    final String id = "river_bridge_" + name().toLowerCase(Locale.ROOT);
    final RiverBridgeFeature feature = new RiverBridgeFeature(this);
}
