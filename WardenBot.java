import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;

import java.util.UUID;

final class WardenBot extends PvpBot {

    WardenBot(UnderworldPlugin plugin, Bots manager, BotType type) {
        super(plugin, manager, type, new UUID(0L, 0L));
        helmet = armor(Material.DIAMOND_HELMET);
        chestplate = armor(Material.DIAMOND_CHESTPLATE);
        leggings = armor(Material.DIAMOND_LEGGINGS);
        boots = armor(Material.DIAMOND_BOOTS);
        ItemStack sword = new ItemStack(Material.DIAMOND_SWORD);
        sword.addUnsafeEnchantment(Enchantment.SHARPNESS, 5);
        sword.editMeta(m -> m.setUnbreakable(true));
        weapon = sword;
        meleeDamage = 10.0;
        gapples = plugin.getConfig().getInt("rare.warden-gapples", 12);
        eapples = 0;
        pearls = 0;
        totemsLeft = 0;
    }

    private static ItemStack armor(Material m) {
        ItemStack it = new ItemStack(m);
        it.addUnsafeEnchantment(Enchantment.PROTECTION, 4);
        it.editMeta(ArmorMeta.class, meta -> {
            meta.setUnbreakable(true);
            meta.setTrim(new ArmorTrim(TrimMaterial.AMETHYST, TrimPattern.WARD));
        });
        return it;
    }

    void vanishBody() {
        entity.setInvisible(true);
        entity.setCustomNameVisible(false);
    }

    @Override
    protected int lifeSeconds() {
        return 0;
    }

    @Override
    protected double enemyRange() {
        return 60.0;
    }

    @Override
    protected boolean specialTick(double dist) {
        return false;
    }

    @Override
    protected boolean canFlyAway() {
        return false;
    }
}
