import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

final class Mega {

    enum Kind {
        BUNKER(600, 65, 37, 37, 40),
        MANSION(700, 60, 49, 33, 6),
        FORTRESS(800, 55, 65, 65, 4);

        final int cell, chance, sx, sz, ground;

        Kind(int cell, int chance, int sx, int sz, int ground) {
            this.cell = cell;
            this.chance = chance;
            this.sx = sx;
            this.sz = sz;
            this.ground = ground;
        }
    }

    static final class Placed {
        final Kind kind;
        final int bx, by, bz, gy;
        private final long planSeed;
        private Plan plan;

        Placed(Kind kind, int bx, int gy, int bz, long planSeed) {
            this.kind = kind;
            this.bx = bx;
            this.bz = bz;
            this.gy = gy;
            this.by = gy - kind.ground;
            this.planSeed = planSeed;
        }

        synchronized Plan plan() {
            if (plan == null) {
                switch (kind) {
                    case BUNKER: plan = Bunker.make(planSeed); break;
                    case MANSION: plan = Mansion.make(planSeed); break;
                    default: plan = Fortress.make(planSeed); break;
                }
            }
            return plan;
        }

        boolean intersects(int cbx, int cbz) {
            return cbx + 15 >= bx && cbx < bx + kind.sx && cbz + 15 >= bz && cbz < bz + kind.sz;
        }

        void apply(Chunk ch) {
            Plan p = plan();
            int cbx = ch.getX() << 4;
            int cbz = ch.getZ() << 4;
            for (int lx = 0; lx < 16; lx++) {
                for (int lz = 0; lz < 16; lz++) {
                    int px = cbx + lx - bx;
                    int pz = cbz + lz - bz;
                    if (px < 0 || pz < 0 || px >= p.sx || pz >= p.sz) continue;
                    for (int ly = 0; ly < p.sy; ly++) {
                        int i = p.idx(px, ly, pz);
                        Material m = p.mat[i];
                        if (m == null) continue;
                        int y = by + ly;
                        if (y < 1 || y > 250) continue;
                        Block b = ch.getBlock(lx, y, lz);
                        String s = p.bd[i];
                        if (s != null) b.setBlockData(data(s), false);
                        else if (b.getType() != m) b.setType(m, false);
                    }
                }
            }
            for (int[] c : p.chests) {
                int wx = bx + c[0];
                int wz = bz + c[2];
                if ((wx >> 4) != ch.getX() || (wz >> 4) != ch.getZ()) continue;
                Loot.fillChest(ch.getBlock(wx & 15, by + c[1], wz & 15), Loot.table(p.table));
            }
            for (String sp : p.spawns) {
                String[] a = sp.split(",");
                int wx = bx + Integer.parseInt(a[1]);
                int wy = by + Integer.parseInt(a[2]);
                int wz = bz + Integer.parseInt(a[3]);
                if ((wx >> 4) != ch.getX() || (wz >> 4) != ch.getZ()) continue;
                Guards.add(ch, a[0], wx, wy, wz);
            }
        }
    }

    private static final Map<String, BlockData> DATA = new HashMap<>();
    private static final Placed NONE = new Placed(Kind.BUNKER, 0, 0, 0, 0L);
    private static final Map<Long, Placed> CACHE = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Placed> e) {
            return size() > 256;
        }
    };

    private static BlockData data(String s) {
        BlockData d = DATA.get(s);
        if (d == null) {
            d = Bukkit.createBlockData(s);
            DATA.put(s, d);
        }
        return d;
    }

    static synchronized Placed placement(UWGenerator gen, long seed, Kind k, int cx, int cz) {
        long key = ((long) cx * 1000003L + cz) * 4L + k.ordinal();
        Placed p = CACHE.get(key);
        if (p == null) {
            p = compute(gen, seed, k, cx, cz);
            if (p == null) p = NONE;
            CACHE.put(key, p);
        }
        return p == NONE ? null : p;
    }

    private static Placed compute(UWGenerator gen, long seed, Kind k, int cx, int cz) {
        Random r = new Random(seed ^ ((k.ordinal() + 1) * 0x9E3779B97F4A7C15L) ^ (cx * 341873128712L) ^ (cz * 132897987541L));
        if (r.nextInt(100) >= k.chance) return null;
        for (int t = 0; t < 24; t++) {
            int bx = cx * k.cell + 20 + r.nextInt(k.cell - k.sx - 40);
            int bz = cz * k.cell + 20 + r.nextInt(k.cell - k.sz - 40);
            if (Math.hypot(bx + k.sx / 2.0, bz + k.sz / 2.0) < 250) continue;
            if (Palace.within(bx + k.sx / 2.0, bz + k.sz / 2.0, 330)) continue;
            if (gen.nearAbyss(bx + k.sx / 2, bz + k.sz / 2, 70 + k.sx)) continue;
            int min = Integer.MAX_VALUE;
            int max = Integer.MIN_VALUE;
            for (int x = 0; x <= k.sx; x += 4) {
                for (int z = 0; z <= k.sz; z += 4) {
                    int s = gen.surfaceY(bx + Math.min(x, k.sx - 1), bz + Math.min(z, k.sz - 1));
                    if (s < min) min = s;
                    if (s > max) max = s;
                }
            }
            int gy;
            if (k == Kind.BUNKER) {
                gy = gen.surfaceY(bx + 13, bz + 13);
                boolean flat = true;
                for (int dx = -2; dx <= 2 && flat; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        if (gen.surfaceY(bx + 13 + dx, bz + 13 + dz) != gy) {
                            flat = false;
                            break;
                        }
                    }
                }
                if (!flat || gy < 50 || min < gy - 8) continue;
            } else {
                if (max - min > 5) continue;
                gy = max;
            }
            return new Placed(k, bx, gy, bz, r.nextLong());
        }
        return null;
    }

    static Placed nearest(UWGenerator gen, long seed, Kind k, int x, int z) {
        int cx0 = Math.floorDiv(x, k.cell);
        int cz0 = Math.floorDiv(z, k.cell);
        Placed best = null;
        double bd = Double.MAX_VALUE;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                Placed p = placement(gen, seed, k, cx0 + dx, cz0 + dz);
                if (p == null) continue;
                double d = Math.hypot(p.bx - x, p.bz - z);
                if (d < bd) {
                    bd = d;
                    best = p;
                }
            }
        }
        return best;
    }

    static Location front(World w, Placed p) {
        switch (p.kind) {
            case BUNKER: return new Location(w, p.bx + 13.5, p.gy + 2, p.bz + 13.5);
            case MANSION: return new Location(w, p.bx + 24.5, p.gy + 1, p.bz - 3.5);
            default: return new Location(w, p.bx + 32.5, p.gy + 1, p.bz - 3.5);
        }
    }

    static void process(Chunk ch, UWGenerator gen, long seed) {
        int bx0 = ch.getX() << 4;
        int bz0 = ch.getZ() << 4;
        for (Kind k : Kind.values()) {
            int c0x = Math.floorDiv(bx0 - k.sx, k.cell);
            int c1x = Math.floorDiv(bx0 + 15, k.cell);
            int c0z = Math.floorDiv(bz0 - k.sz, k.cell);
            int c1z = Math.floorDiv(bz0 + 15, k.cell);
            for (int cx = c0x; cx <= c1x; cx++) {
                for (int cz = c0z; cz <= c1z; cz++) {
                    Placed p = placement(gen, seed, k, cx, cz);
                    if (p != null && p.intersects(bx0, bz0)) p.apply(ch);
                }
            }
        }
    }
}
