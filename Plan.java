import org.bukkit.Material;
import org.bukkit.block.BlockFace;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

final class Plan {

    final int sx, sy, sz, groundLy;
    final Material[] mat;
    final String[] bd;
    final List<int[]> chests = new ArrayList<>();
    final List<String> spawns = new ArrayList<>();
    final Random r;
    final String table;

    Plan(int sx, int sy, int sz, int groundLy, long seed, String table) {
        this.sx = sx;
        this.sy = sy;
        this.sz = sz;
        this.groundLy = groundLy;
        this.mat = new Material[sx * sy * sz];
        this.bd = new String[sx * sy * sz];
        this.r = new Random(seed);
        this.table = table;
    }

    boolean in(int x, int y, int z) {
        return x >= 0 && y >= 0 && z >= 0 && x < sx && y < sy && z < sz;
    }

    int idx(int x, int y, int z) {
        return (y * sz + z) * sx + x;
    }

    void set(int x, int y, int z, Material m) {
        if (!in(x, y, z)) return;
        int i = idx(x, y, z);
        mat[i] = m;
        bd[i] = null;
    }

    void data(int x, int y, int z, Material m, String s) {
        if (!in(x, y, z)) return;
        int i = idx(x, y, z);
        mat[i] = m;
        bd[i] = s;
    }

    Material get(int x, int y, int z) {
        return in(x, y, z) ? mat[idx(x, y, z)] : null;
    }

    boolean free(int x, int y, int z) {
        if (!in(x, y, z)) return false;
        int i = idx(x, y, z);
        return mat[i] == Material.AIR && bd[i] == null;
    }

    void fill(int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
        for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) set(x, y, z, m);
            }
        }
    }

    void fillWall(int x1, int y1, int z1, int x2, int y2, int z2) {
        for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) set(x, y, z, wall());
            }
        }
    }

    void carve(int x1, int y1, int z1, int x2, int y2, int z2) {
        fill(x1, y1, z1, x2, y2, z2, Material.AIR);
    }

    Material wall() {
        int v = r.nextInt(100);
        if (v < 40) return Material.DEEPSLATE_BRICKS;
        if (v < 62) return Material.CRACKED_DEEPSLATE_BRICKS;
        if (v < 78) return Material.DEEPSLATE_TILES;
        if (v < 90) return Material.BLACKSTONE;
        return Material.POLISHED_BLACKSTONE_BRICKS;
    }

    void chest(int x, int y, int z, BlockFace f) {
        if (!in(x, y, z)) return;
        data(x, y, z, Material.CHEST, "minecraft:chest[facing=" + f.name().toLowerCase() + "]");
        chests.add(new int[]{x, y, z});
    }

    void ladder(int x, int y, int z, BlockFace f) {
        data(x, y, z, Material.LADDER, "minecraft:ladder[facing=" + f.name().toLowerCase() + "]");
    }

    void hang(int x, int y, int z) {
        data(x, y, z, Material.SOUL_LANTERN, "minecraft:soul_lantern[hanging=true]");
    }

    void spawn(String kind, int x, int y, int z) {
        spawns.add(kind + "," + x + "," + y + "," + z);
    }
}
