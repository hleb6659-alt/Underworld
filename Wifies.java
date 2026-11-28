import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

final class Wifies implements Runnable {

    private final UnderworldPlugin pl;
    private final Random random = new Random();
    private final Map<UUID, Long> cooldown = new HashMap<>();
    private Mannequin entity;
    private Player watched;
    private int counter;
    private int ticks;
    private int fleeTicks;
    private boolean fleeing;
    private Vector fleeDir = new Vector(1, 0, 0);
    private Location lastPos;

    Wifies(UnderworldPlugin pl) {
        this.pl = pl;
    }

    void reload() {
        pl.boss.bots.loadSkin(skinName());
    }

    private String skinName() {
        return pl.getConfig().getString("wifies.skin", "wifies");
    }

    @Override
    public void run() {
        World w = pl.world;
        if (w == null || !pl.getConfig().getBoolean("wifies.enabled", true)) {
            dispose();
            return;
        }
        if (entity != null) {
            tick(w);
            return;
        }
        int every = Math.max(1, pl.getConfig().getInt("wifies.check-seconds", 30)) * 20;
        if (++counter < every) return;
        counter = 0;
        roll(w);
    }

    private void roll(World w) {
        double chance = pl.getConfig().getDouble("wifies.chance", 0.03);
        long cd = (long) (pl.getConfig().getDouble("wifies.cooldown-minutes", 10.0) * 60000.0);
        long now = System.currentTimeMillis();
        for (Player p : w.getPlayers()) {
            GameMode gm = p.getGameMode();
            if (p.isDead() || gm == GameMode.SPECTATOR) continue;
            Location pos = p.getLocation();
            if (Math.hypot(pos.getX(), pos.getZ()) < Tower.FIELD_R + 20) continue;
            Long last = cooldown.get(p.getUniqueId());
            if (last != null && now - last < cd) continue;
            if (random.nextDouble() >= chance) continue;
            Location at = findSpot(w, p);
            if (at == null) continue;
            cooldown.put(p.getUniqueId(), now);
            spawn(p, at);
            return;
        }
    }

    boolean force(Player p) {
        dispose();
        Location at = findSpot(p.getWorld(), p);
        if (at == null) return false;
        spawn(p, at);
        return true;
    }

    private Location findSpot(World w, Player p) {
        double min = pl.getConfig().getDouble("wifies.min-distance", 45.0);
        double max = Math.max(min + 1.0, pl.getConfig().getDouble("wifies.max-distance", 65.0));
        Location pos = p.getLocation();
        double baseYaw = Math.toRadians(pos.getYaw());
        for (int i = 0; i < 10; i++) {
            double a = baseYaw + Math.toRadians((random.nextDouble() - 0.5) * 100.0);
            double dist = min + random.nextDouble() * (max - min);
            int bx = (int) Math.floor(pos.getX() - Math.sin(a) * dist);
            int bz = (int) Math.floor(pos.getZ() + Math.cos(a) * dist);
            if (Math.hypot(bx, bz) < Tower.FIELD_R + 12) continue;
            if (!w.isChunkLoaded(bx >> 4, bz >> 4)) continue;
            int y = pl.gen.surfaceY(bx, bz) + 1;
            Block feet = w.getBlockAt(bx, y, bz);
            if (!feet.isPassable() || !feet.getRelative(BlockFace.DOWN).getType().isSolid()) continue;
            Location loc = new Location(w, bx + 0.5, y, bz + 0.5);
            if (!p.hasLineOfSight(loc.clone().add(0, 1.6, 0))) continue;
            return loc;
        }
        return null;
    }

    private void spawn(Player p, Location at) {
        final String skin = skinName();
        final String name = pl.getConfig().getString("wifies.name", "wifies");
        final boolean show = pl.getConfig().getBoolean("wifies.show-name", true);
        final ResolvableProfile cached = pl.boss.bots.skin(skin);
        entity = at.getWorld().spawn(at, Mannequin.class, m -> {
            m.setPersistent(false);
            m.setInvulnerable(true);
            m.customName(Component.text(name));
            m.setCustomNameVisible(show);
            try {
                m.setDescription(null);
            } catch (Throwable ignored) {
            }
            try {
                m.setProfile(cached != null ? cached : ResolvableProfile.resolvableProfile().name(skin).build());
            } catch (Throwable t) {
                pl.getLogger().warning("Wifies skin: " + t);
            }
        });
        final Mannequin spawned = entity;
        for (long delay : new long[]{5L, 40L, 120L}) {
            Bukkit.getScheduler().runTaskLater(pl, () -> {
                ResolvableProfile s = pl.boss.bots.skin(skin);
                if (s != null && spawned.isValid()) {
                    try {
                        spawned.setProfile(s);
                    } catch (Throwable ignored) {
                    }
                }
            }, delay);
        }
        watched = p;
        ticks = 0;
        fleeTicks = 0;
        fleeing = false;
        lastPos = null;
    }

    private void tick(World w) {
        if (!entity.isValid() || watched == null || !watched.isOnline() || watched.isDead()
                || !watched.getWorld().equals(w)) {
            dispose();
            return;
        }
        ticks++;
        Location pos = entity.getLocation();
        Location target = watched.getLocation();
        double dist = pos.distance(target);
        if (!fleeing) {
            Vector v = entity.getVelocity();
            v.setX(0).setZ(0);
            entity.setVelocity(v);
            face(watched.getEyeLocation());
            int watchTicks = Math.max(1, (int) (pl.getConfig().getDouble("wifies.watch-seconds", 3.0) * 20.0));
            if (ticks >= watchTicks || dist < 25.0) beginFlee(pos, target);
            else if (ticks > 20 * 40) dispose();
            return;
        }
        fleeTicks++;
        if (fleeTicks % 20 == 0) {
            if (lastPos != null && lastPos.distanceSquared(pos) < 2.25) {
                double turn = Math.toRadians(random.nextBoolean() ? 70.0 : -70.0);
                double c = Math.cos(turn);
                double s = Math.sin(turn);
                fleeDir = new Vector(fleeDir.getX() * c - fleeDir.getZ() * s, 0, fleeDir.getX() * s + fleeDir.getZ() * c);
            }
            lastPos = pos.clone();
        }
        double speed = pl.getConfig().getDouble("wifies.run-speed", 0.30);
        Vector m = fleeDir.clone().multiply(speed);
        Vector v = entity.getVelocity();
        v.setX(m.getX()).setZ(m.getZ());
        if (entity.isOnGround() && blockedAhead(m)) v.setY(0.42);
        entity.setVelocity(v);
        float yaw = (float) Math.toDegrees(Math.atan2(-fleeDir.getX(), fleeDir.getZ()));
        entity.setRotation(yaw, 0f);
        if (dist > 90.0 || fleeTicks > 260 || (fleeTicks > 50 && !watched.hasLineOfSight(entity))) dispose();
    }

    private void beginFlee(Location pos, Location target) {
        if (watched != null) pl.ach.give(watched, "wifies");
        fleeing = true;
        fleeTicks = 0;
        double ax = pos.getX() - target.getX();
        double az = pos.getZ() - target.getZ();
        double ang = Math.atan2(az, ax) + Math.toRadians((random.nextDouble() - 0.5) * 70.0);
        fleeDir = new Vector(Math.cos(ang), 0, Math.sin(ang));
        lastPos = pos.clone();
    }

    private boolean blockedAhead(Vector m) {
        if (m.lengthSquared() < 1e-4) return false;
        Location ahead = entity.getLocation().add(m.clone().normalize().multiply(0.7));
        Block feet = ahead.getBlock();
        return !feet.isPassable() && feet.getRelative(BlockFace.UP).isPassable()
                && feet.getRelative(0, 2, 0).isPassable();
    }

    private void face(Location at) {
        Location eye = entity.getEyeLocation();
        double dx = at.getX() - eye.getX();
        double dy = at.getY() - eye.getY();
        double dz = at.getZ() - eye.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        entity.setRotation(yaw, pitch);
    }

    void dispose() {
        if (entity != null && entity.isValid()) entity.remove();
        entity = null;
        watched = null;
    }
}
