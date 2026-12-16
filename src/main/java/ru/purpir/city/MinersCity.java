package ru.purpir.city;

import com.mojang.serialization.MapCodec;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.structure.*;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.*;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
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
