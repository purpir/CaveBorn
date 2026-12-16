package ru.purpir.city;

import com.mojang.serialization.MapCodec;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.structure.*;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.ChunkRegion;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.gen.StructureAccessor;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.gen.structure.Structure;
import net.minecraft.world.gen.structure.StructureType;
import java.util.Optional;

public final class MinersCity extends Structure {
    public static final Identifier ID=Identifier.of("caveborn","miners_city");
    private static final MapCodec<MinersCity> CODEC=createCodec(MinersCity::new);
    private static final StructureType<MinersCity> TYPE=()->CODEC;
    private static final StructurePieceType PIECE=(context,tag)->new CityPiece(tag);

    public static void register() {
        Registry.register(Registries.STRUCTURE_TYPE,ID,TYPE);
        Registry.register(Registries.STRUCTURE_PIECE,ID,PIECE);
        CityNode.register();
        CitizenKind.register();
        CityGear.register();
        CityEvents.register();
    }

    private MinersCity(Config config) { super(config); }
    @Override public StructureType<?> getType() { return TYPE; }

    /** Features may write into any of the eight adjacent chunks, even after the city was built there. */
    public static boolean intersectsGeneration(StructureWorldAccess region, BlockBox feature) {
        ChunkPos source = region instanceof ChunkRegion chunks ? chunks.getCenterPos() : new ChunkPos(feature.getCenter());
        for (int x = source.x - 1; x <= source.x + 1; x++) {
            for (int z = source.z - 1; z <= source.z + 1; z++) {
                if (!feature.intersectsXZ(x << 4, z << 4, (x << 4) + 15, (z << 4) + 15)) continue;
                var chunk = region.getChunk(x, z, ChunkStatus.STRUCTURE_REFERENCES);
                for (var entry : chunk.getStructureReferences().entrySet()) {
                    if (!(entry.getKey() instanceof MinersCity)) continue;
                    for (long ref : entry.getValue()) {
                        ChunkPos start = new ChunkPos(ref);
                        // Only the entrance shaft extends above the cavern roof.
                        int sx = start.getCenterX() + 5, sz = start.getCenterZ() + 5;
                        if (feature.getMinY() > CityPlan.FLOOR + 25
                            && !feature.intersectsXZ(sx-2, sz-2, sx+2, sz+2)) continue;
                        // A neighbouring chunk may refer to a start just outside this generation region.
                        // Respect that reference without requesting a chunk from the live server world.
                        if (!region.isChunkLoaded(start.x, start.z)) return true;
                        var city = region.getChunk(start.x, start.z, ChunkStatus.STRUCTURE_STARTS)
                            .getStructureStart(entry.getKey());
                        if (city != null && city.hasChildren() && city.getBoundingBox().intersects(feature)) return true;
                    }
                }
            }
        }
        return false;
    }

    @Override protected Optional<StructurePosition> getStructurePosition(Context c) {
        if (c.world().getBottomY()>-55) return Optional.empty();
        BlockPos at=c.chunkPos().getCenterAtY(CityPlan.FLOOR);
        int x=at.getX(), z=at.getZ();
        // Keep even the outermost tunnel within the structure reference radius of eight chunks.
        int r=80+c.random().nextInt(6)*8;
        int roof=c.chunkGenerator().getHeight(x+5,z+5,Heightmap.Type.WORLD_SURFACE_WG,c.world(),c.noiseConfig());
        int top=Math.min(c.world().getTopYInclusive(),Math.max(-15,roof+5));
        return Optional.of(new StructurePosition(at, pieces->pieces.addPiece(
            new CityPiece(new BlockBox(x-r,-55,z-r,x+r,top,z+r)))));
    }

    private static final class CityPiece extends StructurePiece {
        CityPiece(BlockBox bounds) { super(PIECE,0,bounds); }
        CityPiece(NbtCompound tag) { super(PIECE,tag); }
        @Override protected void writeNbt(StructureContext context,NbtCompound tag) {}
        @Override public void generate(StructureWorldAccess world, StructureAccessor accessor, ChunkGenerator generator,
                Random random, BlockBox clip, ChunkPos chunk, BlockPos pivot) {
            new CityBuilder(world,getBoundingBox(),clip).build();
        }
    }
}
