import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

final class Palace {

    static final int CX = 1000;
    static final int CZ = 1000;
    static final int SX = 129;
    static final int SZ = 177;
    static final int SY = 118;
    static final int GL = 6;
    static final int GY = 64;
    static final int BX = CX - SX / 2;
    static final int BZ = CZ - SZ / 2;
    static final int BY = GY - GL;
    static final int GATE_Z = 37;
    static final int HALF_X = SX / 2;
    static final int HALF_Z = SZ / 2;
    static final int CAGE_MIN = 50;
    static final int CAGE_MAX = 200;

    interface Sink {
        void put(int x, int y, int z, Material m, String data);
    }

    static final class Cage {
        final int x, y, z, chain;
        final boolean captive;

        Cage(int x, int y, int z, int chain, boolean captive) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.chain = chain;
            this.captive = captive;
        }
    }

    static volatile boolean gateClosed;
    private static final Material CHAIN = pickChain();
    private static Plan plan;
    private static List<Cage> cages;
    private static int cageCount = 70;
    private static final Map<String, BlockData> DATA = new HashMap<>();
    private static final List<int[]> GATE = new ArrayList<>();
    private static final Set<Long> GATE_KEYS = new HashSet<>();

    private static Material pickChain() {
        Material m = Material.getMaterial("IRON_CHAIN");
        if (m == null) m = Material.getMaterial("CHAIN");
        return m;
    }

    static void configure(int cageN) {
        cageCount = Math.max(0, cageN);
        synchronized (Palace.class) {
            cages = null;
        }
    }

    // ---------- зоны ----------

    static boolean within(double x, double z, double r) {
        return Math.hypot(x - CX, z - CZ) <= r;
    }

    static double plateau(int x, int z) {
        double dx = Math.max(Math.abs(x - CX) - (HALF_X + 30), 0);
        double dz = Math.max(Math.abs(z - CZ) - (HALF_Z + 30), 0);
        double d = Math.hypot(dx, dz);
        double t = 1.0 - d / 70.0;
        if (t <= 0) return 0;
        if (t >= 1) return 1;
        return t * t * (3 - 2 * t);
    }

    static boolean inside(Location l) {
        double x = l.getX();
        double z = l.getZ();
        double y = l.getY();
        return x >= BX + 39 && x <= BX + 90 && z >= BZ + 39 && z <= BZ + 143
                && y >= BY + GL - 2 && y <= BY + GL + 36;
    }

    static boolean arena(Location l) {
        double x = l.getX();
        double z = l.getZ();
        return x >= BX + 30 && x <= BX + 98 && z >= BZ + GATE_Z - 3 && z <= BZ + 150;
    }

    static boolean relevant(Chunk c) {
        double mx = c.getX() * 16 + 8;
        double mz = c.getZ() * 16 + 8;
        return Math.abs(mx - CX) <= HALF_X + CAGE_MAX + 20 && Math.abs(mz - CZ) <= HALF_Z + CAGE_MAX + 20;
    }

    static Location roomPoint(World w, int lx, int lz) {
        return new Location(w, BX + lx + 0.5, BY + GL + 1, BZ + lz + 0.5);
    }

    static Location entrance(World w) {
        return new Location(w, CX + 0.5, GY + 1, BZ + 30.5);
    }

    static boolean isGateBlock(Block b) {
        plan();
        int lx = b.getX() - BX;
        int ly = b.getY() - BY;
        int lz = b.getZ() - BZ;
        if (lz != GATE_Z) return false;
        return GATE_KEYS.contains(key(lx, ly));
    }

    private static long key(int x, int y) {
        return ((long) x << 20) | (long) y;
    }

    static void setGate(World w, boolean closed) {
        plan();
        for (int[] c : GATE) {
            Block b = w.getBlockAt(BX + c[0], BY + c[1], BZ + GATE_Z);
            if (closed) {
                if (b.getType().isAir()) b.setBlockData(data("minecraft:iron_bars[east=true,west=true]"), false);
            } else if (b.getType() == Material.IRON_BARS) {
                b.setType(Material.AIR, false);
            }
        }
    }

    // ---------- клетки снаружи ----------

    static synchronized List<Cage> cages() {
        if (cages != null) return cages;
        List<Cage> out = new ArrayList<>();
        Random r = new Random(48151623L);
        int guard = 0;
        while (out.size() < cageCount && guard++ < 20000) {
            double x = CX + (r.nextDouble() * 2 - 1) * (HALF_X + CAGE_MAX);
            double z = CZ + (r.nextDouble() * 2 - 1) * (HALF_Z + CAGE_MAX);
            double dx = Math.max(Math.abs(x - CX) - HALF_X, 0);
            double dz = Math.max(Math.abs(z - CZ) - HALF_Z, 0);
            double d = Math.hypot(dx, dz);
            if (d < CAGE_MIN || d > CAGE_MAX) continue;
            int y = 92 + r.nextInt(96);
            int ix = (int) Math.round(x);
            int iz = (int) Math.round(z);
            boolean ok = true;
            for (Cage c : out) {
                double ddx = c.x - ix;
                double ddy = c.y - y;
                double ddz = c.z - iz;
                if (ddx * ddx + ddy * ddy + ddz * ddz < 30.0 * 30.0) {
                    ok = false;
                    break;
                }
            }
            if (!ok) continue;
            out.add(new Cage(ix, y, iz, 5 + r.nextInt(8), r.nextInt(100) < 40));
        }
        cages = out;
        return out;
    }

    static void cage(Sink s, int cx, int y0, int cz, int chain) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                s.put(cx + dx, y0, cz + dz, Material.DEEPSLATE_BRICKS, null);
            }
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                boolean w = ring(dx - 1, dz);
                boolean n = ring(dx, dz - 1);
                boolean so = ring(dx, dz + 1);
                String d = "minecraft:iron_bars[east=" + ring(dx + 1, dz) + ",west=" + w + ",north=" + n + ",south=" + so + "]";
                for (int h = 1; h <= 4; h++) s.put(cx + dx, y0 + h, cz + dz, Material.IRON_BARS, d);
            }
        }
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                s.put(cx + dx, y0 + 5, cz + dz, Material.DEEPSLATE_BRICKS, null);
            }
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                s.put(cx + dx, y0 + 6, cz + dz, Material.POLISHED_BLACKSTONE_BRICKS, null);
            }
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                s.put(cx + dx, y0 + 7, cz + dz, Material.BLACKSTONE, null);
            }
        }
        s.put(cx, y0 + 8, cz, Material.POLISHED_BLACKSTONE_BRICKS, null);
        for (int h = 0; h < chain; h++) {
            s.put(cx, y0 + 9 + h, cz, CHAIN, CHAIN.getKey() + "[axis=y]");
        }
        int[][] corners = {{-2, -2}, {2, -2}, {-2, 2}, {2, 2}};
        for (int[] c : corners) {
            s.put(cx + c[0], y0 - 1, cz + c[1], Material.SOUL_LANTERN, "minecraft:soul_lantern[hanging=true]");
        }
    }

    private static boolean ring(int dx, int dz) {
        return Math.abs(dx) <= 1 && Math.abs(dz) <= 1 && !(dx == 0 && dz == 0);
    }

    // ---------- план дворца ----------

    static synchronized Plan plan() {
        if (plan == null) plan = build();
        return plan;
    }

    private static Material gray(Random r) {
        int v = r.nextInt(100);
        return v < 60 ? Material.STONE_BRICKS : v < 82 ? Material.CRACKED_STONE_BRICKS : Material.POLISHED_ANDESITE;
    }

    private static void cyl(Plan p, int cx, int cz, int r, int y0, int y1) {
        for (int y = y0; y <= y1; y++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dz * dz <= r * r + 1) p.set(cx + dx, y, cz + dz, p.wall());
                }
            }
        }
    }

    private static void belt(Plan p, int cx, int cz, int r, int y) {
        for (int dx = -r - 1; dx <= r + 1; dx++) {
            for (int dz = -r - 1; dz <= r + 1; dz++) {
                int d = dx * dx + dz * dz;
                if (d > r * r + 1 && d <= (r + 1) * (r + 1) + 1) p.set(cx + dx, y, cz + dz, Material.WARPED_WART_BLOCK);
            }
        }
    }

    private static void cone(Plan p, int cx, int cz, double rad, int y0, int h) {
        for (int k = 0; k < h; k++) {
            double rr = rad * (1.0 - (double) k / h);
            int ir = (int) Math.ceil(rr);
            Material m = k % 4 == 3 ? Material.POLISHED_BLACKSTONE_BRICKS : Material.BLACKSTONE;
            for (int dx = -ir; dx <= ir; dx++) {
                for (int dz = -ir; dz <= ir; dz++) {
                    if (dx * dx + dz * dz <= rr * rr + 0.5) p.set(cx + dx, y0 + k, cz + dz, m);
                }
            }
        }
        p.set(cx, y0 + h, cz, Material.POLISHED_BLACKSTONE_BRICKS);
        p.set(cx, y0 + h + 1, cz, Material.LIGHTNING_ROD);
    }

    private static void tower(Plan p, int cx, int cz, int r, int top, double coneR, int coneH) {
        cyl(p, cx, cz, r, GL + 1, top);
        belt(p, cx, cz, r, top - 2);
        belt(p, cx, cz, r, GL + 12);
        for (int a = 0; a < 4; a++) {
            int wx = cx + (a == 0 ? r : a == 1 ? -r : 0);
            int wz = cz + (a == 2 ? r : a == 3 ? -r : 0);
            for (int h = 0; h < 6; h++) p.set(wx, top - 12 + h, wz, Material.CYAN_STAINED_GLASS);
        }
        cone(p, cx, cz, coneR, top + 1, coneH);
    }

    private static void buttress(Plan p, int fx, int fz, int ox, int oz, int h) {
        int px = oz != 0 ? 1 : 0;
        int pz = ox != 0 ? 1 : 0;
        for (int w = -1; w <= 1; w++) {
            for (int t = 1; t <= 3; t++) {
                int x = fx + ox * t + px * w;
                int z = fz + oz * t + pz * w;
                for (int y = GL + 1; y <= GL + h; y++) p.set(x, y, z, p.wall());
            }
        }
        int tx = fx + ox * 3;
        int tz = fz + oz * 3;
        for (int y = GL + 3; y <= GL + h - 2; y++) p.set(tx, y, tz, Material.WARPED_WART_BLOCK);
        int mx = fx + ox * 2;
        int mz = fz + oz * 2;
        for (int k = 1; k <= 4; k++) p.set(mx, GL + h + k, mz, Material.POLISHED_BLACKSTONE_BRICKS);
        p.set(mx, GL + h + 5, mz, Material.LIGHTNING_ROD);
    }

    private static void window(Plan p, int fx, int fz, int ox, int oz, int y0, int h) {
        int px = oz != 0 ? 1 : 0;
        int pz = ox != 0 ? 1 : 0;
        for (int w = 0; w < 2; w++) {
            for (int y = y0; y < y0 + h; y++) p.set(fx + px * w, y, fz + pz * w, Material.CYAN_STAINED_GLASS);
        }
        for (int w = -1; w <= 2; w++) {
            p.set(fx + px * w, y0 - 1, fz + pz * w, Material.POLISHED_BLACKSTONE_BRICKS);
            p.set(fx + px * w, y0 + h, fz + pz * w, Material.POLISHED_BLACKSTONE_BRICKS);
        }
    }

    private static void crenel(Plan p, int x1, int z1, int x2, int z2, int y) {
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                boolean edge = x == x1 || x == x2 || z == z1 || z == z2;
                if (edge && (x + z) % 2 == 0) p.set(x, y, z, p.wall());
            }
        }
    }

    private static void arch(Plan p, int cxm, int z0, int z1, int half, int rect, int point) {
        int g = GL;
        p.carve(cxm - half, g + 1, z0, cxm + half, g + rect, z1);
        for (int k = 1; k <= point; k++) {
            int hw = half - k;
            if (hw < 0) break;
            p.carve(cxm - hw, g + rect + k, z0, cxm + hw, g + rect + k, z1);
        }
    }

    private static String stair(String facing) {
        return "minecraft:stone_brick_stairs[facing=" + facing + ",half=bottom,shape=straight]";
    }

    private static Plan build() {
        final int g = GL;
        Plan p = new Plan(SX, SY, SZ, GL, 20261220L, "palace");
        Random r = p.r;

        // площадка и подход
        for (int x = 0; x < SX; x++) {
            for (int z = 28; z < SZ; z++) {
                for (int y = 0; y < g; y++) p.set(x, y, z, Material.COBBLED_DEEPSLATE);
                int v = r.nextInt(100);
                p.set(x, g, z, v < 55 ? Material.DEEPSLATE_TILES : v < 80 ? Material.POLISHED_DEEPSLATE : Material.CRACKED_DEEPSLATE_TILES);
            }
        }
        for (int x = 57; x <= 71; x++) {
            for (int z = 0; z < 28; z++) {
                for (int y = 0; y < g; y++) p.set(x, y, z, Material.COBBLED_DEEPSLATE);
                int v = r.nextInt(100);
                p.set(x, g, z, v < 50 ? Material.COBBLED_DEEPSLATE : v < 75 ? Material.DEEPSLATE_TILES : Material.COARSE_DIRT);
            }
        }
        for (int z = 0; z < 28; z++) {
            for (int x : new int[]{57, 71}) {
                p.set(x, g + 1, z, Material.BLACKSTONE);
                p.set(x, g + 2, z, Material.BLACKSTONE);
                if (z % 6 == 1) {
                    for (int y = g + 1; y <= g + 4; y++) p.set(x, y, z, Material.POLISHED_BLACKSTONE_BRICKS);
                    p.set(x, g + 5, z, Material.SOUL_LANTERN);
                }
            }
        }

        // массивы
        p.fillWall(36, g + 1, 36, 92, g + 36, 145);
        p.fillWall(6, g + 1, 40, 42, g + 28, 132);
        p.fillWall(86, g + 1, 40, 122, g + 28, 132);
        p.fillWall(28, g + 1, 128, 100, g + 30, 170);
        p.fillWall(44, g + 37, 97, 84, g + 60, 137);
        p.fillWall(52, g + 61, 105, 76, g + 78, 129);
        for (int x = 44; x <= 84; x++) {
            for (int z = 97; z <= 137; z++) {
                if (x == 44 || x == 84 || z == 97 || z == 137) p.set(x, g + 61, z, Material.POLISHED_BLACKSTONE_BRICKS);
            }
        }
        for (int x = 52; x <= 76; x++) {
            for (int z = 105; z <= 129; z++) {
                if (x == 52 || x == 76 || z == 105 || z == 129) p.set(x, g + 79, z, Material.POLISHED_BLACKSTONE_BRICKS);
            }
        }
        cone(p, 64, 117, 11.0, g + 80, 24);

        crenel(p, 6, 40, 42, 132, g + 29);
        crenel(p, 86, 40, 122, 132, g + 29);
        crenel(p, 36, 36, 92, 145, g + 37);
        crenel(p, 28, 128, 100, 170, g + 31);

        // башни
        tower(p, 9, 43, 6, g + 46, 7.5, 18);
        tower(p, 119, 43, 6, g + 46, 7.5, 18);
        tower(p, 9, 129, 6, g + 46, 7.5, 18);
        tower(p, 119, 129, 6, g + 46, 7.5, 18);
        tower(p, 36, 36, 5, g + 50, 6.5, 16);
        tower(p, 92, 36, 5, g + 50, 6.5, 16);
        tower(p, 36, 145, 5, g + 50, 6.5, 16);
        tower(p, 92, 145, 5, g + 50, 6.5, 16);
        tower(p, 50, 34, 4, g + 44, 5.5, 14);
        tower(p, 78, 34, 4, g + 44, 5.5, 14);
        tower(p, 31, 168, 5, g + 40, 6.5, 14);
        tower(p, 97, 168, 5, g + 40, 6.5, 14);
        for (int[] c : new int[][]{{44, 97}, {84, 97}, {44, 137}, {84, 137}}) {
            tower(p, c[0], c[1], 3, g + 66, 4.5, 10);
        }

        // контрфорсы и окна по фасадам
        for (int x : new int[]{16, 24, 32}) {
            buttress(p, x, 40, 0, -1, 24);
            buttress(p, 128 - x, 40, 0, -1, 24);
        }
        for (int x : new int[]{41, 87}) buttress(p, x, 36, 0, -1, 32);
        for (int z : new int[]{52, 64, 76, 88, 100, 112, 124}) {
            buttress(p, 6, z, -1, 0, 24);
            buttress(p, 122, z, 1, 0, 24);
        }
        for (int x : new int[]{34, 46, 58, 70, 82, 94}) buttress(p, x, 170, 0, 1, 26);
        for (int x : new int[]{19, 27, 100, 108}) window(p, x, 40, 0, -1, g + 8, 10);
        for (int x : new int[]{19, 27, 100, 108}) window(p, x, 40, 0, -1, g + 20, 6);
        for (int x : new int[]{43, 84}) window(p, x, 36, 0, -1, g + 8, 14);
        for (int x : new int[]{43, 84}) window(p, x, 36, 0, -1, g + 26, 8);
        for (int z : new int[]{58, 70, 82, 94, 106, 118}) {
            window(p, 6, z, -1, 0, g + 8, 10);
            window(p, 122, z, 1, 0, g + 8, 10);
            window(p, 6, z, -1, 0, g + 20, 6);
            window(p, 122, z, 1, 0, g + 20, 6);
        }
        for (int z : new int[]{70, 82, 94, 106, 118, 130}) {
            window(p, 36, z, -1, 0, g + 30, 5);
            window(p, 92, z, 1, 0, g + 30, 5);
        }
        for (int x : new int[]{40, 52, 64, 76, 88}) window(p, x, 170, 0, 1, g + 10, 12);

        // ворота
        for (int y = g + 1; y <= g + 17; y++) {
            for (int z = 34; z <= 38; z++) {
                for (int x = 55; x <= 58; x++) p.set(x, y, z, Material.POLISHED_BLACKSTONE_BRICKS);
                for (int x = 70; x <= 73; x++) p.set(x, y, z, Material.POLISHED_BLACKSTONE_BRICKS);
            }
        }
        for (int x = 55; x <= 73; x++) {
            for (int z = 34; z <= 38; z++) {
                for (int y = g + 15; y <= g + 17; y++) p.set(x, y, z, Material.POLISHED_BLACKSTONE_BRICKS);
            }
        }
        for (int y = g + 1; y <= g + 14; y++) {
            p.set(58, y, 34, Material.WARPED_WART_BLOCK);
            p.set(70, y, 34, Material.WARPED_WART_BLOCK);
        }
        for (int x = 58; x <= 70; x++) p.set(x, g + 14, 34, Material.WARPED_WART_BLOCK);
        arch(p, 64, 34, 38, 5, 9, 5);

        // коридор
        p.carve(55, g + 1, 39, 73, g + 21, 88);
        for (int z = 39; z <= 88; z++) {
            for (int y = g + 1; y <= g + 21; y++) {
                p.set(55, y, z, gray(r));
                p.set(73, y, z, gray(r));
            }
            for (int x = 55; x <= 73; x++) {
                int v = r.nextInt(100);
                Material m = v < 60 ? Material.POLISHED_ANDESITE : v < 85 ? Material.STONE_BRICKS : Material.CRACKED_STONE_BRICKS;
                if (x >= 62 && x <= 66) m = Material.COARSE_DIRT;
                else if (x == 61 || x == 67) m = Material.DEEPSLATE_BRICKS;
                p.set(x, g, z, m);
            }
        }
        for (int z = 42; z <= 84; z += 6) {
            for (int y = g + 1; y <= g + 21; y++) {
                for (int dz = 0; dz <= 1; dz++) {
                    p.set(55, y, z + dz, Material.DEEPSLATE_BRICKS);
                    p.set(56, y, z + dz, Material.DEEPSLATE_BRICKS);
                    p.set(72, y, z + dz, Material.DEEPSLATE_BRICKS);
                    p.set(73, y, z + dz, Material.DEEPSLATE_BRICKS);
                }
                if (y >= g + 2 && y <= g + 20) {
                    p.set(56, y, z, Material.WARPED_WART_BLOCK);
                    p.set(72, y, z, Material.WARPED_WART_BLOCK);
                }
            }
        }
        for (int z = 45; z <= 85; z += 12) {
            p.hang(59, g + 21, z);
            p.hang(69, g + 21, z);
            p.hang(64, g + 21, z + 6);
        }

        // проход в зал
        arch(p, 64, 89, 91, 6, 11, 5);

        // большой зал
        p.carve(39, g + 1, 92, 89, g + 32, 142);
        for (int x = 39; x <= 89; x++) {
            for (int z = 92; z <= 142; z++) {
                int d = Math.max(Math.abs(x - 64), Math.abs(z - 117));
                Material m;
                if (d <= 1) m = Material.GOLD_BLOCK;
                else if (d <= 3) m = Material.CHISELED_POLISHED_BLACKSTONE;
                else if (d % 8 == 0) m = Material.POLISHED_BLACKSTONE_BRICKS;
                else if (d % 8 == 4 && (x + z) % 2 == 0) m = Material.WARPED_WART_BLOCK;
                else {
                    int v = r.nextInt(100);
                    m = v < 50 ? Material.STONE_BRICKS : v < 80 ? Material.POLISHED_ANDESITE : Material.CRACKED_STONE_BRICKS;
                }
                p.set(x, g, z, m);
            }
        }
        // галерея
        for (int x = 39; x <= 89; x++) {
            for (int z = 92; z <= 142; z++) {
                boolean ringCell = x <= 42 || x >= 86 || z <= 95 || z >= 139;
                if (ringCell) p.set(x, g + 17, z, Material.POLISHED_BLACKSTONE_BRICKS);
            }
        }
        for (int x = 43; x <= 85; x++) {
            boolean gap = x >= 44 && x <= 49;
            if (!gap) {
                p.data(x, g + 18, 95, Material.IRON_BARS, "minecraft:iron_bars[east=true,west=true]");
                p.data(x, g + 19, 95, Material.IRON_BARS, "minecraft:iron_bars[east=true,west=true]");
            }
            p.data(x, g + 18, 139, Material.IRON_BARS, "minecraft:iron_bars[east=true,west=true]");
            p.data(x, g + 19, 139, Material.IRON_BARS, "minecraft:iron_bars[east=true,west=true]");
        }
        for (int z = 96; z <= 138; z++) {
            p.data(42, g + 18, z, Material.IRON_BARS, "minecraft:iron_bars[north=true,south=true]");
            p.data(42, g + 19, z, Material.IRON_BARS, "minecraft:iron_bars[north=true,south=true]");
            p.data(86, g + 18, z, Material.IRON_BARS, "minecraft:iron_bars[north=true,south=true]");
            p.data(86, g + 19, z, Material.IRON_BARS, "minecraft:iron_bars[north=true,south=true]");
        }
        for (int x = 51; x <= 77; x += 8) {
            for (int y = g + 1; y <= g + 16; y++) {
                p.set(x, y, 95, Material.DEEPSLATE_BRICKS);
                p.set(x, y, 139, Material.DEEPSLATE_BRICKS);
            }
        }
        for (int z = 103; z <= 131; z += 8) {
            for (int y = g + 1; y <= g + 16; y++) {
                p.set(42, y, z, Material.DEEPSLATE_BRICKS);
                p.set(86, y, z, Material.DEEPSLATE_BRICKS);
            }
        }
        // зелёные пилястры вдоль стен зала
        for (int z = 100; z <= 136; z += 12) {
            for (int y = g + 1; y <= g + 32; y++) {
                p.set(39, y, z, Material.DEEPSLATE_BRICKS);
                p.set(89, y, z, Material.DEEPSLATE_BRICKS);
                if (y > g + 2) {
                    p.set(40, y, z, Material.WARPED_WART_BLOCK);
                    p.set(88, y, z, Material.WARPED_WART_BLOCK);
                }
            }
        }
        for (int x = 51; x <= 77; x += 13) {
            for (int y = g + 1; y <= g + 32; y++) {
                p.set(x, y, 142, Material.DEEPSLATE_BRICKS);
                if (y > g + 2) p.set(x, y, 141, Material.WARPED_WART_BLOCK);
            }
        }
        // подиум в центре
        for (int x = 59; x <= 69; x++) {
            for (int z = 112; z <= 122; z++) {
                int d = Math.max(Math.abs(x - 64), Math.abs(z - 117));
                if (d >= 2) p.set(x, g + 1, z, d == 5 ? Material.WARPED_WART_BLOCK : Material.POLISHED_BLACKSTONE_BRICKS);
            }
        }
        // свет
        for (int[] c : new int[][]{{47, 100}, {81, 100}, {47, 134}, {81, 134}, {64, 100}, {64, 134}, {47, 117}, {81, 117}}) {
            p.set(c[0], g + 33, c[1], Material.SEA_LANTERN);
        }
        // клетки под потолком
        int[][] cp = {{52, 106}, {64, 106}, {76, 106}, {52, 117}, {76, 117}, {52, 128}, {64, 128}, {76, 128}, {64, 117}};
        for (int[] c : cp) {
            int y0 = g + 14 + r.nextInt(8);
            final int fy = y0;
            Sink s = (x, y, z, m, d) -> {
                if (d == null) p.set(x, y, z, m);
                else p.data(x, y, z, m, d);
            };
            cage(s, c[0], fy, c[1], g + 32 - (fy + 9) + 1);
        }

        // лестница слева
        p.carve(46, g + 1, 43, 51, g + 7, 47);
        for (int x = 46; x <= 51; x++) {
            for (int z = 43; z <= 47; z++) p.set(x, g, z, Material.STONE_BRICKS);
        }
        for (int z = 44; z <= 46; z++) {
            for (int x = 52; x <= 55; x++) p.carve(x, g + 1, z, x, g + 5, z);
        }
        for (int k = 1; k <= 17; k++) {
            int z = 47 + k;
            for (int x = 46; x <= 49; x++) {
                p.data(x, g + k, z, Material.STONE_BRICK_STAIRS, stair("south"));
                p.carve(x, g + k + 1, z, x, g + k + 5, z);
            }
            p.set(45, g + k, z, Material.STONE_BRICKS);
            p.set(50, g + k, z, Material.STONE_BRICKS);
            for (int y = g + k + 1; y <= g + k + 5; y++) {
                p.set(45, y, z, Material.STONE_BRICKS);
                p.set(50, y, z, Material.STONE_BRICKS);
            }
            if (k % 4 == 1) p.hang(47, g + k + 5, z);
        }
        for (int z = 65; z <= 91; z++) {
            for (int x = 46; x <= 49; x++) {
                p.set(x, g + 17, z, Material.STONE_BRICKS);
                p.carve(x, g + 18, z, x, g + 23, z);
            }
            if (z <= 88) {
                for (int y = g + 18; y <= g + 23; y++) {
                    p.set(45, y, z, Material.STONE_BRICKS);
                    p.set(50, y, z, Material.STONE_BRICKS);
                }
                p.set(45, g + 17, z, Material.STONE_BRICKS);
                p.set(50, g + 17, z, Material.STONE_BRICKS);
                if (z % 6 == 0) p.data(46, g + 18, z, Material.SOUL_LANTERN, "minecraft:soul_lantern[hanging=false]");
            }
        }
        // парадная лестница с галереи в зал
        for (int i = 0; i <= 16; i++) {
            int z = 96 + i;
            for (int x = 44; x <= 49; x++) {
                p.data(x, g + 17 - i, z, Material.STONE_BRICK_STAIRS, stair("north"));
                for (int y = g + 1; y < g + 17 - i; y++) p.set(x, y, z, Material.STONE_BRICKS);
            }
        }

        // ворота: клетки решётки
        for (int x = 59; x <= 69; x++) {
            for (int y = g + 1; y <= g + 9; y++) GATE.add(new int[]{x, y});
        }
        for (int k = 1; k <= 5; k++) {
            int hw = 5 - k;
            for (int x = 64 - hw; x <= 64 + hw; x++) GATE.add(new int[]{x, g + 9 + k});
        }
        for (int[] c : GATE) GATE_KEYS.add(key(c[0], c[1]));
        return p;
    }

    // ---------- применение к чанку ----------

    private static BlockData data(String s) {
        synchronized (DATA) {
            BlockData d = DATA.get(s);
            if (d == null) {
                d = Bukkit.createBlockData(s);
                DATA.put(s, d);
            }
            return d;
        }
    }

    static void process(Chunk ch) {
        int cbx = ch.getX() << 4;
        int cbz = ch.getZ() << 4;
        if (cbx + 15 >= BX && cbx < BX + SX && cbz + 15 >= BZ && cbz < BZ + SZ) applyPlan(ch, cbx, cbz);
        for (Cage c : cages()) {
            if (c.x + 3 < cbx || c.x - 3 > cbx + 15 || c.z + 3 < cbz || c.z - 3 > cbz + 15) continue;
            cage((x, y, z, m, d) -> {
                if ((x >> 4) != ch.getX() || (z >> 4) != ch.getZ() || y < 1 || y > 250) return;
                Block b = ch.getBlock(x & 15, y, z & 15);
                if (d != null) b.setBlockData(data(d), false);
                else b.setType(m, false);
            }, c.x, c.y, c.z, c.chain);
        }
    }

    private static void applyPlan(Chunk ch, int cbx, int cbz) {
        Plan p = plan();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int px = cbx + lx - BX;
                int pz = cbz + lz - BZ;
                if (px < 0 || pz < 0 || px >= p.sx || pz >= p.sz) continue;
                for (int ly = 0; ly < p.sy; ly++) {
                    int i = p.idx(px, ly, pz);
                    Material m = p.mat[i];
                    if (m == null) continue;
                    int y = BY + ly;
                    if (y < 1 || y > 250) continue;
                    Block b = ch.getBlock(lx, y, lz);
                    String s = p.bd[i];
                    if (s != null) b.setBlockData(data(s), false);
                    else if (b.getType() != m) b.setType(m, false);
                }
            }
        }
        if (gateClosed) {
            for (int[] c : GATE) {
                int wx = BX + c[0];
                int wz = BZ + GATE_Z;
                if ((wx >> 4) != ch.getX() || (wz >> 4) != ch.getZ()) continue;
                ch.getBlock(wx & 15, BY + c[1], wz & 15).setBlockData(data("minecraft:iron_bars[east=true,west=true]"), false);
            }
        }
    }

    static void restoreAll(final World w, final NamespacedKey key, final long epoch, Plugin pl) {
        final List<int[]> list = new ArrayList<>();
        int c0x = (CX - HALF_X - CAGE_MAX - 32) >> 4;
        int c1x = (CX + HALF_X + CAGE_MAX + 32) >> 4;
        int c0z = (CZ - HALF_Z - CAGE_MAX - 32) >> 4;
        int c1z = (CZ + HALF_Z + CAGE_MAX + 32) >> 4;
        for (int cx = c0x; cx <= c1x; cx++) {
            for (int cz = c0z; cz <= c1z; cz++) {
                if (w.isChunkLoaded(cx, cz)) list.add(new int[]{cx, cz});
            }
        }
        new BukkitRunnable() {
            private int i;

            @Override
            public void run() {
                for (int k = 0; k < 2 && i < list.size(); k++) {
                    int[] c = list.get(i++);
                    if (!w.isChunkLoaded(c[0], c[1])) continue;
                    Chunk ch = w.getChunkAt(c[0], c[1]);
                    if (relevant(ch)) {
                        process(ch);
                        ch.getPersistentDataContainer().set(key, PersistentDataType.LONG, epoch);
                    }
                }
                if (i >= list.size()) cancel();
            }
        }.runTaskTimer(pl, 1L, 1L);
    }
}
