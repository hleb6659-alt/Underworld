import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Entity;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

final class PalaceBots implements Runnable {

    private static final int[][] SLOTS = {{58, 108}, {70, 108}, {58, 126}, {70, 126}};

    private final UnderworldPlugin pl;
    private final Random random = new Random();
    private final Map<String, PalaceBot> alive = new LinkedHashMap<>();
    private final Map<Integer, Mannequin> captives = new HashMap<>();
    final Set<String> dead = new HashSet<>();
    boolean locked;
    private List<String> nicks = new ArrayList<>();
    private String skin = "___";
    private int tick;
    private long xbowAt;
    boolean buffed;
    private int gatherTicks;
    private long lastEngaged;
    private long lastAnyTalk;
    private final Map<String, Long> lastTalk = new HashMap<>();

    PalaceBots(UnderworldPlugin pl) {
        this.pl = pl;
    }

    void reload() {
        nicks = new ArrayList<>(pl.getConfig().getStringList("palace.nicks"));
        if (nicks.isEmpty()) {
            nicks.add("SoulDestroyer67");
            nicks.add("AuvmorUndead");
            nicks.add("DocDespair8");
            nicks.add("ThirdEyeOpened");
        }
        skin = pl.getConfig().getString("palace.skin", "___");
        pl.boss.bots.loadSkin(skin);
    }

    void restore(List<String> deadList, boolean wasLocked) {
        dead.clear();
        dead.addAll(deadList);
        if (wasLocked) {
            Bukkit.getScheduler().runTaskLater(pl, () -> {
                if (pl.world != null) Palace.setGate(pl.world, false);
                Palace.gateClosed = false;
                pl.saveData();
            }, 100L);
        }
    }

    List<String> deadList() {
        return new ArrayList<>(dead);
    }

    Collection<PalaceBot> group() {
        return alive.values();
    }

    boolean xbowReady() {
        return System.currentTimeMillis() - xbowAt > 8000L;
    }

    void markXbow() {
        xbowAt = System.currentTimeMillis();
    }

    PalaceBot leader() {
        for (PalaceBot b : alive.values()) {
            if (b.engaged()) return b;
        }
        return null;
    }

    void gatherTick() {
        gatherTicks++;
    }

    int gatherTicks() {
        return gatherTicks;
    }

    boolean gathered(PalaceBot lead) {
        Location l = lead.entity.getLocation();
        for (PalaceBot b : alive.values()) {
            if (b == lead || !b.isAlive()) continue;
            Location o = b.entity.getLocation();
            if (o.getWorld() != l.getWorld() || o.distanceSquared(l) > 16.0) return false;
        }
        return true;
    }

    void buffAll(Location at) {
        for (PalaceBot b : alive.values()) {
            if (!b.isAlive()) continue;
            Location o = b.entity.getLocation();
            if (o.getWorld() != at.getWorld() || o.distanceSquared(at) > 81.0) continue;
            b.entity.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 1800, 1));
            b.entity.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 1800, 0));
            b.entity.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 300, 0));
        }
    }

    boolean mayTalk(String nick, long ownGapMs) {
        long now = System.currentTimeMillis();
        if (now - lastAnyTalk < 8000L) return false;
        Long t = lastTalk.get(nick);
        if (t != null && now - t < ownGapMs) return false;
        lastAnyTalk = now;
        lastTalk.put(nick, now);
        return true;
    }

    private void purgeStray(World w, String nick) {
        for (Mannequin m : w.getEntitiesByClass(Mannequin.class)) {
            net.kyori.adventure.text.Component n = m.customName();
            if (n == null || !nick.equals(net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(n))) continue;
            boolean tracked = false;
            for (PalaceBot b : alive.values()) {
                if (b.entity != null && b.entity.getUniqueId().equals(m.getUniqueId())) tracked = true;
            }
            if (!tracked) m.remove();
        }
    }

    private static boolean fighting(Player p) {
        GameMode gm = p.getGameMode();
        return !p.isDead() && (gm == GameMode.SURVIVAL || gm == GameMode.ADVENTURE);
    }

    @Override
    public void run() {
        World w = pl.world;
        if (w == null || !pl.getConfig().getBoolean("palace.enabled", true)) return;
        tick++;
        boolean near = false;
        List<Player> inside = new ArrayList<>();
        for (Player p : w.getPlayers()) {
            Location l = p.getLocation();
            if (Palace.within(l.getX(), l.getZ(), 100.0)) near = true;
            if (fighting(p) && Palace.inside(l)) {
                inside.add(p);
                p.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, 60, 2, false, false, true));
            }
        }
        alive.values().removeIf(b -> {
            if (b.isAlive()) return false;
            b.dispose();
            return true;
        });
        long nowMs = System.currentTimeMillis();
        boolean any = false;
        for (PalaceBot b : alive.values()) {
            if (b.engaged()) any = true;
        }
        if (any) {
            lastEngaged = nowMs;
        } else if (buffed && nowMs - lastEngaged > 12000L) {
            buffed = false;
            gatherTicks = 0;
        }
        if (near && dead.size() < nicks.size()) spawnMissing(w);
        if (!locked) {
            if (!inside.isEmpty() && !alive.isEmpty() && dead.size() < nicks.size()) lock(w, inside);
        } else if (dead.size() >= nicks.size() || inside.isEmpty()) {
            unlock(w);
        }
        if (tick % 5 == 0) tendCaptives(w);
    }

    private void spawnMissing(World w) {
        for (int i = 0; i < nicks.size() && i < SLOTS.length; i++) {
            final String nick = nicks.get(i);
            if (dead.contains(nick) || alive.containsKey(nick)) continue;
            Location home = Palace.roomPoint(w, SLOTS[i][0], SLOTS[i][1]);
            home.setYaw(180f);
            if (!w.isChunkLoaded(home.getBlockX() >> 4, home.getBlockZ() >> 4)) continue;
            purgeStray(w, nick);
            PalaceBot b = new PalaceBot(pl, pl.boss.bots, new BotType("palace" + i, nick, skin), this, i, home);
            try {
                b.spawn(home, false);
            } catch (Throwable t) {
                pl.getLogger().severe("Palace bot " + nick + ": " + t);
                b.dispose();
                continue;
            }
            if (!b.isAlive()) continue;
            pl.mobs.register(b);
            alive.put(nick, b);
            final Location fallback = home;
            pl.mobs.onDeath(b, () -> botDied(nick, b.lastLoc != null ? b.lastLoc : fallback));
        }
    }

    private void botDied(String nick, Location at) {
        alive.remove(nick);
        dead.add(nick);
        pl.saveData();
        World w = at.getWorld();
        if (w == null) return;
        double chance = pl.getConfig().getDouble("palace.drop-chance", 15.0);
        if (random.nextDouble() * 100.0 < chance) {
            w.dropItemNaturally(at, Ench.randomDrop(random));
        }
        w.spawn(at, ExperienceOrb.class, o -> o.setExperience(100));
        if (dead.size() >= nicks.size() && locked) unlock(w);
    }

    void onPlayerDeath(Player victim) {
        if (!locked || pl.world == null) return;
        for (Player p : pl.world.getPlayers()) {
            if (p.equals(victim)) continue;
            if (fighting(p) && Palace.inside(p.getLocation())) return;
        }
        unlock(pl.world);
    }

    private void lock(World w, List<Player> inside) {
        locked = true;
        Palace.gateClosed = true;
        Palace.setGate(w, true);
        pl.saveData();
        for (Player p : inside) {
            p.sendMessage(Component.text("Выходы закрылись. Они откроются, когда все боты будут повержены или когда погибнет игрок.",
                    NamedTextColor.RED));
        }
    }

    private void unlock(World w) {
        if (!locked) return;
        locked = false;
        Palace.gateClosed = false;
        Palace.setGate(w, false);
        pl.saveData();
        for (Player p : w.getPlayers()) {
            if (Palace.inside(p.getLocation())) {
                p.sendMessage(Component.text("Выходы открыты.", NamedTextColor.GREEN));
            }
        }
    }

    void reset() {
        for (PalaceBot b : new ArrayList<>(alive.values())) b.dispose();
        alive.clear();
        dead.clear();
        buffed = false;
        gatherTicks = 0;
        for (Mannequin m : captives.values()) {
            if (m != null && m.isValid()) m.remove();
        }
        captives.clear();
        World w = pl.world;
        locked = false;
        Palace.gateClosed = false;
        if (w != null) Palace.setGate(w, false);
    }

    void shutdown() {
        for (PalaceBot b : new ArrayList<>(alive.values())) b.dispose();
        alive.clear();
        for (Mannequin m : captives.values()) {
            if (m != null && m.isValid()) m.remove();
        }
        captives.clear();
    }

    private void tendCaptives(World w) {
        if (!pl.getConfig().getBoolean("palace.captives", true)) return;
        List<Palace.Cage> list = Palace.cages();
        for (int i = 0; i < list.size(); i++) {
            Palace.Cage c = list.get(i);
            if (!c.captive) continue;
            Mannequin cur = captives.get(i);
            if (cur != null && cur.isValid()) continue;
            if (!w.isChunkLoaded(c.x >> 4, c.z >> 4)) continue;
            boolean close = false;
            for (Player p : w.getPlayers()) {
                if (Math.hypot(p.getLocation().getX() - c.x, p.getLocation().getZ() - c.z) < 140.0) {
                    close = true;
                    break;
                }
            }
            if (!close) continue;
            final String nm = "HelplessJohn_" + (i + 1);
            try {
                Mannequin m = w.spawn(new Location(w, c.x + 0.5, c.y + 1.0, c.z + 0.5), Mannequin.class, e -> {
                    e.setPersistent(false);
                    e.customName(Component.text(nm));
                    e.setCustomNameVisible(true);
                    e.setInvulnerable(true);
                    e.setGravity(false);
                    try {
                        e.setDescription(null);
                    } catch (Throwable ignored) {
                    }
                });
                captives.put(i, m);
            } catch (Throwable t) {
                pl.getLogger().warning("Captive spawn: " + t);
                return;
            }
        }
    }
}
