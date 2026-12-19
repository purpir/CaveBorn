package ru.purpir.city;

import net.minecraft.block.*;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.*;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import java.util.Locale;

enum CityNode {
    MAP, RESTORE, LIFT, SUMMON, GENERATOR, BREAKER, DOOR, GATE, SOCKET, TREASURE, VAULT, CRUSHER, TRAIN, SWITCH;

    Block block;

    static void register() {
        for (CityNode node : values()) {
            var id=Identifier.of("caveborn","city_"+node.name().toLowerCase(Locale.ROOT));
            var key=RegistryKey.of(RegistryKeys.BLOCK,id);
            var settings=AbstractBlock.Settings.create().registryKey(key).strength(-1,3600000)
                .dropsNothing().luminance(s->6).pistonBehavior(PistonBehavior.BLOCK);
            node.block=Registry.register(Registries.BLOCK,key,
                node==DOOR || node==GATE ? new CityGate(node,settings) : new ControlBlock(node,settings));
        }
        CityGate.register();
    }

    static class ControlBlock extends Block {
        final CityNode node;

        ControlBlock(CityNode node,Settings settings) {
            super(settings);
            this.node=node;
        }

        @Override protected ActionResult onUse(BlockState state,World world,BlockPos pos,PlayerEntity player,BlockHitResult hit) {
            if(player instanceof ServerPlayerEntity p) CityEvents.use(p,pos,node);
            return ActionResult.SUCCESS;
        }
    }
}
