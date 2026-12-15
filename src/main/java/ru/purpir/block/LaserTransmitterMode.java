package ru.purpir.block;

import net.minecraft.util.StringIdentifiable;

public enum LaserTransmitterMode implements StringIdentifiable {
    INPUT("input"),
    OUTPUT("output");

    private final String id;

    LaserTransmitterMode(String id) {
        this.id = id;
    }

    @Override
    public String asString() {
        return id;
    }
}
