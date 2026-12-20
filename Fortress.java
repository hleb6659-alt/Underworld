import org.bukkit.Material;
import org.bukkit.block.BlockFace;

final class Fortress {

    static final String[] KEEP = {"armory", "barracks", "storage", "mess", "command", "rubble", "armory", "cells", "library"};

    static Plan make(long seed) {
        Plan p = new Plan(65, 32, 65, 4, seed, "fortress");
        int g = 4;
        p.fillWall(0, 0, 0, 64, g, 64);
        for (int x = 0; x <= 64; x++) {
            for (int z = 0; z <= 64; z++) {
                int v = p.r.nextInt(100);
                p.set(x, g, z, v < 55 ? Material.COBBLED_DEEPSLATE : v < 85 ? Material.DEEPSLATE_TILES : Material.COARSE_DIRT);
            }
        }
        for (int x = 2; x <= 62; x++) {
            for (int z = 2; z <= 62; z++) {
                boolean ring = x <= 4 || x >= 60 || z <= 4 || z >= 60;
                if (!ring) continue;
                p.fillWall(x, g + 1, z, x, g + 9, z);
                if ((x + z) % 2 == 0 && (x <= 2 || x >= 62 || z <= 2 || z >= 62)) p.set(x, g + 10, z, p.wall());
            }
        }
        p.carve(30, g + 1, 2, 34, g + 6, 4);
        p.carve(31, g + 7, 2, 33, g + 7, 4);

        for (int tx : new int[]{0, 56}) {
            for (int tz : new int[]{0, 56}) tower(p, tx, tz, g);
        }

        Rooms.build(p, 20, 20, 3, 3, 8, g, 6, null, 0, 0, 0.35).forEach(rm ->
                Decor.decorate(p, rm, KEEP[p.r.nextInt(KEEP.length)], 0.55));
        p.carve(31, g + 1, 44, 33, g + 4, 44);
        for (int x = 20; x <= 44; x++) {
            for (int z = 20; z <= 44; z++) {
                boolean edge = x == 20 || x == 44 || z == 20 || z == 44;
                if (edge && (x + z) % 2 == 0) p.set(x, g + 8, z, p.wall());
            }
        }

        hut(p, 8, 10, g);
        hut(p, 8, 46, g);
        hut(p, 50, 10, g);
        hut(p, 50, 46, g);

        for (int i = 0; i < 9; i++) {
            int x = 8 + p.r.nextInt(48);
            int z = 8 + p.r.nextInt(48);
            if (x >= 18 && x <= 46 && z >= 18 && z <= 46) continue;
            if (!p.free(x, g + 1, z)) continue;
            int k = p.r.nextInt(3);
            if (k == 0) {
                p.set(x, g + 1, z, Material.DARK_OAK_FENCE);
                p.set(x, g + 2, z, Material.HAY_BLOCK);
            } else if (k == 1) {
                p.data(x, g + 1, z, Material.SOUL_CAMPFIRE, "minecraft:soul_campfire[lit=false]");
            } else {
                p.set(x, g + 1, z, Material.BARREL);
            }
        }
        for (int i = 0; i < 150; i++) {
            int x = p.r.nextInt(65);
            int z = p.r.nextInt(65);
            int y = g + 5 + p.r.nextInt(6);
            boolean ring = x <= 4 || x >= 60 || z <= 4 || z >= 60;
            if (ring && p.get(x, y, z) != null && p.get(x, y, z) != Material.AIR) p.set(x, y, z, Material.AIR);
        }
        p.spawn("guard", 32, g + 1, 12);
        p.spawn("guard", 32, g + 1, 54);
        p.spawn("guard", 32, g + 1, 32);
        return p;
    }

    private static void tower(Plan p, int tx, int tz, int g) {
        p.fillWall(tx, g + 1, tz, tx + 8, g + 17, tz + 8);
        p.carve(tx + 2, g + 1, tz + 2, tx + 6, g + 15, tz + 6);
        for (int y = g + 1; y <= g + 17; y++) p.ladder(tx + 2, y, tz + 2, BlockFace.EAST);
        p.fillWall(tx + 2, g + 16, tz + 2, tx + 6, g + 16, tz + 6);
        p.carve(tx + 2, g + 16, tz + 2, tx + 2, g + 16, tz + 2);
        p.carve(tx + 2, g + 17, tz + 2, tx + 6, g + 17, tz + 6);
        for (int x = tx; x <= tx + 8; x++) {
            for (int z = tz; z <= tz + 8; z++) {
                boolean edge = x == tx || x == tx + 8 || z == tz || z == tz + 8;
                if (edge && (x + z) % 2 == 0) p.set(x, g + 18, z, p.wall());
            }
        }
        p.chest(tx + 6, g + 1, tz + 6, BlockFace.WEST);
        p.chest(tx + 5, g + 17, tz + 5, BlockFace.NORTH);
        p.carve(tx + 3, g + 2, tz, tx + 4, g + 3, tz);
        p.hang(tx + 4, g + 15, tz + 4);
    }

    private static void hut(Plan p, int x0, int z0, int g) {
        for (int x = x0; x < x0 + 7; x++) {
            for (int z = z0; z < z0 + 5; z++) {
                boolean edge = x == x0 || x == x0 + 6 || z == z0 || z == z0 + 4;
                if (edge) {
                    for (int y = g + 1; y <= g + 4; y++) {
                        if (p.r.nextInt(100) < 100 - (y - g - 1) * 18) p.set(x, y, z, p.wall());
                    }
                } else {
                    p.set(x, g + 5, z, Material.DARK_OAK_PLANKS);
                }
            }
        }
        p.carve(x0 + 3, g + 1, z0, x0 + 3, g + 2, z0);
        p.chest(x0 + 5, g + 1, z0 + 3, BlockFace.WEST);
        p.set(x0 + 1, g + 1, z0 + 3, Material.BARREL);
        p.set(x0 + 2, g + 1, z0 + 1, Material.COBWEB);
    }
}
