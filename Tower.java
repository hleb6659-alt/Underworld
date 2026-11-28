import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.List;

final class Tower {

    static final int GY = 64;
    static final int H = 92;
    static final int CROWN = 24;
    static final double FIELD_R = 80.0;
    static final double COURT_R = 42.0;
    static final double TAU = Math.PI * 2;
    static final double TH0 = 0.55;
    static final double DT = 0.16;
    static final int LMAX = 70;
    static final int[] PADS = {20, 40, 60};
    static final int[][] PITS = {{9, 9}, {-9, 9}, {9, -9}, {-9, -9}};

    static final int K_LADDER = 0;
    static final int K_CHEST = 1;
    static final int K_LANTERN = 2;

    record Spot(int x, int h, int z, BlockFace face, int kind) {
    }

    static final List<Spot> SPOTS = buildSpots();

    private static BlockData[] wheat;
    private static BlockData farmland;
    private static BlockData light;

    private static void initData() {
        if (wheat != null) return;
        BlockData[] w = new BlockData[8];
        for (int i = 0; i < 8; i++) w[i] = Bukkit.createBlockData("minecraft:wheat[age=" + i + "]");
        farmland = Bukkit.createBlockData("minecraft:farmland[moisture=7]");
        light = Bukkit.createBlockData("minecraft:light[level=15]");
        wheat = w;
    }

    static int hash(int x, int y, int z) {
        int h = x * 734287 + y * 912931 + z * 342761;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        return h & 0x7fffffff;
    }

    static double baseR(double h) {
        double t = 1.0 - h / H;
        if (t < 0) t = 0;
        return 13.0 + 14.0 * Math.pow(t, 1.3);
    }

    static double inner(double h) {
        return baseR(h) - 3.0;
    }

    static BlockFace toCenter(int x, int z) {
        if (Math.abs(x) > Math.abs(z)) return x > 0 ? BlockFace.WEST : BlockFace.EAST;
        return z > 0 ? BlockFace.NORTH : BlockFace.SOUTH;
    }

    static int stairKind(int l, double ang, double d) {
        if (l < 1 || l > LMAX) return 0;
        double in = inner(l);
        double lo = in - 3.0;
        for (int p : PADS) {
            if (l == p) {
                lo = in - 9.0;
                break;
            }
        }
        if (d < lo || d >= in) return 0;
        double u = (ang - TH0 - 2.0 * (l - 1) * DT) % TAU;
        if (u < 0) u += TAU;
        double uu = u / DT;
        if (uu < 1.0) return 1;
        if (uu < 2.0) return 2;
        return 0;
    }

    private static List<Spot> buildSpots() {
        List<Spot> l = new ArrayList<>();
        double in0 = inner(0);
        for (int k = 0; k < 12; k++) {
            double a = 0.2618 + k * 0.5236;
            if (a > 0.4 && a < 1.0) continue;
            int cx = (int) Math.round((in0 - 1.5) * Math.cos(a));
            int cz = (int) Math.round((in0 - 1.5) * Math.sin(a));
            l.add(new Spot(cx, 1, cz, toCenter(cx, cz), K_CHEST));
            int lx = (int) Math.round(14 * Math.cos(a));
            int lz = (int) Math.round(14 * Math.sin(a));
            if (Math.abs(lx) < 7 || Math.abs(lz) < 7) l.add(new Spot(lx, 1, lz, BlockFace.SELF, K_LANTERN));
        }
        for (int pad : PADS) {
            double in = inner(pad);
            double thc = TH0 + (2.0 * (pad - 1) + 1.5) * DT;
            double[] rr = {in - 2.0, in - 4.6, in - 7.2};
            for (double r : rr) {
                int bx = (int) Math.round(r * Math.cos(thc));
                int bz = (int) Math.round(r * Math.sin(thc));
                boolean found = false;
                for (int ax = -1; ax <= 1 && !found; ax++) {
                    for (int az = -1; az <= 1 && !found; az++) {
                        int cx = bx + ax;
                        int cz = bz + az;
                        double dd = Math.hypot(cx, cz);
                        double an = Math.atan2(cz, cx);
                        if (stairKind(pad, an, dd) == 2) {
                            l.add(new Spot(cx, pad + 1, cz, toCenter(cx, cz), K_CHEST));
                            found = true;
                        }
                    }
                }
            }
        }
        int[][] vc = {{4, 4}, {-4, 4}, {4, -4}, {-4, -4}};
        for (int[] v : vc) l.add(new Spot(v[0], LMAX + 1, v[1], toCenter(v[0], v[1]), K_CHEST));
        int[][] vl = {{7, 0}, {-7, 0}, {0, 7}, {0, -7}};
        for (int[] v : vl) l.add(new Spot(v[0], LMAX + 1, v[1], BlockFace.SELF, K_LANTERN));
        for (int[] p : PITS) {
            for (int h = -5; h <= 0; h++) l.add(new Spot(p[0] + 1, h, p[1], BlockFace.WEST, K_LADDER));
            l.add(new Spot(p[0] - 1, -5, p[1], BlockFace.EAST, K_CHEST));
        }
        return l;
    }

    private static boolean gate(int x, int z, int h) {
        if (h < 1 || h > 8) return false;
        boolean alongX = Math.abs(x) > Math.abs(z);
        int l = alongX ? Math.abs(z) : Math.abs(x);
        if (l > 2) return false;
        return h <= (l == 2 ? 6 : 8);
    }

    private static Material shellMat(int x, int h, int z, boolean rib) {
        int r = hash(x, h, z) % 100;
        if (rib) return r < 70 ? Material.POLISHED_BLACKSTONE_BRICKS : Material.BLACKSTONE;
        if (r < 42) return Material.DEEPSLATE_BRICKS;
        if (r < 62) return Material.CRACKED_DEEPSLATE_BRICKS;
        if (r < 78) return Material.DEEPSLATE_TILES;
        if (r < 90) return Material.BLACKSTONE;
        if (r < 97) return Material.POLISHED_BLACKSTONE_BRICKS;
        return Material.COBBLED_DEEPSLATE;
    }

    private static Material floorMat(int x, int z, double d) {
        if (d < 2.0) return Material.CRYING_OBSIDIAN;
        if (d < 5.0) return Material.POLISHED_BLACKSTONE;
        if (d >= 8.0 && d < 9.0) return Material.SOUL_SOIL;
        int r = hash(x, 0, z) % 100;
        if (r < 60) return Material.DEEPSLATE_TILES;
        if (r < 85) return Material.POLISHED_DEEPSLATE;
        return Material.CRACKED_DEEPSLATE_TILES;
    }

    static Material block(int x, int h, int z, double d, double ang) {
        for (int[] p : PITS) {
            int dx = x - p[0];
            int dz = z - p[1];
            if (Math.abs(dx) <= 2 && Math.abs(dz) <= 2 && h >= -6 && h <= 0) {
                if (Math.abs(dx) == 2 || Math.abs(dz) == 2) return Material.DEEPSLATE_BRICKS;
                if (h == -6) return Material.POLISHED_BLACKSTONE_BRICKS;
                return Material.AIR;
            }
        }
        if (h < 0 || h > H + CROWN) return null;
        if (h > H) {
            int k = h - H;
            if (k < 2) return d <= baseR(H) + 1.0 ? Material.DEEPSLATE_TILES : null;
            if (d <= 4.0 * (1.0 - (k - 2) / 22.0)) {
                return (k > 19 && d < 1.3) ? Material.SEA_LANTERN : Material.BLACKSTONE;
            }
            if (k - 2 < 14) {
                for (int i = 0; i < 4; i++) {
                    double a = Math.PI / 4 + i * Math.PI / 2;
                    double sx = 10.0 * Math.cos(a);
                    double sz = 10.0 * Math.sin(a);
                    if (Math.hypot(x - sx, z - sz) <= 2.4 * (1.0 - (k - 2) / 14.0)) {
                        return Material.POLISHED_BLACKSTONE_BRICKS;
                    }
                }
            }
            return null;
        }
        double t = 1.0 - (double) h / H;
        double R = baseR(h);
        double phase = 10 * ang + h * 0.04;
        double cs = Math.cos(phase);
        double rib = 4.5 * Math.pow(Math.max(0.0, cs), 3) * (0.4 + 0.6 * t);
        double hs = h + 3.0 * Math.sin(ang * 2 + h * 0.02);
        double ledge = (h > 4 && Math.floorMod((int) Math.floor(hs), 22) < 3) ? 4.5 * (0.4 + 0.6 * t) : 0.0;
        double plinth = h < 5 ? (5 - h) * 1.4 : 0.0;
        double outer = R + rib + ledge + plinth;
        if (d > outer) return null;
        double in = R - 3.0;
        if (h == 0) return floorMat(x, z, d);
        boolean cap = h >= H - 4;
        if (d >= in || cap) {
            if (!cap && gate(x, z, h)) return Material.AIR;
            if (!cap && h >= 14 && h <= H - 10) {
                int m = h % 13;
                if (m >= 3 && m <= 9 && cs < -0.6) {
                    int idx = (int) Math.floor(phase / TAU) + h / 13;
                    return Math.floorMod(idx, 3) == 0 ? Material.AIR : Material.CYAN_STAINED_GLASS;
                }
            }
            return shellMat(x, h, z, rib > 1.6);
        }
        int k = stairKind(h, ang, d);
        if (h == LMAX) return k == 1 ? Material.POLISHED_BLACKSTONE_BRICK_SLAB : Material.POLISHED_BLACKSTONE_BRICKS;
        if (k == 1) return Material.POLISHED_BLACKSTONE_BRICK_SLAB;
        if (k == 2) return Material.POLISHED_BLACKSTONE_BRICKS;
        if (h >= 2 && h <= LMAX && stairKind(h - 1, ang, d) == 2 && hash(x, h, z) % 19 == 0) {
            return Material.SOUL_LANTERN;
        }
        return null;
    }

    static Location home(World w) {
        return new Location(w, 0.5, GY + 1, 0.5);
    }

    private static void clear(Chunk ch, int lx, int y, int lz) {
        Block b = ch.getBlock(lx, y, lz);
        if (!b.getType().isAir()) b.setType(Material.AIR, false);
    }

    static boolean process(Chunk ch, boolean full) {
        int bx = ch.getX() << 4;
        int bz = ch.getZ() << 4;
        double cx = Math.max(bx, Math.min(0, bx + 15));
        double cz = Math.max(bz, Math.min(0, bz + 15));
        if (Math.hypot(cx, cz) > FIELD_R + 2) return false;
        initData();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int wx = bx + lx;
                int wz = bz + lz;
                double d = Math.hypot(wx, wz);
                if (d > FIELD_R + 0.5) continue;
                if (full) {
                    if (d >= COURT_R && d < FIELD_R - 1.5) {
                        for (int y = GY + 1; y <= GY + 10; y++) clear(ch, lx, y, lz);
                    }
                    if (d <= COURT_R) {
                        for (int y = GY - 12; y < GY; y++) {
                            ch.getBlock(lx, y, lz).setType(y >= GY - 5 ? Material.DIRT : Material.DEEPSLATE, false);
                        }
                    }
                }
                Block g = ch.getBlock(lx, GY, lz);
                if (d < COURT_R) {
                    int r = hash(wx, 1, wz) % 100;
                    g.setType(r < 60 ? Material.COBBLED_DEEPSLATE : r < 85 ? Material.DEEPSLATE_TILES : Material.BLACKSTONE, false);
                } else if (d < FIELD_R - 1.5) {
                    boolean path = Math.abs(wx) <= 1 || Math.abs(wz) <= 1 || (d >= 52 && d < 54);
                    if (path) {
                        int r = hash(wx, 2, wz) % 100;
                        g.setType(r < 55 ? Material.COBBLED_DEEPSLATE : r < 85 ? Material.DEEPSLATE_TILES : Material.BLACKSTONE, false);
                    } else {
                        g.setBlockData(farmland, false);
                        ch.getBlock(lx, GY + 1, lz).setBlockData(wheat[4 + hash(wx, 3, wz) % 4], false);
                    }
                    if (Math.floorMod(wx, 5) == 2 && Math.floorMod(wz, 5) == 2) {
                        ch.getBlock(lx, GY + 2, lz).setBlockData(light, false);
                    }
                }
                if (d <= COURT_R) {
                    double ang = Math.atan2(wz, wx);
                    for (int h = -6; h <= H + CROWN; h++) {
                        Material m = block(wx, h, wz, d, ang);
                        if (m != null) ch.getBlock(lx, GY + h, lz).setType(m, false);
                        else if (full && h >= 1) clear(ch, lx, GY + h, lz);
                    }
                }
            }
        }
        for (Spot s : SPOTS) {
            if ((s.x() >> 4) != ch.getX() || (s.z() >> 4) != ch.getZ()) continue;
            place(ch.getBlock(s.x() & 15, GY + s.h(), s.z() & 15), s);
        }
        return true;
    }

    private static void place(Block b, Spot s) {
        String face = s.face().name().toLowerCase();
        switch (s.kind()) {
            case K_LADDER:
                b.setBlockData(Bukkit.createBlockData("minecraft:ladder[facing=" + face + "]"), false);
                break;
            case K_LANTERN:
                b.setType(Material.SOUL_LANTERN, false);
                break;
            default:
                b.setBlockData(Bukkit.createBlockData("minecraft:chest[facing=" + face + "]"), false);
                Loot.fillChest(b, Loot.tower);
                break;
        }
    }

    static void restoreAll(World w, NamespacedKey key, long epoch, Plugin pl) {
        final List<int[]> list = new ArrayList<>();
        for (int cx = -6; cx <= 5; cx++) {
            for (int cz = -6; cz <= 5; cz++) {
                double nx = Math.max(cx * 16, Math.min(0, cx * 16 + 15));
                double nz = Math.max(cz * 16, Math.min(0, cz * 16 + 15));
                if (Math.hypot(nx, nz) > FIELD_R + 2) continue;
                if (w.isChunkLoaded(cx, cz)) list.add(new int[]{cx, cz});
            }
        }
        new BukkitRunnable() {
            private int i;

            @Override
            public void run() {
                for (int k = 0; k < 2 && i < list.size(); k++) {
                    int[] c = list.get(i++);
                    Chunk ch = w.getChunkAt(c[0], c[1]);
                    process(ch, true);
                    ch.getPersistentDataContainer().set(key, PersistentDataType.LONG, epoch);
                }
                if (i >= list.size()) cancel();
            }
        }.runTaskTimer(pl, 1L, 1L);
    }
}
