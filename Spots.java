import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.entity.Mannequin;
import org.bukkit.util.Vector;

import java.util.Random;

final class Spots {

    static final Random R = new Random();

    static int stand(UnderworldPlugin pl, World w, int x, int z) {
        if (!w.isChunkLoaded(x >> 4, z >> 4)) return -1;
        int base = pl.gen.surfaceY(x, z);
        for (int y = base + 14; y >= base - 4; y--) {
            Block b = w.getBlockAt(x, y, z);
            if (b.getType().isSolid()) {
                Block u = b.getRelative(BlockFace.UP);
                if (u.isPassable() && u.getRelative(BlockFace.UP).isPassable()) return y + 1;
                return -1;
            }
        }
        return -1;
    }

    static Location find(UnderworldPlugin pl, World w, Player p, double min, double max, boolean los) {
        Location pos = p.getLocation();
        double baseYaw = Math.toRadians(pos.getYaw());
        for (int i = 0; i < 14; i++) {
            double a = los ? baseYaw + Math.toRadians((R.nextDouble() - 0.5) * 100.0) : R.nextDouble() * Math.PI * 2;
            double dist = min + R.nextDouble() * (max - min);
            int bx = (int) Math.floor(pos.getX() - Math.sin(a) * dist);
            int bz = (int) Math.floor(pos.getZ() + Math.cos(a) * dist);
            if (Math.hypot(bx, bz) < Tower.FIELD_R + 12) continue;
            if (Palace.within(bx, bz, 140)) continue;
            if (pl.gen.nearAbyss(bx, bz, 20)) continue;
            int y = stand(pl, w, bx, bz);
            if (y < 0) continue;
            Location loc = new Location(w, bx + 0.5, y, bz + 0.5);
            if (los && !p.hasLineOfSight(loc.clone().add(0, 1.6, 0))) continue;
            return loc;
        }
        return null;
    }

    static void step(Mannequin e, Vector dir, double speed) {
        if (dir.lengthSquared() < 1e-6) return;
        Vector d = dir.clone().setY(0).normalize();
        Vector v = e.getVelocity();
        v.setX(d.getX() * speed).setZ(d.getZ() * speed);
        Block feet = e.getLocation().add(d.clone().multiply(0.7)).getBlock();
        if (e.isOnGround() && !feet.isPassable() && feet.getRelative(BlockFace.UP).isPassable()
                && feet.getRelative(0, 2, 0).isPassable()) {
            v.setY(0.42);
        }
        e.setVelocity(v);
        e.setRotation((float) Math.toDegrees(Math.atan2(-d.getX(), d.getZ())), 0f);
    }
}
