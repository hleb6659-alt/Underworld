import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

final class Encounters implements Runnable {

    static final String[] NICKS = {
            "ShadowNoob", "FelloHello", "Kyro_77", "NightMiner", "Voidwalker", "PixelPete", "xX_Dark_Xx", "MinerMike",
            "CraftyFox", "IronJaw", "Blaze_Boy", "SilentMoth", "RustyNail", "Cobalt_9", "GrimTrader", "AshWalker",
            "Nova_Kid", "TheQuiet", "DustyBoots", "Slimey_01", "BoneCollector", "Marrow", "Pale_Eye", "WolfPack_X",
            "Hollow_Jack", "RedstoneRay", "MudRunner", "Lanternist", "StoneWake", "Ghost_Ann", "CopperTop", "Tin_Man_4",
            "NoSleep22", "DeepDelver", "EmberFall", "Nyx_Rider", "OldSkeleton", "CrawlerZ", "Cinder_K", "Mossback"
    };

    private final UnderworldPlugin pl;
    private final Random random = new Random();
    private final Map<UUID, Long> bandCd = new HashMap<>();
    private final Map<UUID, Long> rareCd = new HashMap<>();
    private Band band;
    private PvpBot rare;
    private int rareAge;
    private int counter;

    Encounters(UnderworldPlugin pl) {
        this.pl = pl;
    }

    static String nick(UnderworldPlugin pl, Random r) {
        List<String> list = pl.getConfig().getStringList("guard.nicks");
        if (list.isEmpty()) return NICKS[r.nextInt(NICKS.length)];
        return list.get(r.nextInt(list.size()));
    }

    void clear() {
        if (band != null) band.vanish();
        band = null;
        if (rare != null) rare.dispose();
        rare = null;
    }

    @Override
    public void run() {
        World w = pl.world;
        if (w == null) return;
        int stay = Math.max(5, pl.getConfig().getInt("band.stay-seconds", 75)) * 20;
        if (band != null && !band.tick(stay)) band = null;
        if (rare != null) {
            int max = pl.getConfig().getInt("rare.duration-seconds", 180);
            if (!rare.isAlive() || ++rareAge > max) {
                rare.dispose();
                rare = null;
            }
        }
        int every = Math.max(1, pl.getConfig().getInt("encounters.check-seconds", 30));
        if (++counter < every) return;
        counter = 0;
        long now = System.currentTimeMillis();
        for (Player p : w.getPlayers()) {
            GameMode gm = p.getGameMode();
            if (p.isDead() || gm == GameMode.SPECTATOR || gm == GameMode.CREATIVE) continue;
            Location pos = p.getLocation();
            if (Math.hypot(pos.getX(), pos.getZ()) < Tower.FIELD_R + 40) continue;
            if (pl.getConfig().getBoolean("band.enabled", true) && band == null
                    && ready(bandCd, p, now, pl.getConfig().getDouble("band.cooldown-minutes", 30.0))
                    && random.nextDouble() < pl.getConfig().getDouble("band.chance", 0.01)) {
                if (spawnBand(w, p)) {
                    bandCd.put(p.getUniqueId(), now);
                    return;
                }
            }
            if (pl.getConfig().getBoolean("rare.enabled", true) && rare == null
                    && ready(rareCd, p, now, pl.getConfig().getDouble("rare.cooldown-minutes", 60.0))
                    && random.nextDouble() < pl.getConfig().getDouble("rare.chance", 0.002)) {
                if (spawnRare(w, p)) {
                    rareCd.put(p.getUniqueId(), now);
                    return;
                }
            }
        }
    }

    private boolean ready(Map<UUID, Long> map, Player p, long now, double minutes) {
        Long last = map.get(p.getUniqueId());
        return last == null || now - last >= (long) (minutes * 60000.0);
    }

    boolean spawnBand(World w, Player p) {
        Location c = Spots.find(pl, w, p, 40, 60, true);
        if (c == null) return false;
        Band b = new Band(c);
        int count = Math.max(0, pl.getConfig().getInt("band.members", 10));
        Set<String> used = new HashSet<>();
        List<BandMember> list = new ArrayList<>();
        for (int i = 0; i <= count; i++) {
            boolean leader = i == 0;
            String name = leader ? "ParrotX2" : nick(pl, random);
            if (!leader && !used.add(name)) name = name + random.nextInt(10);
            pl.boss.bots.loadSkin(name);
            BandMember m = new BandMember(pl, pl.boss.bots, new BotType(leader ? "band_leader" : "band", name, name), b);
            m.gear(random, leader);
            double a = random.nextDouble() * Math.PI * 2;
            double d = leader ? 0.0 : 1.5 + random.nextDouble() * 4.0;
            int x = (int) Math.floor(c.getX() + Math.cos(a) * d);
            int z = (int) Math.floor(c.getZ() + Math.sin(a) * d);
            int y = Spots.stand(pl, w, x, z);
            Location at = y < 0 ? c.clone() : new Location(w, x + 0.5, y, z + 0.5);
            try {
                m.spawn(at, false);
            } catch (Throwable t) {
                pl.getLogger().warning("Band spawn: " + t);
                m.dispose();
                continue;
            }
            if (m.isAlive()) {
                pl.mobs.register(m);
                b.members.add(m);
                list.add(m);
            }
        }
        if (list.isEmpty()) return false;
        band = b;
        return true;
    }

    boolean spawnRare(World w, Player p) {
        Location at = Spots.find(pl, w, p, 30, 45, false);
        if (at == null) return false;
        UUID none = new UUID(0L, 0L);
        PvpBot bot;
        try {
            if (random.nextBoolean()) {
                String name = pl.getConfig().getString("callbot.bots.flamefrags.name", "FlameFrags");
                String skin = pl.getConfig().getString("callbot.bots.flamefrags.skin", name);
                pl.boss.bots.loadSkin(skin);
                bot = new FlameFragsBot(pl, pl.boss.bots, new BotType("flamefrags", name, skin), none);
                bot.spawn(at, false);
            } else {
                WardenBot wb = new WardenBot(pl, pl.boss.bots, new BotType("warden", "Warden", "Warden"));
                wb.spawn(at, false);
                wb.vanishBody();
                bot = wb;
            }
        } catch (Throwable t) {
            pl.getLogger().warning("Rare spawn: " + t);
            return false;
        }
        if (!bot.isAlive()) return false;
        pl.mobs.register(bot);
        rare = bot;
        rareAge = 0;
        return true;
    }

    boolean forceBand(Player p) {
        if (band != null) band.vanish();
        band = null;
        return spawnBand(p.getWorld(), p);
    }

    boolean forceRare(Player p) {
        if (rare != null) rare.dispose();
        rare = null;
        return spawnRare(p.getWorld(), p);
    }
}
