import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

final class Band {

    final Location home;
    final List<BandMember> members = new ArrayList<>();
    private boolean provoked;
    private int age;

    Band(Location home) {
        this.home = home;
    }

    void provoke(Player p) {
        if (provoked) return;
        provoked = true;
        for (BandMember m : members) {
            if (m.isAlive()) m.provoke(p);
        }
    }

    boolean tick(int stayTicks) {
        age += 20;
        boolean any = false;
        for (BandMember m : members) {
            if (m.isAlive()) any = true;
        }
        if (!any) return false;
        if (!provoked && age >= stayTicks) {
            vanish();
            return false;
        }
        return true;
    }

    void vanish() {
        for (BandMember m : members) {
            if (!m.isAlive()) continue;
            Location l = m.location().add(0, 1, 0);
            l.getWorld().spawnParticle(Particle.POOF, l, 10, 0.3, 0.5, 0.3, 0.02);
            m.dispose();
        }
    }
}
