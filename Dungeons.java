import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;

import java.util.Random;

final class Dungeons {

    private final Chunk ch;
    private final Random rng;
    private final UWGenerator gen;
    private int ox, oz, gy;

    private Dungeons(Chunk ch, Random rng, UWGenerator gen) {
        this.ch = ch;
        this.rng = rng;
        this.gen = gen;
    }

    static void process(Chunk ch, UWGenerator gen, long seed, double chance) {
        int cx = ch.getX();
        int cz = ch.getZ();
        double mx = cx * 16 + 8;
        double mz = cz * 16 + 8;
        if (Math.hypot(mx, mz) < 115) return;
        Random r = new Random(seed ^ (cx * 341873128712L) ^ (cz * 132897987541L));
        r.nextInt();
        if (r.nextDouble() >= chance) return;
        Dungeons d = new Dungeons(ch, r, gen);
        int t = r.nextInt(100);
        if (t < 30) d.house();
        else if (t < 50) d.ruinTower();
        else if (t < 70) d.crypt();
        else d.pit();
    }

    private void origin(int w, int d) {
        ox = 1 + rng.nextInt(Math.max(1, 15 - w));
        oz = 1 + rng.nextInt(Math.max(1, 15 - d));
        int max = 0;
        for (int x = 0; x < w; x += 2) {
            for (int z = 0; z < d; z += 2) {
                int s = gen.surfaceY((ch.getX() << 4) + ox + x, (ch.getZ() << 4) + oz + z);
                if (s > max) max = s;
            }
        }
        gy = max;
    }

    private Block at(int x, int y, int z) {
        int lx = ox + x;
        int lz = oz + z;
        if (lx < 0 || lx > 15 || lz < 0 || lz > 15) return null;
        return ch.getBlock(lx, gy + y, lz);
    }

    private void set(int x, int y, int z, Material m) {
        Block b = at(x, y, z);
        if (b != null) b.setType(m, false);
    }

    private void found(int x, int z, int from) {
        for (int y = from; y >= from - 15; y--) {
            Block b = at(x, y, z);
            if (b == null || b.getType().isSolid()) return;
            b.setType(Material.DEEPSLATE_BRICKS, false);
        }
    }

    private Material wall() {
        int r = rng.nextInt(100);
        if (r < 40) return Material.DEEPSLATE_BRICKS;
        if (r < 65) return Material.CRACKED_DEEPSLATE_BRICKS;
        if (r < 80) return Material.COBBLED_DEEPSLATE;
        if (r < 90) return Material.BLACKSTONE;
        return Material.DEEPSLATE_TILES;
    }

    private Material floor() {
        int r = rng.nextInt(100);
        if (r < 55) return Material.DEEPSLATE_TILES;
        if (r < 80) return Material.COBBLED_DEEPSLATE;
        if (r < 92) return Material.CRACKED_DEEPSLATE_TILES;
        return Material.BLACKSTONE;
    }

    private void chest(int x, int y, int z, BlockFace f) {
        Block b = at(x, y, z);
        if (b == null) return;
        b.setBlockData(Bukkit.createBlockData("minecraft:chest[facing=" + f.name().toLowerCase() + "]"), false);
        Loot.fillChest(b, Loot.dungeon);
    }

    private void ladder(int x, int y, int z, BlockFace f) {
        Block b = at(x, y, z);
        if (b != null) b.setBlockData(Bukkit.createBlockData("minecraft:ladder[facing=" + f.name().toLowerCase() + "]"), false);
    }

    private void webs(int w, int d, int y0, int y1, int count) {
        for (int i = 0; i < count; i++) {
            int x = 1 + rng.nextInt(Math.max(1, w - 2));
            int z = 1 + rng.nextInt(Math.max(1, d - 2));
            int y = y0 + rng.nextInt(y1 - y0 + 1);
            Block b = at(x, y, z);
            if (b != null && b.getType().isAir()) b.setType(Material.COBWEB, false);
        }
    }

    private void lantern(int x, int y, int z) {
        Block b = at(x, y, z);
        if (b != null && b.getType().isAir()) b.setType(Material.SOUL_LANTERN, false);
    }

    private void house() {
        int w = 11;
        int d = 9;
        origin(w, d);
        for (int x = 0; x < w; x++) {
            for (int z = 0; z < d; z++) {
                found(x, z, -1);
                set(x, 0, z, floor());
                boolean edge = x == 0 || z == 0 || x == w - 1 || z == d - 1;
                if (!edge) continue;
                boolean corner = (x == 0 || x == w - 1) && (z == 0 || z == d - 1);
                boolean door = z == 0 && (x == 5 || x == 6);
                boolean window = ((z == 0 || z == d - 1) && (x == 2 || x == 8)) || ((x == 0 || x == w - 1) && (z == 3 || z == 5));
                for (int y = 1; y <= 6; y++) {
                    if (door && y <= 2) continue;
                    if (window && (y == 2 || y == 3)) continue;
                    double keep = 1.0 - (y - 1) * 0.15 + (corner ? 0.3 : 0.0);
                    if (rng.nextDouble() < keep) set(x, y, z, wall());
                }
            }
        }
        for (int z = 2; z <= 6; z += 4) {
            for (int x = 1; x < w - 1; x++) {
                if (rng.nextInt(100) < 45) set(x, 5, z, Material.DARK_OAK_PLANKS);
            }
        }
        set(5, 1, 4, Material.DARK_OAK_FENCE);
        set(5, 2, 4, Material.DARK_OAK_PRESSURE_PLATE);
        set(2, 1, 5, Material.BONE_BLOCK);
        lantern(1, 1, 1);
        webs(w, d, 1, 5, 14);
        chest(1, 1, d - 2, BlockFace.NORTH);
        if (rng.nextInt(100) < 50) chest(w - 2, 1, d - 2, BlockFace.NORTH);
    }

    private void ruinTower() {
        int s = 9;
        origin(s, s);
        for (int x = 0; x < s; x++) {
            for (int z = 0; z < s; z++) {
                double dist = Math.hypot(x - 4, z - 4);
                if (dist > 4.7) continue;
                found(x, z, -1);
                set(x, 0, z, floor());
                boolean ring = dist >= 3.3;
                if (ring) {
                    boolean door = z == 0 && (x == 3 || x == 4);
                    int top = 8 + rng.nextInt(6);
                    for (int y = 1; y <= top; y++) {
                        if (door && y <= 3) continue;
                        if (y > 6 && rng.nextInt(100) < (y - 6) * 9) continue;
                        set(x, y, z, wall());
                    }
                } else if (!(x == 4 && z == 7)) {
                    set(x, 6, z, Material.DARK_OAK_PLANKS);
                }
            }
        }
        for (int y = 1; y <= 6; y++) ladder(4, y, 7, BlockFace.NORTH);
        webs(s, s, 1, 5, 8);
        webs(s, s, 7, 10, 6);
        chest(4, 1, 2, BlockFace.NORTH);
        chest(2, 7, 4, BlockFace.EAST);
        lantern(6, 1, 4);
    }

    private void crypt() {
        int w = 13;
        int d = 9;
        origin(w, d);
        for (int x = 0; x < w; x++) {
            for (int z = 0; z < d; z++) {
                boolean edge = x == 0 || z == 0 || x == w - 1 || z == d - 1;
                for (int y = -5; y <= 0; y++) {
                    Material m;
                    if (y == -5 || y == 0 || edge) m = wall();
                    else m = Material.AIR;
                    set(x, y, z, m);
                }
                found(x, z, -6);
            }
        }
        set(6, 0, 1, Material.AIR);
        for (int y = -4; y <= -1; y++) ladder(6, y, 1, BlockFace.SOUTH);
        for (int x = 3; x <= 9; x += 3) {
            for (int z = 3; z <= 5; z += 2) {
                set(x, -4, z, Material.DEEPSLATE_BRICK_SLAB);
            }
        }
        for (int cx = 0; cx < w; cx += w - 1) {
            for (int cz = 0; cz < d; cz += d - 1) {
                for (int y = 1; y <= 2 + rng.nextInt(3); y++) set(cx, y, cz, wall());
            }
        }
        for (int x = 2; x <= 10; x += 4) set(x, 1, 4, rng.nextBoolean() ? Material.SKELETON_SKULL : Material.AIR);
        lantern(2, -4, 1);
        lantern(10, -4, 1);
        webs(w, d, -4, -1, 16);
        chest(2, -4, 6, BlockFace.NORTH);
        chest(10, -4, 6, BlockFace.NORTH);
    }

    private void pit() {
        int s = 5;
        origin(s, s);
        for (int x = 0; x < s; x++) {
            for (int z = 0; z < s; z++) {
                boolean edge = x == 0 || z == 0 || x == s - 1 || z == s - 1;
                for (int y = -6; y <= 0; y++) {
                    if (edge) set(x, y, z, wall());
                    else if (y == -6) set(x, y, z, Material.POLISHED_BLACKSTONE_BRICKS);
                    else set(x, y, z, Material.AIR);
                }
                found(x, z, -7);
                if (edge) {
                    int top = 1 + rng.nextInt(3);
                    for (int y = 1; y <= top; y++) if (rng.nextInt(100) < 55) set(x, y, z, wall());
                }
            }
        }
        for (int y = -5; y <= 0; y++) ladder(3, y, 2, BlockFace.WEST);
        chest(1, -5, 2, BlockFace.EAST);
        lantern(1, -5, 1);
    }
}
