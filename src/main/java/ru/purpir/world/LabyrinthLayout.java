package ru.purpir.world;

import java.util.SplittableRandom;

/** Reconstruct nearby passages from the world seed, independently of chunk order. */
final class LabyrinthLayout {
    private static final int CELL = 24;
    private static final int LAYERS = 3;
    private static final int MAX_SPUR = 13;
    private static final int BEND = 4;
    // A link joins adjacent cells and can bend, branch and widen by one block.
    private static final int MARGIN = BEND + MAX_SPUR + 1;

    @FunctionalInterface
    interface Cut {
        void column(int x, int y, int z, int height);
    }

    private record Node(int x, int y, int z) {}

    private final long seed;
    private final int minX, minZ;
    private final Cut cut;

    LabyrinthLayout(long seed, int minX, int minZ, Cut cut) {
        this.seed = seed;
        this.minX = minX;
        this.minZ = minZ;
        this.cut = cut;
    }

    void generate() {
        for (int i = Math.floorDiv(minX - MARGIN, CELL) - 1; i <= Math.floorDiv(minX + 15 + MARGIN, CELL); i++) {
            for (int j = Math.floorDiv(minZ - MARGIN, CELL) - 1; j <= Math.floorDiv(minZ + 15 + MARGIN, CELL); j++) {
                for (int layer = 0; layer < LAYERS; layer++) {
                    var random = random(i, j, layer);
                    Node from = node(random, i, j, layer);
                    if (random.nextInt(5) != 0) passage(random.split(), from, node(i + 1, j, layer), true);
                    if (random.nextInt(5) != 0) passage(random.split(), from, node(i, j + 1, layer), true);
                    if (layer + 1 < LAYERS && random.nextInt(4) == 0) {
                        Node above = node(i, j, layer + 1);
                        Node lip = new Node(from.x, above.y, from.z);
                        column(from.x, from.y, from.z, above.y - from.y + 2);
                        passage(random.split(), lip, above, false);
                    }
                    if (random.nextInt(24) == 0) cavern(random, from);
                }
            }
        }
    }

    private SplittableRandom random(int i, int j, int layer) {
        return new SplittableRandom(seed ^ i * 0x632BE59BD9B4E019L ^ j * 0x9E3779B97F4A7C15L
            ^ layer * 0xD1B54A32D192ED03L);
    }

    private Node node(int i, int j, int layer) {
        return node(random(i, j, layer), i, j, layer);
    }

    private Node node(SplittableRandom random, int i, int j, int layer) {
        return new Node(i * CELL + random.nextInt(6, 18), -44 + layer * 15 + random.nextInt(-2, 3),
            j * CELL + random.nextInt(6, 18));
    }

    private void passage(SplittableRandom random, Node a, Node b, boolean branches) {
        // Each child has its own random stream, so clipping never changes other links.
        int reach = branches ? MARGIN : BEND + 1;
        if (Math.max(a.x, b.x) + reach < minX || Math.min(a.x, b.x) - reach > minX + 15
                || Math.max(a.z, b.z) + reach < minZ || Math.min(a.z, b.z) - reach > minZ + 15) return;

        int dx = b.x - a.x, dz = b.z - a.z;
        boolean alongX = Math.abs(dx) >= Math.abs(dz);
        int length = Math.max(Math.abs(dx), Math.abs(dz));
        if (length == 0) return;
        int bend = random.nextInt(-BEND, BEND + 1);
        int rise = random.nextInt(-2, 3);
        int nextBranch = random.nextInt(3, 7);
        int side = random.nextBoolean() ? 1 : -1;
        int width = 1, height = 2, nextChange = 0;
        int lastX = a.x, lastY = a.y, lastZ = a.z;
        for (int step = 0; step <= length; step++) {
            double t = (double) step / length;
            double curve = Math.sin(Math.PI * t);
            int x = a.x + (int) Math.round(dx * t + (alongX ? 0 : bend * curve));
            int z = a.z + (int) Math.round(dz * t + (alongX ? bend * curve : 0));
            int y = a.y + (int) Math.round((b.y - a.y) * t + rise * curve);
            if (step == nextChange) {
                width = random.nextInt(4) == 0 ? random.nextInt(2, 4) : 1;
                height = random.nextInt(3) == 0 ? 3 : 2;
                nextChange += random.nextInt(3, 7);
            }
            // Fill the inside corner, including headroom for a one-block step.
            int bottom = Math.min(lastY, y), clearance = height + Math.abs(y - lastY);
            column(lastX, bottom, lastZ, clearance);
            int offset = alongX ? lastZ : lastX;
            int end = alongX ? z : x;
            while (offset != end) {
                column(alongX ? x : offset, bottom, alongX ? offset : z, clearance);
                offset += Integer.signum(end - offset);
            }
            for (int w = -(width / 2); w <= (width - 1) / 2; w++) {
                column(alongX ? x : x + w, bottom, alongX ? z + w : z, clearance);
            }
            if (branches && step == nextBranch && length - step > 2) {
                int distance = side * random.nextInt(5, MAX_SPUR + 1);
                int drift = random.nextInt(-4, 5);
                Node tip = new Node(x + (alongX ? drift : distance), y + random.nextInt(-2, 3),
                    z + (alongX ? distance : drift));
                passage(random.split(), new Node(x, y, z), tip, false);
                if (random.nextInt(4) != 0) side = -side;
                nextBranch += random.nextInt(4, 9);
            }
            lastX = x;
            lastY = y;
            lastZ = z;
        }
    }

    private void cavern(SplittableRandom random, Node center) {
        int rx = random.nextInt(8, 13), rz = random.nextInt(7, 12);
        for (int x = minX; x < minX + 16; x++) {
            for (int z = minZ; z < minZ + 16; z++) {
                double dx = (double) (x - center.x) / rx, dz = (double) (z - center.z) / rz;
                double radius = 1 - dx * dx - dz * dz + 0.1 * Math.sin(x * 0.8 + z * 0.5);
                if (radius > 0) {
                    int arch = (int) (5 * Math.sqrt(radius));
                    column(x, center.y - arch / 2, z, 2 + arch + arch / 2);
                }
            }
        }
    }

    private void column(int x, int y, int z, int height) {
        if (x >= minX && x < minX + 16 && z >= minZ && z < minZ + 16) {
            cut.column(x, y, z, height);
        }
    }
}
