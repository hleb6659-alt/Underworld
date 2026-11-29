import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

final class Fall implements Runnable {

    private final UnderworldPlugin pl;
    private final Map<UUID, Long> fallers = new HashMap<>();
    private int tick;

    Fall(UnderworldPlugin pl) {
        this.pl = pl;
    }

    void start(Player p) {
        fallers.put(p.getUniqueId(), System.currentTimeMillis());
    }

    boolean falling(Player p) {
        return fallers.containsKey(p.getUniqueId());
    }

    void stop(Player p) {
        fallers.remove(p.getUniqueId());
    }

    @Override
    public void run() {
        World w = pl.world;
        tick++;
        double cap = pl.getConfig().getDouble("fall.speed", 0.8);
        Iterator<Map.Entry<UUID, Long>> it = fallers.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Long> en = it.next();
            Player p = pl.getServer().getPlayer(en.getKey());
            if (p == null || !p.isOnline() || w == null || !p.getWorld().equals(w)
                    || System.currentTimeMillis() - en.getValue() > 40000L) {
                it.remove();
                continue;
            }
            if (p.isOnGround() && System.currentTimeMillis() - en.getValue() > 1000L) {
                it.remove();
                continue;
            }
            Vector v = p.getVelocity();
            double min = -cap;
            int bx = p.getLocation().getBlockX();
            int bz = p.getLocation().getBlockZ();
            if (p.getLocation().getY() < pl.gen.surfaceY(bx, bz) + 14) min = -0.35;
            if (v.getY() < min) {
                v.setY(min);
                p.setVelocity(v);
            }
            p.setFallDistance(0f);
            if (tick % 20 == 0) {
                p.playSound(p.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, SoundCategory.AMBIENT, 0.7f, 0.9f);
            }
            if (tick % 4 == 0) {
                p.spawnParticle(Particle.ASH, p.getLocation().add(0, 1, 0), 10, 2.5, 3, 2.5, 0);
            }
        }
    }
}
