package ru.purpir.factory;

import net.minecraft.util.math.BlockPos;
import java.util.*;

/** One blueprint per start, independent of chunk order and of the decoration RNG. */
final class FactoryPlan {
    static final int[] X={-24,-24,-24,-24,-8,8,24,24,24,24};
    static final int[] Z={24,8,-8,-24,-24,-24,-24,-8,8,24};
    final BlockPos hub;
    final long seed;
    final int style;
    final List<Integer> rooms=new ArrayList<>(), trials=new ArrayList<>(), archives=new ArrayList<>();
    final Map<Integer,Trial> tasks=new LinkedHashMap<>();
    final Set<Integer> links=new HashSet<>(), entrances=new HashSet<>(), secrets=new HashSet<>();

    static BlockPos offset(int slot) {
        return new BlockPos(X[slot%10],slot<10 ? 0 : 9,Z[slot%10]);
    }
    BlockPos room(int slot) { return hub.add(offset(slot)); }
    long key(int slot) { return seed+slot*0x9E3779B97F4A7C15L; }
    int digit(int index) { return new SplittableRandom(key(100+index)).nextInt(10); }
    Board board(int slot) {
        var board=new Board(tasks.get(slot),key(slot));
        if(board.type==Trial.ARCHIVE) for(int i=0;i<4;i++) board.code[i]=digit(i);
        return board;
    }

    FactoryPlan(long worldSeed,BlockPos hub) {
        this.hub=hub;
        seed=new SplittableRandom(worldSeed ^ hub.asLong()).nextLong();
        Random random=new Random(seed);
        style=random.nextInt(4);
        for (int i=0;i<10;i++) {
            if ((i==0 || i==9 || i==3 || i==6) && random.nextBoolean()) continue;
            rooms.add(i);
        }
        // Split the perimeter into independently accessible wings. Every segment has a hub entrance.
        var segment=new ArrayList<Integer>();
        for (int slot:rooms) {
            if (slot!=0 && slot!=3 && slot!=6 && slot!=9) segment.add(slot);
            if (rooms.contains(slot+1) && (slot==0 || slot==8 || slot==2 || slot==5 || random.nextInt(3)!=0)) {
                links.add(slot);
            } else {
                entrances.add(segment.get(random.nextInt(segment.size())));
                segment.clear();
            }
        }
        var ground=new ArrayList<>(rooms);
        Collections.shuffle(ground,random);
        int upper=3+random.nextInt(4);
        for (int i=0;i<upper;i++) rooms.add(ground.get(i)+10);
        for (int slot:rooms) if (slot>=10 && slot<19 && rooms.contains(slot+1)) links.add(slot);

        // Secret passages always belong to an actual connection, never to an exterior wall.
        var doors=new ArrayList<>(links);
        for (int s:entrances) doors.add(20+s);
        Collections.sort(doors);
        Collections.shuffle(doors,random);
        secrets.addAll(doors.subList(0,2+random.nextInt(3)));

        Collections.shuffle(ground,random);
        trials.add(ground.getFirst());
        trials.add(rooms.get(rooms.size()-1));
        var rest=new ArrayList<>(rooms);
        rest.removeAll(trials);
        Collections.shuffle(rest,random);
        trials.add(rest.removeLast());
        if (random.nextBoolean()) trials.add(rest.removeLast());
        var pool=new ArrayList<>(Arrays.asList(Trial.values()));
        Collections.shuffle(pool,random);
        for (int slot:trials) tasks.put(slot,pool.removeLast());
        if (tasks.containsValue(Trial.ARCHIVE)) archives.addAll(rest.subList(0,4));
    }
}
