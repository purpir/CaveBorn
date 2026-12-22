package ru.purpir;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.StructureContext;
import net.minecraft.structure.StructurePiecesList;
import net.minecraft.structure.StructureStart;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import ru.purpir.city.CitizenKind;
import ru.purpir.city.CityMob;
import ru.purpir.city.CityPlan;
import ru.purpir.city.MinersCity;

import java.util.List;

public class BlastTest {
    // Test worlds are flat. Give the fixture the same structure references as a generated dungeon.
    public static void register(ServerWorld world, Identifier id, BlockBox bounds, BlockPos... sites) {
        var type = world.getRegistryManager().getOrThrow(RegistryKeys.STRUCTURE).get(id);
        var tag = new NbtCompound();
        tag.put("BB", BlockBox.CODEC, bounds);
        var piece = Registries.STRUCTURE_PIECE.get(id).load(StructureContext.from(world), tag);
        var center = new ChunkPos(bounds.getCenter());
        var start = new StructureStart(type, center, 0, new StructurePiecesList(List.of(piece)));
        world.getChunk(center.x, center.z).setStructureStart(type, start);
        for (var site : sites) world.getChunk(site).addStructureReference(type, center.toLong());
    }

    public static void blast(ServerWorld world, BlockPos inside, boolean protectedBlock) {
        var outside = inside.east(2);
        world.setBlockState(inside, Blocks.GLASS.getDefaultState());
        world.setBlockState(outside, Blocks.GLASS.getDefaultState());
        var pos = inside.east().toCenterPos();
        world.createExplosion(null, pos.x, pos.y, pos.z, 4, World.ExplosionSourceType.TNT);
        if (!world.isAir(outside)) throw new AssertionError("blast was cancelled outside the dungeon");
        if (world.getBlockState(inside).isOf(Blocks.GLASS) != protectedBlock)
            throw new AssertionError("wrong blast protection at " + inside + ", expected " + protectedBlock);
    }

    @GameTest
    @SuppressWarnings("removal")
    public void warehouse(TestContext context) {
        var world = context.getWorld();
        var center = context.getAbsolutePos(new BlockPos(-144,0,-160)).withY(CityPlan.FLOOR);
        var bounds = BlockBox.create(center.add(-80,-15,-80),center.add(80,25,80));
        var plan = new CityPlan(bounds);
        var at = plan.at(CityPlan.District.WAREHOUSE);
        var console = at.add(0,1,8);
        var wall = at.add(15,9,0);
        register(world, MinersCity.ID, bounds, console, wall);
        blast(world, wall, true);
        world.setBlockState(console, Registries.BLOCK.get(Identifier.of("caveborn","city_summon")).getDefaultState());
        var player = context.createMockCreativeServerPlayerInWorld();
        player.refreshPositionAfterTeleport(console.south().toBottomCenterPos());
        for (int x=-2;x<=2;x++) for (int z=-2;z<=2;z++) world.getChunk(at.add(16*x,0,16*z));
        world.getBlockState(console).onUse(world, player,
            new BlockHitResult(console.toCenterPos(), Direction.SOUTH, console, false));
        var wardens = world.getEntitiesByClass(CityMob.class, new Box(at).expand(5),
            mob -> mob.kind == CitizenKind.WAREHOUSE_WARDEN);
        if (wardens.size() != 1) throw new AssertionError("expected one Warehouse Warden");
        blast(world, wall, false);
        wardens.getFirst().discard();
        blast(world, wall, false);
        context.complete();
    }
}
