import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class Boss implements Runnable {

    private final UnderworldPlugin pl;
    final Bots bots;
    OathBinder bot;
    private BotType type;
    private int tickCount;

    Boss(UnderworldPlugin pl) {
        this.pl = pl;
        this.bots = new Bots(pl);
        reloadType();
    }

    void reloadType() {
        String name = pl.getConfig().getString("boss.name", "TheOathBinder");
        String skin = pl.getConfig().getString("boss.skin", name);
        type = new BotType("oathbinder", name, skin);
        bots.loadSkin(skin);
    }

    String name() {
        return type.name();
    }

    boolean active() {
        return !pl.bossKilled;
    }

    boolean owns(Entity e) {
        return bot != null && bot.id().equals(e.getUniqueId());
    }

    @Override
    public void run() {
        World w = pl.world;
        if (w == null) return;
        tickCount++;
        if (bot != null) {
            if (!bot.isAlive()) {
                bot.dispose();
                bot = null;
            } else {
                bot.tick();
                return;
            }
        }
        if (tickCount % 20 != 0 || !active()) return;
        if (!w.isChunkLoaded(0, 0)) return;
        for (Player p : w.getPlayers()) {
            if (Math.hypot(p.getLocation().getX(), p.getLocation().getZ()) < 70) {
                spawn();
                return;
            }
        }
    }

    void spawn() {
        World w = pl.world;
        OathBinder b = new OathBinder(pl, bots, type, new UUID(0L, 0L));
        try {
            b.spawn(Tower.home(w), false);
        } catch (Throwable t) {
            pl.getLogger().severe("Could not spawn " + type.name() + ": " + t);
            b.dispose();
            return;
        }
        bot = b;
        b.applyEffects();
    }

    void removeBot() {
        if (bot != null) {
            bot.dispose();
            bot = null;
        }
    }

    void forceSpawn() {
        removeBot();
        pl.bossKilled = false;
        pl.saveData();
        pl.world.getChunkAt(0, 0);
        spawn();
    }

    void died(Location at) {
        removeBot();
        pl.bossKilled = true;
        pl.saveData();
        World w = pl.world;
        if (w != null && at != null) {
            w.dropItemNaturally(at, Loot.totem());
            w.spawn(at, ExperienceOrb.class, o -> o.setExperience(300));
        }
        pl.field.unlock();
        if (w != null) {
            for (Player p : w.getPlayers()) {
                p.sendMessage(Component.text(type.name() + " повержен.", NamedTextColor.YELLOW));
            }
        }
    }

    static final class FieldLock implements Runnable {
        private final UnderworldPlugin pl;
        private final Map<Long, List<int[]>> ring = new HashMap<>();
        boolean locked;
        private int empty;

        FieldLock(UnderworldPlugin pl) {
            this.pl = pl;
            int r = (int) Tower.FIELD_R;
            for (int x = -r - 1; x <= r + 1; x++) {
                for (int z = -r - 1; z <= r + 1; z++) {
                    double d = Math.hypot(x, z);
                    if (d >= Tower.FIELD_R - 0.5 && d < Tower.FIELD_R + 0.5) {
                        long k = (((long) (x >> 4)) << 32) | ((z >> 4) & 0xffffffffL);
                        ring.computeIfAbsent(k, kk -> new ArrayList<>()).add(new int[]{x, z});
                    }
                }
            }
        }

        void cleanupOnStart() {
            if (!pl.lockedFlag) return;
            Bukkit.getScheduler().runTaskLater(pl, () -> {
                apply(false);
                pl.lockedFlag = false;
                pl.saveData();
            }, 100L);
        }

        @Override
        public void run() {
            World w = pl.world;
            if (w == null) return;
            boolean trigger = false;
            boolean inside = false;
            for (Player p : w.getPlayers()) {
                GameMode gm = p.getGameMode();
                if (p.isDead() || gm == GameMode.SPECTATOR || gm == GameMode.CREATIVE) continue;
                double d = Math.hypot(p.getLocation().getX(), p.getLocation().getZ());
                if (d < Tower.FIELD_R - 4) {
                    trigger = true;
                    pl.ach.give(p, "field");
                }
                if (d < Tower.FIELD_R) inside = true;
            }
            if (!locked) {
                empty = 0;
                if (trigger && pl.boss.active()) lock();
            } else if (inside) {
                empty = 0;
            } else if (++empty >= 15) {
                unlock();
            }
        }

        void lock() {
            if (locked) return;
            locked = true;
            empty = 0;
            pl.lockedFlag = true;
            pl.saveData();
            apply(true);
            announce("Поле закрылось", "Выхода нет, пока жив " + pl.boss.name(), NamedTextColor.RED);
        }

        void unlock() {
            if (!locked) return;
            locked = false;
            pl.lockedFlag = false;
            pl.saveData();
            apply(false);
            announce("Поле открыто", "Ограда исчезла", NamedTextColor.GREEN);
        }

        private void announce(String title, String sub, NamedTextColor color) {
            World w = pl.world;
            if (w == null) return;
            for (Player p : w.getPlayers()) {
                p.showTitle(Title.title(Component.text(title, color), Component.text(sub, NamedTextColor.GRAY)));
            }
        }

        private void apply(boolean build) {
            final World w = pl.world;
            if (w == null) return;
            for (Map.Entry<Long, List<int[]>> en : ring.entrySet()) {
                final long k = en.getKey();
                final int cx = (int) (k >> 32);
                final int cz = (int) k;
                final List<int[]> cells = en.getValue();
                w.getChunkAtAsync(cx, cz, true).thenAccept(chunk ->
                        Bukkit.getScheduler().runTask(pl, () -> {
                            for (int[] c : cells) {
                                for (int y = Tower.GY + 1; y <= Tower.GY + 3; y++) {
                                    Block b = w.getBlockAt(c[0], y, c[1]);
                                    if (build) {
                                        if (b.getType().isAir()) b.setType(Material.COBBLED_DEEPSLATE_WALL, true);
                                    } else if (b.getType() == Material.COBBLED_DEEPSLATE_WALL) {
                                        b.setType(Material.AIR, false);
                                    }
                                }
                            }
                        }));
            }
        }
    }
}
