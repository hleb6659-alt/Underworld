import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;

import java.util.UUID;

final class OathBinder extends PvpBot {

    private int homeTicks;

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
    protected boolean specialTick(double dist) {
        homeTicks = 0;
        if (location().distanceSquared(home()) > 75.0 * 75.0) {
            entity.teleport(home());
            target = null;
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
