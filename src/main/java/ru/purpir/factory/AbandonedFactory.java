package ru.purpir.factory;

import com.mojang.serialization.MapCodec;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.*;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.structure.*;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.StructureAccessor;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.gen.chunk.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.gen.structure.Structure;
import net.minecraft.world.gen.structure.StructureType;
import java.util.Optional;

public final class AbandonedFactory extends Structure {
    private static final Identifier ID = Identifier.of("caveborn", "abandoned_factory");
    private static final MapCodec<AbandonedFactory> CODEC = createCodec(AbandonedFactory::new);
    private static final StructureType<AbandonedFactory> TYPE = () -> CODEC;
    private static final StructurePieceType PIECE = (context, tag) -> new Hall(tag);
    private static final Identifier[] SETTLEMENTS = {
        Identifier.ofVanilla("villages"), Identifier.ofVanilla("pillager_outposts"),
        Identifier.ofVanilla("woodland_mansions"), Identifier.of("caveborn", "miners_city")
    };

    public static void register() {
        Registry.register(Registries.STRUCTURE_TYPE, ID, TYPE);
        Registry.register(Registries.STRUCTURE_PIECE, ID, PIECE);
        FactoryControls.register();
        ru.purpir.block.ConveyorBlock.register();
        WarMachine.register();
    }

    private AbandonedFactory(Config config) { super(config); }
    @Override public StructureType<?> getType() { return TYPE; }

    public static boolean blastProtected(ServerWorld world, BlockBox bounds) {
        // The console stays lit after a successful spawn, even after the boss dies.
        var console = world.getBlockState(floorCenter(bounds).add(0, -8, -6));
        return console.isOf(FactoryControls.STARTER.block) && !console.get(Properties.LIT);
    }

    private static BlockPos floorCenter(BlockBox bounds) {
        return bounds.getCenter().withY(bounds.getMinY() + 10);
    }

    // Check candidate cells, even before neighbouring structures generate. Never load other chunks.
    private static boolean isolated(Context c) {
        var sets = c.dynamicRegistryManager().getOrThrow(RegistryKeys.STRUCTURE_SET);
        int x = c.chunkPos().x, z = c.chunkPos().z;
        for (var id : SETTLEMENTS) {
            var set = sets.get(id);
            if (set == null || !(set.placement() instanceof RandomSpreadStructurePlacement spread)) continue;
            int step = spread.getSpacing();
            for (int i = x - 10; i <= x + 10 + step - 1; i += step)
                for (int j = z - 10; j <= z + 10 + step - 1; j += step) {
                    var start = spread.getStartChunk(c.seed(), i, j);
                    if (Math.abs(start.x - x) <= 10 && Math.abs(start.z - z) <= 10) return false;
                }
        }
        return true;
    }

    @Override protected Optional<StructurePosition> getStructurePosition(Context c) {
        if (!isolated(c)) return Optional.empty();
        int x = c.chunkPos().getCenterX(), z = c.chunkPos().getCenterZ();
        var gen = c.chunkGenerator();
        int y = gen.getHeight(x,z,Heightmap.Type.OCEAN_FLOOR_WG,c.world(),c.noiseConfig()) - 1;
        if (y < gen.getSeaLevel() - 1 || y - 10 < c.world().getBottomY() || y + 23 > c.world().getTopYInclusive())
            return Optional.empty();
        for (int dx = -16; dx <= 16; dx += 8) for (int dz = -16; dz <= 16; dz += 8) {
            int ground = gen.getHeight(x+dx,z+dz,Heightmap.Type.OCEAN_FLOOR_WG,c.world(),c.noiseConfig()) - 1;
            if (ground < gen.getSeaLevel() - 2 || Math.abs(ground - y) > 5) return Optional.empty();
        }
        for (int dx=-32;dx<=32;dx+=16) for (int dz=-32;dz<=32;dz+=16) {
            if (Math.max(Math.abs(dx),Math.abs(dz))!=32) continue;
            int height=gen.getHeight(x+dx,z+dz,Heightmap.Type.OCEAN_FLOOR_WG,c.world(),c.noiseConfig())-1;
            if (height<y-9 || height>y+6) return Optional.empty();
        }
        var box = new BlockBox(x-32,y-10,z-32,x+32,y+23,z+32);
        return Optional.of(new StructurePosition(new BlockPos(x,y,z), b -> b.addPiece(new Hall(box))));
    }

    private static final class Hall extends StructurePiece {
        Hall(BlockBox box) { super(PIECE, 0, box); }
        Hall(NbtCompound tag) { super(PIECE, tag); }
        @Override protected void writeNbt(StructureContext context, NbtCompound tag) {}
        @Override public void generate(StructureWorldAccess world, StructureAccessor accessor, ChunkGenerator generator,
                                       Random random, BlockBox clip, ChunkPos chunk, BlockPos pivot) {
            BlockPos center = floorCenter(getBoundingBox());
            int entry = generator.getHeight(center.getX(), center.getZ()+21, Heightmap.Type.OCEAN_FLOOR_WG,
                world, world.toServerWorld().getChunkManager().getNoiseConfig()) - 1;
            new FactoryHall(world, center, clip).build(Math.clamp(entry-center.getY(),-5,5));
        }
    }
}
