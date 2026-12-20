import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.util.Vector;

import java.util.Random;
import java.util.UUID;

final class BandMember extends PvpBot {

    private final Band band;
    private Location goal;
    private int goalTicks;

    BandMember(UnderworldPlugin plugin, Bots manager, BotType type, Band band) {
        super(plugin, manager, type, new UUID(0L, 0L));
        this.band = band;
        this.aggressive = false;
        gapples = 2;
        eapples = 0;
        pearls = 0;
        totemsLeft = 0;
    }

    static Material mat(String name, Material fallback) {
        Material m = Material.matchMaterial(name);
        return m == null ? fallback : m;
    }

    void gear(Random r, boolean leader) {
        if (leader) {
            helmet = new ItemStack(Material.GOLDEN_HELMET);
            chestplate = new ItemStack(Material.GOLDEN_CHESTPLATE);
            leggings = new ItemStack(Material.GOLDEN_LEGGINGS);
            boots = new ItemStack(Material.GOLDEN_BOOTS);
            weapon = new ItemStack(mat("COPPER_SWORD", Material.IRON_SWORD));
            meleeDamage = 5.5;
            return;
        }
        helmet = piece(r, "HELMET", Material.LEATHER_HELMET, Material.GOLDEN_HELMET);
        chestplate = piece(r, "CHESTPLATE", Material.LEATHER_CHESTPLATE, Material.GOLDEN_CHESTPLATE);
        leggings = piece(r, "LEGGINGS", Material.LEATHER_LEGGINGS, Material.GOLDEN_LEGGINGS);
        boots = piece(r, "BOOTS", Material.LEATHER_BOOTS, Material.GOLDEN_BOOTS);
        Material[] swords = {Material.WOODEN_SWORD, Material.STONE_SWORD, Material.GOLDEN_SWORD, mat("COPPER_SWORD", Material.IRON_SWORD)};
        double[] dmg = {4.0, 5.0, 4.0, 5.5};
        int i = r.nextInt(swords.length);
        weapon = new ItemStack(swords[i]);
        meleeDamage = dmg[i];
    }

    private static ItemStack piece(Random r, String part, Material leather, Material gold) {
        int k = r.nextInt(3);
        if (k == 0) {
            ItemStack it = new ItemStack(leather);
            it.editMeta(LeatherArmorMeta.class, m -> m.setColor(Color.fromRGB(r.nextInt(256), r.nextInt(256), r.nextInt(256))));
            return it;
        }
        if (k == 1) return new ItemStack(gold);
        return new ItemStack(mat("COPPER_" + part, gold));
    }

    @Override
    protected int lifeSeconds() {
        return plugin.getConfig().getInt("band.fight-seconds", 240);
    }

    @Override
    protected double enemyRange() {
        return 50.0;
    }

    @Override
    protected boolean specialTick(double dist) {
        return false;
    }

    @Override
    protected boolean canFlyAway() {
        return false;
    }

    @Override
    public void onAttacked(EntityDamageByEntityEvent e) {
        Player p = null;
        if (e.getDamager() instanceof Player pl) p = pl;
        else if (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player ps) p = ps;
        if (p != null && !aggressive) band.provoke(p);
    }

    @Override
    protected void idle() {
        Location pos = location();
        Location home = band.home;
        if (goal == null || ++goalTicks > 100 || pos.distanceSquared(goal) < 4.0) {
            double a = Spots.R.nextDouble() * Math.PI * 2;
            double d = 2 + Spots.R.nextDouble() * 12;
            goal = home.clone().add(Math.cos(a) * d, 0, Math.sin(a) * d);
            goalTicks = 0;
        }
        Vector dir = new Vector(goal.getX() - pos.getX(), 0, goal.getZ() - pos.getZ());
        Spots.step(entity, dir, 0.18);
    }
}
