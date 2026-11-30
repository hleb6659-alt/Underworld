import org.bukkit.Material;
import org.bukkit.block.BlockFace;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

final class Decor {

    record Cell(int x, int z, BlockFace face) {
    }

    static int dx(BlockFace f) {
        return f == BlockFace.EAST ? 1 : f == BlockFace.WEST ? -1 : 0;
    }

    static int dz(BlockFace f) {
        return f == BlockFace.SOUTH ? 1 : f == BlockFace.NORTH ? -1 : 0;
    }

    static BlockFace opposite(BlockFace f) {
        switch (f) {
            case NORTH: return BlockFace.SOUTH;
            case SOUTH: return BlockFace.NORTH;
            case EAST: return BlockFace.WEST;
            default: return BlockFace.EAST;
        }
    }

    private static List<Cell> cells(Plan p, Rooms.Room rm) {
        List<Cell> l = new ArrayList<>();
        int cx = rm.cx();
        int cz = rm.cz();
        for (int x = rm.x1(); x <= rm.x2(); x++) {
            if (Math.abs(x - cx) <= 1) continue;
            l.add(new Cell(x, rm.z1(), BlockFace.SOUTH));
            l.add(new Cell(x, rm.z2(), BlockFace.NORTH));
        }
        for (int z = rm.z1() + 1; z < rm.z2(); z++) {
            if (Math.abs(z - cz) <= 1) continue;
            l.add(new Cell(rm.x1(), z, BlockFace.EAST));
            l.add(new Cell(rm.x2(), z, BlockFace.WEST));
        }
        Collections.shuffle(l, p.r);
        return l;
    }

    private static final class Ctx {
        final Plan p;
        final Rooms.Room rm;
        final Iterator<Cell> it;
        final int y;
        final double cc;
        int quad;

        Ctx(Plan p, Rooms.Room rm, double cc) {
            this.p = p;
            this.rm = rm;
            this.it = cells(p, rm).iterator();
            this.y = rm.floor() + 1;
            this.cc = cc;
        }

        Cell next() {
            while (it.hasNext()) {
                Cell c = it.next();
                if (p.free(c.x(), y, c.z())) return c;
            }
            return null;
        }

        void put(Material m) {
            Cell c = next();
            if (c != null) p.set(c.x(), y, c.z(), m);
        }

        void stack(Material m, int n) {
            Cell c = next();
            if (c == null) return;
            for (int k = 0; k < n; k++) p.set(c.x(), y + k, c.z(), m);
        }

        void chest() {
            if (p.r.nextDouble() >= cc) return;
            Cell c = next();
            if (c != null) p.chest(c.x(), y, c.z(), c.face());
        }

        void bed() {
            Cell c = next();
            if (c == null) return;
            int fx = c.x() + dx(c.face());
            int fz = c.z() + dz(c.face());
            if (!p.free(fx, y, fz)) return;
            String f = opposite(c.face()).name().toLowerCase();
            p.data(c.x(), y, c.z(), Material.BLACK_BED, "minecraft:black_bed[facing=" + f + ",part=head]");
            p.data(fx, y, fz, Material.BLACK_BED, "minecraft:black_bed[facing=" + f + ",part=foot]");
        }

        int[] quadCell() {
            int k = quad++ % 4;
            int sx = (k & 1) == 0 ? 1 : -1;
            int sz = (k & 2) == 0 ? 1 : -1;
            int qx = rm.cx() + 3 * sx;
            int qz = rm.cz() + 3 * sz;
            return p.free(qx, y, qz) ? new int[]{qx, qz} : null;
        }

        void table() {
            int[] q = quadCell();
            if (q == null) return;
            p.set(q[0], y, q[1], Material.DARK_OAK_FENCE);
            p.set(q[0], y + 1, q[1], Material.DARK_OAK_PRESSURE_PLATE);
            if (p.free(q[0] + 1, y, q[1])) p.set(q[0] + 1, y, q[1], Material.DARK_OAK_FENCE);
            if (p.free(q[0] + 1, y + 1, q[1])) p.set(q[0] + 1, y + 1, q[1], Material.DARK_OAK_PRESSURE_PLATE);
        }

        void soulFire() {
            int[] q = quadCell();
            if (q != null) p.data(q[0], y, q[1], Material.SOUL_CAMPFIRE, "minecraft:soul_campfire[lit=false]");
        }

        void quadPut(Material m) {
            int[] q = quadCell();
            if (q != null) p.set(q[0], y, q[1], m);
        }

        void candle() {
            int[] q = quadCell();
            if (q != null) p.data(q[0], y, q[1], Material.BLACK_CANDLE, "minecraft:black_candle[candles=" + (1 + p.r.nextInt(3)) + "]");
        }

        void carpet() {
            int[] q = quadCell();
            if (q == null) return;
            for (int a = -1; a <= 1; a++) {
                for (int b = -1; b <= 1; b++) {
                    if (p.free(q[0] + a, y, q[1] + b)) p.set(q[0] + a, y, q[1] + b, Material.BLACK_CARPET);
                }
            }
        }
    }

    static void decorate(Plan p, Rooms.Room rm, String theme, double cc) {
        Ctx c = new Ctx(p, rm, cc);
        switch (theme) {
            case "armory":
                c.put(Material.GRINDSTONE);
                c.put(Material.SMITHING_TABLE);
                c.put(Material.ANVIL);
                c.stack(Material.IRON_BARS, 2);
                c.stack(Material.IRON_BARS, 2);
                c.chest();
                c.chest();
                break;
            case "barracks":
                c.bed();
                c.bed();
                c.bed();
                c.put(Material.BARREL);
                c.chest();
                break;
            case "storage":
                for (int i = 0; i < 5; i++) c.put(Material.BARREL);
                c.put(Material.HAY_BLOCK);
                c.put(Material.HAY_BLOCK);
                c.chest();
                c.chest();
                break;
            case "lab":
                c.put(Material.BREWING_STAND);
                c.put(Material.CAULDRON);
                c.put(Material.LECTERN);
                c.put(Material.COMPOSTER);
                c.chest();
                break;
            case "generator":
                c.stack(Material.IRON_BLOCK, 2);
                c.put(Material.REDSTONE_BLOCK);
                c.put(Material.REDSTONE_LAMP);
                c.put(Material.REDSTONE_LAMP);
                c.put(Material.IRON_BLOCK);
                c.chest();
                break;
            case "cells":
                for (int i = 0; i < 4; i++) c.stack(Material.IRON_BARS, 2);
                c.put(Material.SKELETON_SKULL);
                c.put(Material.SKELETON_SKULL);
                c.chest();
                break;
            case "mess":
                c.table();
                c.soulFire();
                c.put(Material.BARREL);
                c.chest();
                break;
            case "library":
                for (int i = 0; i < 5; i++) c.stack(Material.BOOKSHELF, 3);
                c.put(Material.LECTERN);
                c.put(Material.ENCHANTING_TABLE);
                c.chest();
                break;
            case "shrine":
            case "chapel":
                c.quadPut(Material.CRYING_OBSIDIAN);
                c.candle();
                c.candle();
                c.candle();
                c.put(Material.SKELETON_SKULL);
                c.carpet();
                c.chest();
                c.chest();
                break;
            case "command":
                c.stack(Material.IRON_BLOCK, 1);
                c.put(Material.CARTOGRAPHY_TABLE);
                c.put(Material.LECTERN);
                c.put(Material.LODESTONE);
                c.chest();
                c.chest();
                break;
            case "bedroom":
                c.bed();
                c.bed();
                c.carpet();
                c.candle();
                c.chest();
                break;
            case "dining":
                c.table();
                c.table();
                c.candle();
                c.chest();
                break;
            case "kitchen":
                c.put(Material.SMOKER);
                c.put(Material.BLAST_FURNACE);
                c.put(Material.CAULDRON);
                c.put(Material.BARREL);
                c.put(Material.BARREL);
                c.put(Material.COMPOSTER);
                c.chest();
                break;
            case "study":
                c.put(Material.LECTERN);
                for (int i = 0; i < 3; i++) c.stack(Material.BOOKSHELF, 3);
                c.chest();
                c.chest();
                break;
            case "trophy":
                for (int i = 0; i < 4; i++) c.put(Material.SKELETON_SKULL);
                c.put(Material.WITHER_SKELETON_SKULL);
                c.stack(Material.IRON_BARS, 2);
                c.chest();
                c.chest();
                break;
            default:
                for (int i = 0; i < 6; i++) c.put(Material.COBWEB);
                for (int i = 0; i < 4; i++) c.put(Material.COBBLED_DEEPSLATE);
                c.put(Material.BONE_BLOCK);
                c.put(Material.BONE_BLOCK);
                c.put(Material.GRAVEL);
                break;
        }
        int top = rm.floor() + rm.height();
        for (int i = 0; i < 3; i++) {
            int x = rm.x1() + p.r.nextInt(rm.x2() - rm.x1() + 1);
            int z = rm.z1() + p.r.nextInt(rm.z2() - rm.z1() + 1);
            if (p.free(x, top, z) && p.get(x, top + 1, z) != Material.AIR) p.hang(x, top, z);
        }
        for (int i = 0; i < 4; i++) {
            int x = p.r.nextBoolean() ? rm.x1() : rm.x2();
            int z = p.r.nextBoolean() ? rm.z1() : rm.z2();
            if (p.free(x, top, z)) p.set(x, top, z, Material.COBWEB);
        }
    }
}
