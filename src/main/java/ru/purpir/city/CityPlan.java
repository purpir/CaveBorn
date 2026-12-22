package ru.purpir.city;

import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.gen.structure.Structure;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.ChunkPos;
import java.util.*;

import static ru.purpir.city.CityPlan.District.*;

public final class CityPlan {
    public enum District {
        PLAZA, STATION, HOUSING, FOUNDRY, WAREHOUSE, BARRACKS, LAB, POWER, HALL, MINE;
        public String key() { return "city.caveborn." + name().toLowerCase(Locale.ROOT); }
        public CitizenKind boss() {
            return switch (this) {
                case WAREHOUSE -> CitizenKind.WAREHOUSE_WARDEN;
                case LAB -> CitizenKind.MAD_ENGINEER;
                case MINE -> CitizenKind.DEEP_BORER;
                case HALL -> CitizenKind.MINER_KING;
                default -> null;
            };
        }
    }

    public static final int FLOOR = -40;
    public final BlockPos center;
    public final int radius, pitch, track;
    final Map<District, BlockPos> sites = new EnumMap<>(District.class);

    public CityPlan(BlockBox bounds) {
        center = bounds.getCenter().withY(FLOOR);
        radius = center.getX()-bounds.getMinX();
        pitch = radius-27;
        track = pitch+18;
        List<District> pool = new ArrayList<>(List.of(HOUSING, FOUNDRY, WAREHOUSE, BARRACKS, LAB, POWER, HALL));
        Collections.shuffle(pool, new Random(center.asLong() ^ (radius*67979L)));
        sites.put(PLAZA, center);
        sites.put(MINE, center.down(12));
        for (int z=-1;z<=1;z++) for (int x=-1;x<=1;x++) {
            if (x==0 && z==0) continue;
            sites.put(x==0 && z==1 ? STATION : pool.removeLast(), center.add(x*pitch,0,z*pitch));
        }
    }

    public BlockPos at(District d) { return sites.get(d); }

    public BlockBox warehouseBounds() {
        var at = at(WAREHOUSE);
        return BlockBox.create(at.add(-15,0,-13),at.add(15,15,13));
    }

    public boolean warehouseProtected(ServerWorld world) {
        return CityEvents.warehouseProtected(world,this);
    }
    int waterDepth(int x,int z) {
        if(x>18 && x<pitch-14 && z<-14 && z>-pitch+13) return 6;
        return Math.abs(Math.abs(x)-pitch/2)<=4 ? 4 : 0;
    }
    public District nearest(BlockPos p) {
        if (p.getY() < FLOOR-6 && Math.abs(p.getX()-center.getX()) < 23 && Math.abs(p.getZ()-center.getZ()) < 23) return MINE;
        District nearest = PLAZA;
        double best = Double.MAX_VALUE;
        for (var entry : sites.entrySet()) {
            double dist=entry.getValue().getSquaredDistance(p);
            if (entry.getKey()!=MINE && dist<best) {
                nearest=entry.getKey();
                best=dist;
            }
        }
        return nearest;
    }

    public static CityPlan find(ServerWorld world, BlockPos pos) {
        if (pos.getY() < FLOOR-15 || pos.getY() > FLOOR+27) return null;
        var accessor=world.getStructureAccessor();
        if (!accessor.hasStructureReferences(pos)) return null;
        for (var start : accessor.getStructureStarts(new ChunkPos(pos), s -> s instanceof MinersCity)) {
            if (start.getBoundingBox().contains(pos)) return new CityPlan(start.getBoundingBox());
        }
        return null;
    }
}
