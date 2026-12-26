package ru.purpir.event;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import ru.purpir.multiblock.MultiblockSavedData;

public final class MultiblockEvents {
    public static void register() {
        ServerWorldEvents.LOAD.register((server, world) -> MultiblockSavedData.get(world));
    }
}
