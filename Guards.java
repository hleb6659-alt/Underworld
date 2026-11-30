import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

final class Guards implements Runnable {

    static NamespacedKey key;

    private final UnderworldPlugin pl;
    private final Random random = new Random();
    private final Map<String, PvpBot> active = new HashMap<>();

    Guards(UnderworldPlugin pl) {
        this.pl = pl;
    }

    static void add(Chunk ch, String kind, int x, int y, int z) {
        PersistentDataContainer pdc = ch.getPersistentDataContainer();
        String cur = pdc.get(key, PersistentDataType.STRING);
        String e = kind + "," + x + "," + y + "," + z + ",1";
        pdc.set(key, PersistentDataType.STRING, cur == null || cur.isEmpty() ? e : cur + ";" + e);
    }

    private static void markDead(Chunk ch, int idx) {
        PersistentDataContainer pdc = ch.getPersistentDataContainer();
        String cur = pdc.get(key, PersistentDataType.STRING);
        if (cur == null) return;
        String[] es = cur.split(";");
        if (idx >= es.length) return;
        String[] s = es[idx].split(",");
        if (s.length < 5) return;
        s[4] = "0";
        es[idx] = String.join(",", s);
        pdc.set(key, PersistentDataType.STRING, String.join(";", es));
    }

    @Override
    public void run() {
        World w = pl.world;
        if (w == null) return;
        for (Player p : w.getPlayers()) {
            if (p.isDead()) continue;
            Location pos = p.getLocation();
            int pcx = pos.getBlockX() >> 4;
            int pcz = pos.getBlockZ() >> 4;
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    int cx = pcx + dx;
                    int cz = pcz + dz;
                    if (!w.isChunkLoaded(cx, cz)) continue;
                    Chunk c = w.getChunkAt(cx, cz);
                    String data = c.getPersistentDataContainer().get(key, PersistentDataType.STRING);
                    if (data == null || data.isEmpty()) continue;
                    String[] es = data.split(";");
                    for (int i = 0; i < es.length; i++) {
                        String[] s = es[i].split(",");
                        if (s.length < 5 || !"1".equals(s[4])) continue;
                        String k = cx + ":" + cz + ":" + i;
                        PvpBot cur = active.get(k);
                        if (cur != null && cur.isAlive()) continue;
                        active.remove(k);
                        int x = Integer.parseInt(s[1]);
                        int y = Integer.parseInt(s[2]);
                        int z = Integer.parseInt(s[3]);
                        double flat = Math.hypot(pos.getX() - x, pos.getZ() - z);
                        if (y == -1) {
                            if (flat > 30.0) continue;
                        } else if (flat > 26.0 || Math.abs(pos.getY() - y) > 14.0) {
                            continue;
                        }
                        spawn(w, k, cx, cz, i, s[0], x, y, z);
                    }
                }
            }
        }
    }

    private void spawn(World w, String k, int cx, int cz, int idx, String kind, int x, int y, int z) {
        Location home;
        if (y == -1) {
            int sy = Spots.stand(pl, w, x, z);
            if (sy < 0) return;
            home = new Location(w, x + 0.5, sy, z + 0.5);
        } else {
            home = new Location(w, x + 0.5, y, z + 0.5);
        }
        String nick = Encounters.nick(pl, random);
        pl.boss.bots.loadSkin(nick);
        GearBot g = GearBot.make(pl, pl.boss.bots, kind, new BotType("guard", nick, nick), home);
        if (g == null) return;
        try {
            g.spawn(home, false);
        } catch (Throwable t) {
            pl.getLogger().warning("Guard spawn: " + t);
            g.dispose();
            return;
        }
        if (!g.isAlive()) return;
        pl.mobs.register(g);
        active.put(k, g);
        pl.mobs.onDeath(g, () -> {
            active.remove(k);
            if (w.isChunkLoaded(cx, cz)) markDead(w.getChunkAt(cx, cz), idx);
        });
    }

    void clear() {
        for (PvpBot b : active.values()) b.dispose();
        active.clear();
    }
}
