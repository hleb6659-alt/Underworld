import org.bukkit.Material;
import org.bukkit.block.BlockFace;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class Bunker {

    static final String[] THEMES = {"armory", "barracks", "storage", "lab", "generator", "cells", "mess", "library", "shrine", "command", "rubble"};
    static final String[] TIERS = {"b_i1", "b_i2", "b_i3", "b_i4", "b_d1", "b_d2", "b_d3", "b_n2", "b_n3"};

    static Plan make(long seed) {
        Plan p = new Plan(37, 44, 37, 40, seed, "bunker");
        List<Rooms.Room> lower = Rooms.build(p, 0, 0, 3, 3, 12, 6, 5, null, 0, 0, 0.3);
        List<Rooms.Room> upper = Rooms.build(p, 0, 0, 3, 3, 12, 12, 5, null, 0, 0, 0.3);
        p.fillWall(12, 19, 12, 14, 39, 14);
        p.carve(13, 18, 13, 13, 39, 13);
        for (int y = 13; y <= 39; y++) p.ladder(13, y, 13, BlockFace.EAST);
        p.carve(1, 12, 1, 1, 12, 1);
        for (int y = 7; y <= 13; y++) p.ladder(1, y, 1, BlockFace.EAST);
        p.carve(35, 12, 35, 35, 12, 35);
        for (int y = 7; y <= 13; y++) p.ladder(35, y, 35, BlockFace.WEST);

        int g = 40;
        p.data(13, g, 13, Material.IRON_TRAPDOOR, "minecraft:iron_trapdoor[facing=north,half=bottom,open=false]");
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (dx == 0 && dz == 0) continue;
                if (p.r.nextInt(100) < 75) p.set(13 + dx, g, 13 + dz, p.r.nextBoolean() ? Material.COARSE_DIRT : Material.MUD);
                if (p.r.nextInt(100) < 14) p.set(13 + dx, g + 1, 13 + dz, Material.DEAD_BUSH);
            }
        }
        p.set(15, g + 1, 12, Material.SKELETON_SKULL);

        List<Rooms.Room> all = new ArrayList<>();
        all.addAll(lower);
        all.addAll(upper);
        int spawns = 0;
        for (Rooms.Room rm : all) {
            boolean center = rm.floor() == 12 && rm.cx() == 18 && rm.cz() == 18;
            String theme = center ? "command" : THEMES[p.r.nextInt(THEMES.length)];
            Decor.decorate(p, rm, theme, 0.8);
            if (p.r.nextInt(100) < 35 || (spawns < 4 && p.r.nextInt(100) < 50)) {
                p.spawn(TIERS[p.r.nextInt(TIERS.length)], rm.cx(), rm.floor() + 1, rm.cz());
                spawns++;
            }
        }
        return p;
    }
}
