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

    private boolean guarded;
    private int cxw, czw;

    static void process(Chunk ch, UWGenerator gen, long seed, double chance, double guardChance) {
        int cx = ch.getX();
        int cz = ch.getZ();
        double mx = cx * 16 + 8;
        double mz = cz * 16 + 8;
        if (Math.hypot(mx, mz) < 115) return;
        if (Palace.within(mx, mz, 240)) return;
        Random r = new Random(seed ^ (cx * 341873128712L) ^ (cz * 132897987541L));
        r.nextInt();
        if (r.nextDouble() >= chance) return;
        if (gen.nearAbyss((int) mx, (int) mz, 70)) return;
        Dungeons d = new Dungeons(ch, r, gen);
        d.guarded = r.nextDouble() < guardChance;
        int t = r.nextInt(18);
        boolean ok;
        switch (t) {
            case 0: ok = d.house(); break;
            case 1: ok = d.ruinTower(); break;
            case 2: ok = d.crypt(); break;
            case 3: ok = d.pit(); break;
            case 4: ok = d.graveyard(); break;
            case 5: ok = d.camp(); break;
            case 6: ok = d.well(); break;
            case 7: ok = d.shrine(); break;
            case 8: ok = d.wagon(); break;
            case 9: ok = d.ossuary(); break;
            case 10: ok = d.mine(); break;
            case 11: ok = d.gallows(); break;
            case 12: ok = d.circle(); break;
            case 13: ok = d.chapel(); break;
            case 14: ok = d.windmill(); break;
            case 15: ok = d.hermit(); break;
            case 16: ok = d.obelisk(); break;
            default: ok = d.fountain(); break;
        }
        if (ok && d.guarded) Guards.add(ch, "guard", d.cxw, -1, d.czw);
    }

    private boolean origin(int w, int d) {
        ox = 1 + rng.nextInt(Math.max(1, 15 - w));
        oz = 1 + rng.nextInt(Math.max(1, 15 - d));
        int max = Integer.MIN_VALUE;
        int min = Integer.MAX_VALUE;
        for (int x = 0; x < w; x += 2) {
            for (int z = 0; z < d; z += 2) {
                int s = gen.surfaceY((ch.getX() << 4) + ox + x, (ch.getZ() << 4) + oz + z);
                if (s > max) max = s;
                if (s < min) min = s;
            }
        }
        if (max - min > 4) return false;
        gy = max;
        cxw = (ch.getX() << 4) + ox + w / 2;
        czw = (ch.getZ() << 4) + oz + d / 2;
        return true;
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
        Loot.fillChest(b, guarded ? Loot.guarded : Loot.dungeon);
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

    private boolean house() {
        int w = 11;
        int d = 9;
        if (!origin(w, d)) return false;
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
        return true;
    }

    private boolean ruinTower() {
        int s = 9;
        if (!origin(s, s)) return false;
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
        return true;
    }

    private boolean crypt() {
        int w = 13;
        int d = 9;
        if (!origin(w, d)) return false;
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
        return true;
    }

    private boolean pit() {
        int s = 5;
        if (!origin(s, s)) return false;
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
        return true;
    }

    private void data(int x, int y, int z, String bd) {
        Block b = at(x, y, z);
        if (b != null) b.setBlockData(Bukkit.createBlockData(bd), false);
    }

    private boolean graveyard() {
        int w = 13;
        int d = 11;
        if (!origin(w, d)) return false;
        for (int x = 0; x < w; x++) {
            for (int z = 0; z < d; z++) {
                found(x, z, -1);
                set(x, 0, z, rng.nextInt(100) < 55 ? Material.COARSE_DIRT : Material.MUD);
                boolean edge = x == 0 || z == 0 || x == w - 1 || z == d - 1;
                if (!edge) continue;
                boolean gate = z == 0 && (x == 6 || x == 7);
                if (gate) continue;
                if (x % 4 == 0 || z % 5 == 0) {
                    for (int y = 1; y <= 3; y++) set(x, y, z, Material.DEEPSLATE_BRICK_WALL);
                } else if (rng.nextInt(100) < 70) {
                    set(x, 1, z, Material.IRON_BARS);
                    set(x, 2, z, Material.IRON_BARS);
                }
            }
        }
        for (int x = 2; x <= 10; x += 4) {
            for (int z = 2; z <= 4; z += 2) {
                if (rng.nextInt(100) < 80) {
                    set(x, 1, z + 1, Material.COARSE_DIRT);
                    set(x, 1, z, Material.COARSE_DIRT);
                    set(x, 1, z - 1, Material.DEEPSLATE_BRICK_WALL);
                    if (rng.nextBoolean()) set(x, 2, z - 1, Material.DEEPSLATE_BRICK_WALL);
                    if (rng.nextInt(100) < 25) set(x, 2, z, Material.SKELETON_SKULL);
                }
            }
        }
        for (int x = 4; x <= 8; x++) {
            for (int z = 6; z <= 10; z++) {
                boolean edge = x == 4 || x == 8 || z == 6 || z == 10;
                for (int y = 1; y <= 3; y++) {
                    if (edge && !(z == 6 && x == 6 && y <= 2)) set(x, y, z, wall());
                    else set(x, y, z, Material.AIR);
                }
                set(x, 4, z, Material.DEEPSLATE_BRICK_SLAB);
            }
        }
        chest(6, 1, 9, BlockFace.NORTH);
        lantern(5, 1, 9);
        webs(w, d, 1, 3, 10);
        return true;
    }

    private boolean camp() {
        int w = 9;
        int d = 9;
        if (!origin(w, d)) return false;
        for (int x = 0; x < w; x++) {
            for (int z = 0; z < d; z++) {
                found(x, z, -1);
                set(x, 0, z, rng.nextInt(100) < 50 ? Material.COARSE_DIRT : Material.MUD);
            }
        }
        data(4, 1, 4, "minecraft:soul_campfire[lit=false]");
        set(2, 1, 4, Material.DARK_OAK_LOG);
        set(6, 1, 4, Material.DARK_OAK_LOG);
        set(4, 1, 2, Material.DARK_OAK_LOG);
        for (int x = 1; x <= 3; x++) {
            for (int z = 5; z <= 8; z++) {
                boolean side = x == 1 || x == 3 || z == 8;
                Material wool = rng.nextBoolean() ? Material.BLACK_WOOL : Material.GRAY_WOOL;
                if (side) {
                    set(x, 1, z, wool);
                    if (rng.nextInt(100) < 80) set(x, 2, z, wool);
                }
                set(x, 3, z, wool);
            }
        }
        chest(2, 1, 7, BlockFace.NORTH);
        if (rng.nextInt(100) < 40) chest(6, 1, 6, BlockFace.WEST);
        set(7, 1, 7, Material.DARK_OAK_FENCE);
        set(7, 2, 7, Material.DARK_OAK_FENCE);
        lantern(7, 3, 7);
        set(5, 1, 6, Material.BONE_BLOCK);
        set(6, 1, 2, Material.SKELETON_SKULL);
        webs(w, d, 1, 3, 6);
        return true;
    }

    private boolean well() {
        int s = 7;
        if (!origin(s, s)) return false;
        for (int x = 0; x < s; x++) {
            for (int z = 0; z < s; z++) {
                found(x, z, -13);
                for (int y = -12; y <= -8; y++) set(x, y, z, wall());
                for (int y = -7; y <= -1; y++) set(x, y, z, Material.COBBLED_DEEPSLATE);
                set(x, 0, z, Material.COBBLED_DEEPSLATE);
            }
        }
        for (int x = 1; x <= 5; x++) {
            for (int z = 1; z <= 5; z++) {
                for (int y = -11; y <= -9; y++) set(x, y, z, Material.AIR);
            }
        }
        for (int y = -8; y <= 1; y++) set(3, y, 1, Material.AIR);
        for (int x = 2; x <= 4; x++) {
            for (int z = 0; z <= 2; z++) {
                if (x == 3 && z == 1) continue;
                set(x, 0, z, wall());
                set(x, 1, z, wall());
            }
        }
        for (int y = 2; y <= 3; y++) {
            set(2, y, 0, Material.DARK_OAK_FENCE);
            set(4, y, 0, Material.DARK_OAK_FENCE);
            set(2, y, 2, Material.DARK_OAK_FENCE);
            set(4, y, 2, Material.DARK_OAK_FENCE);
        }
        for (int x = 2; x <= 4; x++) {
            for (int z = 0; z <= 2; z++) set(x, 4, z, Material.DARK_OAK_SLAB);
        }
        for (int y = -11; y <= 1; y++) ladder(3, y, 1, BlockFace.SOUTH);
        chest(1, -11, 3, BlockFace.EAST);
        chest(5, -11, 3, BlockFace.WEST);
        lantern(3, -11, 5);
        webs(s, s, -11, -9, 8);
        return true;
    }

    private boolean shrine() {
        int s = 9;
        if (!origin(s, s)) return false;
        for (int x = 0; x < s; x++) {
            for (int z = 0; z < s; z++) {
                found(x, z, -1);
                boolean cross = x == 4 || z == 4;
                set(x, 0, z, cross ? Material.POLISHED_BLACKSTONE_BRICKS : floor());
            }
        }
        for (int x = 3; x <= 5; x++) {
            for (int z = 3; z <= 5; z++) set(x, 1, z, Material.POLISHED_BLACKSTONE_BRICKS);
        }
        set(4, 1, 4, Material.CRYING_OBSIDIAN);
        chest(4, 2, 4, BlockFace.SOUTH);
        data(3, 2, 3, "minecraft:black_candle[candles=2]");
        data(5, 2, 3, "minecraft:black_candle[candles=1]");
        data(3, 2, 5, "minecraft:black_candle[candles=3]");
        data(5, 2, 5, "minecraft:black_candle[candles=1]");
        int[][] pillars = {{1, 1}, {7, 1}, {1, 7}, {7, 7}};
        for (int[] p : pillars) {
            int top = 2 + rng.nextInt(4);
            for (int y = 1; y <= top; y++) set(p[0], y, p[1], rng.nextInt(100) < 25 ? Material.CRACKED_POLISHED_BLACKSTONE_BRICKS : Material.POLISHED_BLACKSTONE_BRICKS);
            if (top == 5) set(p[0], 6, p[1], Material.CHISELED_POLISHED_BLACKSTONE);
        }
        set(2, 1, 6, Material.SKELETON_SKULL);
        webs(s, s, 1, 4, 8);
        return true;
    }

    private boolean wagon() {
        int w = 11;
        int dd = 5;
        if (!origin(w, dd)) return false;
        for (int x = 0; x < w; x++) {
            for (int z = 0; z < dd; z++) found(x, z, -1);
        }
        for (int x = 1; x <= 9; x++) {
            for (int z = 1; z <= 3; z++) set(x, 1, z, rng.nextInt(100) < 85 ? Material.DARK_OAK_PLANKS : Material.AIR);
        }
        for (int x : new int[]{2, 8}) {
            set(x, 0, 0, Material.DARK_OAK_FENCE);
            set(x, 0, 4, Material.DARK_OAK_FENCE);
            set(x, 1, 0, Material.DARK_OAK_TRAPDOOR);
            set(x, 1, 4, Material.DARK_OAK_TRAPDOOR);
        }
        for (int x = 1; x <= 9; x++) {
            if (rng.nextInt(100) < 70) set(x, 2, 1, Material.DARK_OAK_PLANKS);
            if (rng.nextInt(100) < 70) set(x, 2, 3, Material.DARK_OAK_PLANKS);
            if (x % 2 == 1 && rng.nextInt(100) < 70) set(x, 3, 2, Material.BLACK_WOOL);
        }
        set(5, 2, 2, Material.BARREL);
        set(7, 2, 2, Material.HAY_BLOCK);
        set(3, 2, 2, Material.COBWEB);
        chest(1, 2, 2, BlockFace.EAST);
        if (rng.nextInt(100) < 40) chest(9, 2, 2, BlockFace.WEST);
        return true;
    }

    private boolean ossuary() {
        int s = 7;
        if (!origin(s, s)) return false;
        for (int x = 0; x < s; x++) {
            for (int z = 0; z < s; z++) {
                found(x, z, -13);
                for (int y = -12; y <= -8; y++) set(x, y, z, wall());
                for (int y = -7; y <= -1; y++) set(x, y, z, Material.COBBLED_DEEPSLATE);
                set(x, 0, z, Material.COARSE_DIRT);
            }
        }
        for (int x = 1; x <= 5; x++) {
            for (int z = 1; z <= 5; z++) {
                for (int y = -11; y <= -9; y++) set(x, y, z, Material.AIR);
            }
        }
        for (int y = -8; y <= 1; y++) set(3, y, 1, Material.AIR);
        for (int x = 1; x <= 5; x++) {
            for (int z = 0; z <= 2; z++) {
                if (x == 3 && z == 1) continue;
                set(x, 0, z, Material.BONE_BLOCK);
                if (rng.nextInt(100) < 40) set(x, 1, z, Material.SKELETON_SKULL);
            }
        }
        for (int y = -11; y <= 1; y++) ladder(3, y, 1, BlockFace.SOUTH);
        for (int x = 1; x <= 5; x += 2) {
            set(x, -11, 5, Material.BONE_BLOCK);
            set(x, -10, 5, Material.SKELETON_SKULL);
        }
        chest(1, -11, 3, BlockFace.EAST);
        chest(5, -11, 3, BlockFace.WEST);
        lantern(3, -11, 4);
        webs(s, s, -11, -9, 8);
        return true;
    }

    private boolean mine() {
        int w = 9;
        int dd = 9;
        if (!origin(w, dd)) return false;
        for (int x = 0; x < w; x++) {
            for (int z = 0; z < dd; z++) {
                found(x, z, -1);
                set(x, 0, z, Material.COARSE_DIRT);
            }
        }
        for (int x = 1; x <= 7; x++) {
            for (int z = 1; z <= 8; z++) {
                int hgt = 4 - Math.abs(x - 4) / 2;
                for (int y = 1; y <= hgt; y++) set(x, y, z, rng.nextBoolean() ? Material.MUD : Material.COARSE_DIRT);
            }
        }
        for (int x = 3; x <= 5; x++) {
            for (int z = 1; z <= 7; z++) {
                for (int y = 1; y <= 3; y++) set(x, y, z, Material.AIR);
            }
        }
        for (int z = 1; z <= 7; z++) set(4, 1, z, Material.RAIL);
        for (int y = 1; y <= 3; y++) {
            set(3, y, 0, Material.DARK_OAK_LOG);
            set(5, y, 0, Material.DARK_OAK_LOG);
        }
        for (int x = 3; x <= 5; x++) set(x, 4, 0, Material.DARK_OAK_PLANKS);
        for (int z = 3; z <= 7; z += 2) {
            set(3, 3, z, Material.DARK_OAK_PLANKS);
            set(5, 3, z, Material.DARK_OAK_PLANKS);
        }
        lantern(3, 1, 3);
        lantern(5, 1, 6);
        chest(3, 1, 7, BlockFace.EAST);
        if (rng.nextInt(100) < 40) chest(5, 1, 7, BlockFace.WEST);
        webs(w, dd, 1, 3, 6);
        return true;
    }

    private boolean gallows() {
        int w = 7;
        int dd = 7;
        if (!origin(w, dd)) return false;
        for (int x = 0; x < w; x++) {
            for (int z = 0; z < dd; z++) found(x, z, -1);
        }
        for (int x = 1; x <= 5; x++) {
            for (int z = 1; z <= 3; z++) set(x, 0, z, Material.DARK_OAK_PLANKS);
        }
        for (int y = 1; y <= 5; y++) set(1, y, 2, Material.DARK_OAK_LOG);
        for (int x = 1; x <= 4; x++) set(x, 6, 2, Material.DARK_OAK_PLANKS);
        set(4, 5, 2, Material.DARK_OAK_FENCE);
        set(4, 4, 2, Material.DARK_OAK_FENCE);
        set(4, 3, 2, Material.SKELETON_SKULL);
        set(3, 1, 3, Material.COARSE_DIRT);
        set(5, 1, 1, Material.BONE_BLOCK);
        chest(5, 1, 5, BlockFace.NORTH);
        if (rng.nextInt(100) < 35) chest(1, 1, 5, BlockFace.NORTH);
        webs(w, dd, 1, 5, 4);
        return true;
    }

    private boolean circle() {
        int s = 13;
        if (!origin(s, s)) return false;
        for (int x = 0; x < s; x++) {
            for (int z = 0; z < s; z++) {
                double dist = Math.hypot(x - 6, z - 6);
                if (dist > 6.4) continue;
                found(x, z, -1);
                set(x, 0, z, dist < 2.5 ? Material.POLISHED_BLACKSTONE : Material.COARSE_DIRT);
            }
        }
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            int x = (int) Math.round(6 + 5 * Math.cos(a));
            int z = (int) Math.round(6 + 5 * Math.sin(a));
            int h = 2 + rng.nextInt(3);
            for (int y = 1; y <= h; y++) set(x, y, z, rng.nextInt(100) < 30 ? Material.CRACKED_POLISHED_BLACKSTONE_BRICKS : Material.POLISHED_BLACKSTONE_BRICKS);
        }
        set(6, 1, 6, Material.CRYING_OBSIDIAN);
        chest(6, 2, 6, BlockFace.SOUTH);
        data(5, 1, 5, "minecraft:black_candle[candles=3]");
        data(7, 1, 7, "minecraft:black_candle[candles=2]");
        return true;
    }

    private boolean chapel() {
        int w = 9;
        int dd = 13;
        if (!origin(w, dd)) return false;
        for (int x = 0; x < w; x++) {
            for (int z = 0; z < dd; z++) {
                found(x, z, -1);
                set(x, 0, z, floor());
                boolean edge = x == 0 || x == w - 1 || z == 0 || z == dd - 1;
                if (!edge) continue;
                boolean door = z == 0 && x >= 3 && x <= 5;
                boolean window = (x == 0 || x == w - 1) && (z == 4 || z == 8);
                for (int y = 1; y <= 6; y++) {
                    if (door && y <= 3) continue;
                    if (window && y >= 2 && y <= 5) continue;
                    if (rng.nextInt(100) < 100 - (y - 1) * 10) set(x, y, z, wall());
                }
            }
        }
        for (int z = 3; z <= 9; z += 2) {
            set(2, 1, z, Material.DARK_OAK_SLAB);
            set(3, 1, z, Material.DARK_OAK_SLAB);
            set(5, 1, z, Material.DARK_OAK_SLAB);
            set(6, 1, z, Material.DARK_OAK_SLAB);
        }
        for (int z = 1; z <= 11; z++) set(4, 1, z, Material.BLACK_CARPET);
        set(4, 1, 11, Material.POLISHED_BLACKSTONE_BRICKS);
        chest(4, 2, 11, BlockFace.NORTH);
        data(3, 2, 11, "minecraft:black_candle[candles=2]");
        data(5, 2, 11, "minecraft:black_candle[candles=3]");
        webs(w, dd, 1, 6, 10);
        return true;
    }

    private boolean windmill() {
        int s = 9;
        if (!origin(s, s)) return false;
        for (int x = 0; x < s; x++) {
            for (int z = 0; z < s; z++) {
                double dist = Math.hypot(x - 4, z - 4);
                if (dist > 4.7) continue;
                found(x, z, -1);
                set(x, 0, z, floor());
                if (dist >= 3.3) {
                    int top = 7 + rng.nextInt(3);
                    for (int y = 1; y <= top; y++) {
                        if (z == 8 && (x == 3 || x == 4) && y <= 2) continue;
                        if (y > 5 && rng.nextInt(100) < (y - 5) * 15) continue;
                        set(x, y, z, wall());
                    }
                }
            }
        }
        for (int i = 1; i <= 3; i++) {
            set(4, 8 + i, 0, Material.DARK_OAK_FENCE);
            set(4, 8 - i, 0, Material.DARK_OAK_FENCE);
            set(4 + i, 8, 0, Material.DARK_OAK_FENCE);
            set(4 - i, 8, 0, Material.DARK_OAK_FENCE);
        }
        set(4, 8, 0, Material.DARK_OAK_LOG);
        set(2, 1, 2, Material.HAY_BLOCK);
        set(2, 2, 2, Material.HAY_BLOCK);
        set(6, 1, 2, Material.BARREL);
        chest(4, 1, 2, BlockFace.SOUTH);
        webs(s, s, 1, 6, 5);
        return true;
    }

    private boolean hermit() {
        int w = 7;
        int dd = 7;
        if (!origin(w, dd)) return false;
        for (int x = 0; x < w; x++) {
            for (int z = 0; z < dd; z++) {
                found(x, z, -1);
                set(x, 0, z, Material.COARSE_DIRT);
            }
        }
        for (int x = 1; x <= 5; x++) {
            for (int z = 1; z <= 5; z++) {
                boolean edge = x == 1 || x == 5 || z == 1 || z == 5;
                set(x, 0, z, Material.DARK_OAK_PLANKS);
                if (edge) {
                    boolean door = z == 1 && x == 3;
                    for (int y = 1; y <= 3; y++) {
                        if (door && y <= 2) continue;
                        if (rng.nextInt(100) < 92 - (y - 1) * 14) set(x, y, z, x % 2 == 0 ? Material.DARK_OAK_LOG : Material.DARK_OAK_PLANKS);
                    }
                } else if (rng.nextInt(100) < 70) {
                    set(x, 4, z, Material.DARK_OAK_SLAB);
                }
            }
        }
        data(4, 1, 4, "minecraft:black_bed[facing=east,part=head]");
        data(3, 1, 4, "minecraft:black_bed[facing=east,part=foot]");
        set(2, 1, 2, Material.CAULDRON);
        set(4, 1, 2, Material.BREWING_STAND);
        set(2, 1, 4, Material.BARREL);
        chest(4, 1, 3, BlockFace.WEST);
        lantern(2, 1, 3);
        webs(w, dd, 1, 3, 3);
        return true;
    }

    private boolean obelisk() {
        int s = 7;
        if (!origin(s, s)) return false;
        for (int x = 0; x < s; x++) {
            for (int z = 0; z < s; z++) {
                found(x, z, -1);
                set(x, 0, z, floor());
            }
        }
        for (int x = 1; x <= 5; x++) {
            for (int z = 1; z <= 5; z++) set(x, 1, z, Material.POLISHED_BLACKSTONE_BRICKS);
        }
        for (int x = 2; x <= 4; x++) {
            for (int z = 2; z <= 4; z++) set(x, 2, z, Material.POLISHED_BLACKSTONE_BRICKS);
        }
        for (int y = 3; y <= 9; y++) set(3, y, 3, y % 3 == 0 ? Material.CHISELED_POLISHED_BLACKSTONE : Material.POLISHED_BLACKSTONE_BRICKS);
        set(3, 10, 3, Material.SEA_LANTERN);
        chest(3, 3, 2, BlockFace.NORTH);
        set(1, 2, 1, Material.SKELETON_SKULL);
        set(5, 2, 5, Material.SKELETON_SKULL);
        webs(s, s, 2, 5, 3);
        return true;
    }

    private boolean fountain() {
        int s = 9;
        if (!origin(s, s)) return false;
        for (int x = 0; x < s; x++) {
            for (int z = 0; z < s; z++) {
                double dist = Math.hypot(x - 4, z - 4);
                if (dist > 4.6) continue;
                found(x, z, -1);
                set(x, 0, z, dist < 3.2 ? Material.COARSE_DIRT : floor());
                if (dist >= 3.2) set(x, 1, z, rng.nextInt(100) < 80 ? wall() : Material.AIR);
            }
        }
        for (int y = 1; y <= 3; y++) set(4, y, 4, Material.POLISHED_BLACKSTONE_BRICKS);
        set(4, 4, 4, Material.SOUL_LANTERN);
        chest(4, 1, 2, BlockFace.NORTH);
        set(3, 1, 5, Material.COBWEB);
        set(5, 1, 3, Material.BONE_BLOCK);
        lantern(2, 2, 4);
        return true;
    }
}
