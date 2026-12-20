import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

final class Mobs implements Runnable {

    interface Factory {
        PvpBot create(UnderworldPlugin plugin, Bots manager, BotType type, UUID summoner);
    }

    record Type(BotType type, int weight, Factory factory) {
    }

    private final UnderworldPlugin pl;
    private final Random random = new Random();
    private final Map<UUID, PvpBot> bots = new HashMap<>();
    private final Map<UUID, Runnable> deathHooks = new HashMap<>();
    private final List<Type> types = new ArrayList<>();

    Mobs(UnderworldPlugin pl) {
        this.pl = pl;
    }

    void reload() {
        types.clear();
        add("theo", "TheoBaldTheBird", TheoBot::new);
        add("wemmbu", "Wemmbu", WemmbuBot::new);
        add("flamefrags", "FlameFrags", FlameFragsBot::new);
        add("parrotx2", "ParrotX2", ParrotX2Bot::new);
    }

    private void add(String id, String defName, Factory f) {
        String base = "callbot.bots." + id + ".";
        if (!pl.getConfig().getBoolean(base + "enabled", true)) return;
        int weight = Math.max(0, pl.getConfig().getInt(base + "chance", 50));
        if (weight <= 0) return;
        String name = pl.getConfig().getString(base + "name", defName);
        String skin = pl.getConfig().getString(base + "skin", name);
        pl.boss.bots.loadSkin(skin);
        types.add(new Type(new BotType(id, name, skin), weight, f));
    }

    void register(PvpBot b) {
        bots.put(b.id(), b);
    }

    void onDeath(PvpBot b, Runnable r) {
        deathHooks.put(b.id(), r);
    }

    PvpBot find(Entity e) {
        return e == null ? null : bots.get(e.getUniqueId());
    }

    boolean handleDeath(EntityDeathEvent e) {
        PvpBot b = bots.remove(e.getEntity().getUniqueId());
        if (b == null) return false;
        e.getDrops().clear();
        e.setDroppedExp(0);
        b.dispose();
        Runnable r = deathHooks.remove(b.id());
        if (r != null) r.run();
        return true;
    }

    @Override
    public void run() {
        for (PvpBot b : new ArrayList<>(bots.values())) {
            if (!b.isAlive()) {
                bots.remove(b.id());
                deathHooks.remove(b.id());
                b.dispose();
                continue;
            }
            try {
                b.tick();
            } catch (Throwable t) {
                pl.getLogger().severe("Bot error " + b.name() + ": " + t);
                bots.remove(b.id());
                deathHooks.remove(b.id());
                b.dispose();
            }
        }
    }

    void clearAll() {
        for (PvpBot b : new ArrayList<>(bots.values())) b.dispose();
        bots.clear();
        deathHooks.clear();
    }

    void scheduleSummon(Player owner) {
        long delay = Math.max(1L, pl.getConfig().getLong("callbot.bot-delay-ticks", 60L));
        final UUID id = owner.getUniqueId();
        Bukkit.getScheduler().runTaskLater(pl, () -> summon(id), delay);
    }

    private void summon(UUID ownerId) {
        Player owner = Bukkit.getPlayer(ownerId);
        if (owner == null || types.isEmpty()) return;
        Location spawn = behind(owner);
        List<Type> pool = new ArrayList<>(types);
        while (!pool.isEmpty()) {
            int total = 0;
            for (Type t : pool) total += t.weight();
            int roll = random.nextInt(total);
            Type pick = pool.get(0);
            for (Type t : pool) {
                if (roll < t.weight()) {
                    pick = t;
                    break;
                }
                roll -= t.weight();
            }
            pool.remove(pick);
            PvpBot bot = null;
            try {
                bot = pick.factory().create(pl, pl.boss.bots, pick.type(), ownerId);
                bot.spawn(spawn, false);
                if (bot.isAlive()) {
                    register(bot);
                    Bukkit.broadcast(Component.text(pick.type().name() + " joined the game", NamedTextColor.YELLOW));
                    return;
                }
            } catch (Throwable t) {
                pl.getLogger().severe("Summon failed " + pick.type().name() + ": " + t);
                if (bot != null) {
                    try {
                        bot.dispose();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
    }

    private Location behind(Player owner) {
        Location ol = owner.getLocation();
        Vector back = ol.getDirection().setY(0);
        if (back.lengthSquared() < 1e-4) back = new Vector(0, 0, 1);
        back.normalize().multiply(-5);
        World w = ol.getWorld();
        int bx = (int) Math.floor(ol.getX() + back.getX());
        int bz = (int) Math.floor(ol.getZ() + back.getZ());
        int by = ol.getBlockY();
        for (int dy = 3; dy >= -4; dy--) {
            Block b = w.getBlockAt(bx, by + dy, bz);
            if (b.isPassable() && !b.isLiquid() && b.getRelative(BlockFace.UP).isPassable()
                    && !b.getRelative(BlockFace.DOWN).isPassable()) {
                Location l = new Location(w, bx + 0.5, by + dy, bz + 0.5);
                l.setDirection(ol.toVector().subtract(l.toVector()));
                return l;
            }
        }
        return ol.clone().add(back);
    }
}
