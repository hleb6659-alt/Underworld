import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

final class GearBot extends PvpBot {

    private final Location home;
    private final double aggro;
    private final int life;
    private int homeTicks;

    GearBot(UnderworldPlugin plugin, Bots manager, BotType type, Location home, String armor, int prot,
            int sharp, int apples, double aggro, int life) {
        super(plugin, manager, type, new UUID(0L, 0L));
        this.home = home;
        this.aggro = aggro;
        this.life = life;
        helmet = piece(armor, "HELMET", prot);
        chestplate = piece(armor, "CHESTPLATE", prot);
        leggings = piece(armor, "LEGGINGS", prot);
        boots = piece(armor, "BOOTS", prot);
        ItemStack sword = new ItemStack(Material.DIAMOND_SWORD);
        sword.addUnsafeEnchantment(Enchantment.SHARPNESS, sharp);
        sword.editMeta(m -> m.setUnbreakable(true));
        weapon = sword;
        meleeDamage = 7.0 + 0.5 * sharp + 0.5;
        gapples = apples;
        eapples = 0;
        pearls = 0;
        totemsLeft = 0;
    }

    private static ItemStack piece(String armor, String part, int prot) {
        ItemStack it = new ItemStack(Material.valueOf(armor + "_" + part));
        it.addUnsafeEnchantment(Enchantment.PROTECTION, prot);
        it.editMeta(meta -> meta.setUnbreakable(true));
        return it;
    }

    static GearBot make(UnderworldPlugin pl, Bots bots, String kind, BotType type, Location home) {
        String armor;
        int prot;
        int sharp;
        int apples;
        double aggro;
        int life;
        if (kind.equals("guard")) {
            armor = "DIAMOND";
            prot = 3;
            sharp = 4;
            apples = pl.getConfig().getInt("guard.gapples", 12);
            aggro = pl.getConfig().getDouble("guard.aggro-range", 28.0);
            life = pl.getConfig().getInt("guard.lifetime-seconds", 600);
        } else if (kind.equals("mansion")) {
            armor = "NETHERITE";
            prot = 3;
            sharp = 4;
            apples = pl.getConfig().getInt("mansion.boss-gapples", 20);
            aggro = 45.0;
            life = 900;
        } else if (kind.startsWith("b_") && kind.length() == 4) {
            char t = kind.charAt(2);
            prot = kind.charAt(3) - '0';
            armor = t == 'i' ? "IRON" : t == 'd' ? "DIAMOND" : "NETHERITE";
            sharp = 3;
            apples = pl.getConfig().getInt("bunker.bot-gapples", 4);
            aggro = 26.0;
            life = 600;
        } else {
            return null;
        }
        return new GearBot(pl, bots, type, home, armor, prot, sharp, apples, aggro, life);
    }

    @Override
    protected int lifeSeconds() {
        return life;
    }

    @Override
    protected double enemyRange() {
        return aggro;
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
