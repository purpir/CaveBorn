package ru.purpir.factory;

import java.util.Locale;

public enum Trial {
    FREIGHT, SWITCHBOARD, FORKLIFT, ICE, LASER, ECHO, SAFE, LOOM, TOWERS,
    SLIDER, MINES, CIRCUIT, SCALES, BRIDGE, ARCHIVE;

    public final String id=name().toLowerCase(Locale.ROOT);
}
