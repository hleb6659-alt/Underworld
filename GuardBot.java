import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

final class GuardBot extends PvpBot {

    private final Location home;
    private int homeTicks;

    GuardBot(UnderworldPlugin plugin, Bots manager, BotType type, Location home) {
        super(plugin, manager, type, new UUID(0L, 0L));
        this.home = home;
        helmet = armor(Material.DIAMOND_HELMET);
        chestplate = armor(Material.DIAMOND_CHESTPLATE);
        leggings = armor(Material.DIAMOND_LEGGINGS);
        boots = armor(Material.DIAMOND_BOOTS);
        ItemStack sword = new ItemStack(Material.DIAMOND_SWORD);
        sword.addUnsafeEnchantment(Enchantment.SHARPNESS, 4);
        sword.editMeta(m -> m.setUnbreakable(true));
        weapon = sword;
        meleeDamage = 9.5;
        gapples = plugin.getConfig().getInt("guard.gapples", 12);
        eapples = 0;
        pearls = 0;
        totemsLeft = 0;
    }

    private static ItemStack armor(Material m) {
        ItemStack it = new ItemStack(m);
        it.addUnsafeEnchantment(Enchantment.PROTECTION, 3);
        it.editMeta(meta -> meta.setUnbreakable(true));
        return it;
    }

    @Override
    protected int lifeSeconds() {
        return plugin.getConfig().getInt("guard.lifetime-seconds", 600);
    }

    @Override
    protected double enemyRange() {
        return plugin.getConfig().getDouble("guard.aggro-range", 28.0);
    }

    @Override
    protected boolean specialTick(double dist) {
        homeTicks = 0;
        if (location().distanceSquared(home) > 45.0 * 45.0) {
            entity.teleport(home);
            target = null;
            return true;
        }
        return false;
    }

    @Override
    protected void idle() {
        holdStill();
        if (++homeTicks > 80 && location().distanceSquared(home) > 36.0) {
            entity.teleport(home);
            homeTicks = 0;
        }
    }

    @Override
    protected boolean canFlyAway() {
        return false;
    }
}
