import org.bukkit.Material;
import org.bukkit.block.BlockFace;

import java.util.List;

final class Mansion {

    static final String[] LOW = {"dining", "kitchen", "storage", "study", "library", "trophy", "chapel", "bedroom", "rubble", "dining", "library"};
    static final String[] UP = {"bedroom", "bedroom", "bedroom", "study", "library", "chapel", "trophy", "rubble", "bedroom", "storage"};

    static Plan make(long seed) {
        Plan p = new Plan(49, 40, 33, 6, seed, "mansion");
        int f1 = 6;
        int f2 = 13;
        p.fillWall(0, 0, 0, 48, 5, 32);
        int[] hall = {2, 1, 3, 2};
        List<Rooms.Room> up = Rooms.build(p, 0, 0, 6, 4, 8, f2, 6, hall, 2, 0, 0.35);
        List<Rooms.Room> low = Rooms.build(p, 0, 0, 6, 4, 8, f1, 6, hall, 1, 7, 0.35);

        for (int k = 0; k <= 13; k++) {
            int x = 17 + k;
            int layer = f1 + 1 + k / 2;
            for (int z = 11; z <= 13; z++) {
                if (layer - 1 >= f1 + 1) p.fill(x, f1 + 1, z, x, layer - 1, z, Material.DEEPSLATE_BRICKS);
                p.set(x, layer, z, k % 2 == 0 ? Material.DEEPSLATE_BRICK_SLAB : Material.DEEPSLATE_BRICKS);
            }
        }
        p.fill(31, f2, 11, 31, f2, 13, Material.DEEPSLATE_BRICKS);
        p.carve(32, f2 + 1, 11, 32, f2 + 3, 13);

        p.carve(23, f1 + 1, 0, 25, f1 + 4, 0);
        p.carve(23, f1 + 1, 32, 25, f1 + 4, 32);
        for (int x = 4; x <= 44; x += 4) {
            if (x >= 22 && x <= 26) continue;
            for (int f : new int[]{f1, f2}) {
                p.carve(x, f + 2, 0, x, f + 4, 0);
                p.carve(x, f + 2, 32, x, f + 4, 32);
            }
        }
        for (int z = 4; z <= 28; z += 4) {
            for (int f : new int[]{f1, f2}) {
                p.carve(0, f + 2, z, 0, f + 4, z);
                p.carve(48, f + 2, z, 48, f + 4, z);
            }
        }

        for (int t = 0; t <= 16; t++) {
            int y = 21 + t;
            Material roof = t % 5 == 4 ? Material.DARK_OAK_PLANKS : Material.DEEPSLATE_TILES;
            p.fill(0, y, t, 48, y, t + 1, roof);
            p.fill(0, y, 31 - t, 48, y, 32 - t, roof);
            p.fill(0, y, t, 0, y, 32 - t, Material.DEEPSLATE_BRICKS);
            p.fill(48, y, t, 48, y, 32 - t, Material.DEEPSLATE_BRICKS);
        }
        for (int i = 0; i < 260; i++) {
            int x = p.r.nextInt(49);
            int t = p.r.nextInt(17);
            int z = p.r.nextBoolean() ? t : 32 - t;
            p.set(x, 21 + t, z, Material.AIR);
        }
        for (int i = 0; i < 170; i++) {
            int y = f1 + 1 + p.r.nextInt(14);
            int x = p.r.nextInt(49);
            int z = p.r.nextBoolean() ? 0 : 32;
            if (p.get(x, y, z) != null && p.get(x, y, z) != Material.AIR) p.set(x, y, z, Material.AIR);
            int z2 = 1 + p.r.nextInt(31);
            int x2 = p.r.nextBoolean() ? 0 : 48;
            if (p.get(x2, y, z2) != null && p.get(x2, y, z2) != Material.AIR) p.set(x2, y, z2, Material.AIR);
        }

        for (Rooms.Room rm : low) {
            if (rm.hall()) {
                hall(p, rm);
            } else {
                Decor.decorate(p, rm, LOW[p.r.nextInt(LOW.length)], 0.45);
            }
        }
        for (Rooms.Room rm : up) {
            Decor.decorate(p, rm, UP[p.r.nextInt(UP.length)], 0.45);
        }
        p.spawn("mansion", 24, f1 + 1, 18);
        return p;
    }

    private static void hall(Plan p, Rooms.Room rm) {
        int y = rm.floor() + 1;
        for (int x = rm.x1(); x <= rm.x2(); x++) {
            for (int z = 15; z <= 17; z++) {
                if (p.free(x, y, z)) p.set(x, y, z, Material.BLACK_CARPET);
            }
        }
        for (int x : new int[]{20, 28}) {
            for (int z : new int[]{10, 22}) {
                for (int h = 0; h < 4; h++) p.set(x, y + h, z, Material.POLISHED_BLACKSTONE_BRICKS);
                if (p.free(x, rm.floor() + rm.height(), z)) p.hang(x, rm.floor() + rm.height(), z);
            }
        }
        p.set(24, y, 21, Material.CRYING_OBSIDIAN);
        Decor.decorate(p, rm, "trophy", 0.9);
    }
}
