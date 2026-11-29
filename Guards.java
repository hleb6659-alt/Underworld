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
    private final Map<Long, PvpBot> active = new HashMap<>();

    Guards(UnderworldPlugin pl) {
        this.pl = pl;
    }

    @Override
    public void run() {
        World w = pl.world;
        if (w == null) return;
        for (Player p : w.getPlayers()) {
            if (p.isDead()) continue;
            int pcx = p.getLocation().getBlockX() >> 4;
            int pcz = p.getLocation().getBlockZ() >> 4;
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    int cx = pcx + dx;
                    int cz = pcz + dz;
                    if (!w.isChunkLoaded(cx, cz)) continue;
                    Chunk c = w.getChunkAt(cx, cz);
                    String data = c.getPersistentDataContainer().get(key, PersistentDataType.STRING);
                    if (data == null) continue;
                    String[] s = data.split(",");
                    if (s.length < 3 || !"1".equals(s[2])) continue;
                    long k = ((long) cx << 32) ^ (cz & 0xffffffffL);
                    PvpBot cur = active.get(k);
                    if (cur != null && cur.isAlive()) continue;
                    active.remove(k);
                    int x = Integer.parseInt(s[0]);
                    int z = Integer.parseInt(s[1]);
                    if (Math.hypot(p.getLocation().getX() - x, p.getLocation().getZ() - z) > 30.0) continue;
                    spawn(w, k, cx, cz, x, z);
                }
            }
        }
    }

    private void spawn(World w, long k, int cx, int cz, int x, int z) {
        int y = Spots.stand(pl, w, x, z);
        if (y < 0) return;
        Location home = new Location(w, x + 0.5, y, z + 0.5);
        String nick = Encounters.nick(pl, random);
        pl.boss.bots.loadSkin(nick);
        GuardBot g = new GuardBot(pl, pl.boss.bots, new BotType("guard", nick, nick), home);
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
            if (w.isChunkLoaded(cx, cz)) {
                PersistentDataContainer pdc = w.getChunkAt(cx, cz).getPersistentDataContainer();
                pdc.set(key, PersistentDataType.STRING, x + "," + z + ",0");
            }
        });
    }

    void clear() {
        for (PvpBot b : active.values()) b.dispose();
        active.clear();
    }
}
