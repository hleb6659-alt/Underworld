import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.WindCharge;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.UUID;

final class OathBinder extends PvpBot {

    private int homeTicks;
    private int windCd;
    private int airTicks;

    @Override
    protected String root() {
        return "boss.";
    }

    OathBinder(UnderworldPlugin plugin, Bots manager, BotType type, UUID summoner) {
        super(plugin, manager, type, summoner);
        helmet = armor(Material.NETHERITE_HELMET, true);
        chestplate = armor(Material.NETHERITE_CHESTPLATE, true);
        leggings = armor(Material.NETHERITE_LEGGINGS, false);
        boots = armor(Material.NETHERITE_BOOTS, false);
        ItemStack sword = new ItemStack(Material.NETHERITE_SWORD);
        sword.addUnsafeEnchantment(Enchantment.SHARPNESS, 5);
        sword.editMeta(m -> m.setUnbreakable(true));
        weapon = sword;
        meleeDamage = 11.0;
        gapples = plugin.getConfig().getInt("boss.gapples", 35);
        eapples = 0;
        pearls = plugin.getConfig().getInt("boss.pearls", 0);
        totemsLeft = plugin.getConfig().getInt("boss.totems", 1);
        boostAbsorption = true;
    }

    private static ItemStack armor(Material m, boolean trim) {
        ItemStack it = new ItemStack(m);
        it.addUnsafeEnchantment(Enchantment.PROTECTION, 4);
        it.editMeta(ArmorMeta.class, meta -> {
            meta.setUnbreakable(true);
            if (trim) meta.setTrim(new ArmorTrim(TrimMaterial.EMERALD, TrimPattern.TIDE));
        });
        return it;
    }

    private Location home() {
        return Tower.home(entity.getWorld());
    }

    @Override
    protected double speed() {
        return 0.23 * 1.4;
    }

    void applyEffects() {
        effects();
    }

    private void effects() {
        if (!entity.hasPotionEffect(PotionEffectType.FIRE_RESISTANCE)) {
            entity.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, -1, 0, false, false));
        }
        if (!entity.hasPotionEffect(PotionEffectType.SPEED)) {
            entity.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, -1, 1, false, false));
        }
    }

    private void windEscape() {
        Location l = entity.getLocation();
        entity.getWorld().spawn(l.clone().add(0, 0.1, 0), WindCharge.class, w -> {
            w.setShooter(entity);
            w.setVelocity(new Vector(0, -2, 0));
        });
        Vector v = entity.getVelocity();
        v.setY(1.3);
        entity.setVelocity(v);
        airTicks = 14;
        windCd = 40;
    }

    @Override
    protected boolean specialTick(double dist) {
        homeTicks = 0;
        if (entity.isInsideVehicle()) entity.leaveVehicle();
        if (windCd > 0) windCd--;
        if (entity.getTicksLived() % 100 == 0) effects();
        Location pos = location();
        if (pos.distanceSquared(home()) > 75.0 * 75.0) {
            entity.teleport(home());
            target = null;
            return true;
        }
        if (airTicks > 0) {
            airTicks--;
            Location h = home();
            Vector dir = new Vector(h.getX() - pos.getX(), 0, h.getZ() - pos.getZ());
            if (dir.lengthSquared() > 1.0) {
                dir.normalize().multiply(0.28);
                Vector v = entity.getVelocity();
                v.setX(dir.getX()).setZ(dir.getZ());
                entity.setVelocity(v);
            }
            return true;
        }
        if (windCd == 0 && entity.isOnGround() && pos.getY() < Tower.GY + 0.5
                && Math.hypot(pos.getX(), pos.getZ()) < 40.0) {
            windEscape();
            return true;
        }
        return false;
    }

    @Override
    protected void idle() {
        holdStill();
        if (++homeTicks > 60 && location().distanceSquared(home()) > 100.0) {
            entity.teleport(home());
            homeTicks = 0;
        }
    }

    @Override
    protected boolean canFlyAway() {
        return false;
    }
}
