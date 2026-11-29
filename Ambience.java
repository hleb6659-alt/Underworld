import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.Random;

final class Ambience implements Runnable {

    private static final String[] WHISPERS = {
            "Ты слышишь шаги позади.", "Здесь нельзя долго стоять.", "Не оглядывайся.",
            "Кто-то ждёт у башни.", "Тебя уже заметили.", "Земля дышит."
    };

    private final UnderworldPlugin pl;
    private final Random random = new Random();

    Ambience(UnderworldPlugin pl) {
        this.pl = pl;
    }

    @Override
    public void run() {
        World w = pl.world;
        if (w == null) return;
        FileConfiguration c = pl.getConfig();
        boolean enabled = c.getBoolean("ambience.enabled", true);
        boolean particles = c.getBoolean("ambience.particles", true);
        double soundChance = c.getDouble("ambience.sound-chance", 0.03);
        double darkChance = c.getDouble("ambience.darkness-chance", 0.0005);
        double whisperChance = c.getDouble("ambience.whisper-chance", 0.0006);
        for (Player p : w.getPlayers()) {
            if (p.isDead()) continue;
            Location loc = p.getLocation();
            int bx = loc.getBlockX();
            int bz = loc.getBlockZ();
            if (pl.gen.lowered(bx, bz) > 14 && loc.getY() < pl.gen.surfaceY(bx, bz) + 3) {
                pl.ach.give(p, "canyon");
            }
            if (!enabled) continue;
            if (particles) {
                p.spawnParticle(Particle.ASH, loc.clone().add(0, 2, 0), 12, 6, 3, 6, 0);
                for (int i = 0; i < 3; i++) {
                    int x = bx + random.nextInt(25) - 12;
                    int z = bz + random.nextInt(25) - 12;
                    if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                    if (pl.gen.lowered(x, z) > 8) {
                        int y = pl.gen.surfaceY(x, z) + 1;
                        p.spawnParticle(Particle.SOUL, new Location(w, x + 0.5, y + 0.3, z + 0.5), 3, 0.4, 0.3, 0.4, 0.02);
                    }
                }
            }
            if (random.nextDouble() < soundChance) playRandom(p);
            if (pl.gen.lowered(bx, bz) > 14 && loc.getY() < pl.gen.surfaceY(bx, bz) + 3 && random.nextDouble() < 0.4) {
                p.playSound(loc, Sound.ENTITY_WARDEN_HEARTBEAT, SoundCategory.AMBIENT, 0.5f, 0.8f);
            }
            if (random.nextDouble() < whisperChance) {
                p.sendActionBar(Component.text(WHISPERS[random.nextInt(WHISPERS.length)], NamedTextColor.DARK_GRAY, TextDecoration.ITALIC));
            }
            if (random.nextDouble() < darkChance) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 120, 0, false, false));
                p.playSound(loc, Sound.ENTITY_WARDEN_NEARBY_CLOSE, SoundCategory.AMBIENT, 0.6f, 0.8f);
            }
        }
    }

    private void playRandom(Player p) {
        Location loc = p.getLocation();
        double a = random.nextDouble() * Math.PI * 2;
        double dist = 15 + random.nextDouble() * 20;
        Location src = loc.clone().add(Math.cos(a) * dist, 0, Math.sin(a) * dist);
        int kind = random.nextInt(4);
        if (kind == 0) {
            p.playSound(src, Sound.AMBIENT_CAVE, SoundCategory.AMBIENT, 0.8f, 0.9f);
        } else if (kind == 1) {
            p.playSound(src, Sound.ENTITY_WARDEN_NEARBY_CLOSE, SoundCategory.AMBIENT, 0.5f, 0.7f);
        } else if (kind == 2) {
            p.playSound(src, Sound.ENTITY_GHAST_AMBIENT, SoundCategory.AMBIENT, 0.4f, 0.6f);
        } else {
            final double step = dist / 6.0;
            final double ca = Math.cos(a);
            final double sa = Math.sin(a);
            for (int i = 0; i < 5; i++) {
                final int k = i;
                Bukkit.getScheduler().runTaskLater(pl, () -> {
                    if (!p.isOnline()) return;
                    Location l = p.getLocation().clone().add(ca * (dist - step * k), 0, sa * (dist - step * k));
                    p.playSound(l, Sound.BLOCK_SOUL_SAND_STEP, SoundCategory.AMBIENT, 0.9f, 0.8f);
                }, 7L * i);
            }
        }
    }
}
