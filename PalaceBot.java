import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

final class PalaceBot extends PvpBot {

    private enum Mode { MELEE, BOW, XBOW }

    private record Temp(Block block, Material expect, int expire) {
    }

    private record Pend(Block block, Material mat, int life) {
    }

    private static final String[] LOW = {
            "У меня мало здоровья", "Прикройте меня!", "Мне нужно яблоко!"
    };

    private final PalaceBots mgr;
    private final int idx;
    private final Location home;
    private final ItemStack sword;
    private final ItemStack bow;
    private final ItemStack crossbow;
    private Mode mode = Mode.MELEE;
    private int shots, shotCd, rangedCd, xbowCd, modeAge;
    private boolean critStyle = true;
    private int styleCd, tapTicks, mudCd, webCd, pendTicks;
    private final List<Pend> pend = new ArrayList<>();
    private final List<Temp> temps = new ArrayList<>();
    Location lastLoc;

    PalaceBot(UnderworldPlugin plugin, Bots manager, BotType type, PalaceBots mgr, int idx, Location home) {
        super(plugin, manager, type, new UUID(0L, 0L));
        this.mgr = mgr;
        this.idx = idx;
        this.home = home;
        helmet = armor(Material.NETHERITE_HELMET, TrimPattern.SENTRY);
        chestplate = armor(Material.NETHERITE_CHESTPLATE, TrimPattern.VEX);
        leggings = armor(Material.NETHERITE_LEGGINGS, null);
        boots = armor(Material.NETHERITE_BOOTS, null);
        ItemStack s = new ItemStack(Material.NETHERITE_SWORD);
        s.addUnsafeEnchantment(Enchantment.SHARPNESS, 5);
        s.editMeta(m -> m.setUnbreakable(true));
        sword = s;
        weapon = s;
        meleeDamage = 15.0;
        ItemStack b = new ItemStack(Material.BOW);
        b.addUnsafeEnchantment(Enchantment.POWER, 5);
        b.addUnsafeEnchantment(Enchantment.PUNCH, 2);
        b.addUnsafeEnchantment(Enchantment.FLAME, 1);
        b.editMeta(m -> m.setUnbreakable(true));
        bow = b;
        ItemStack c = new ItemStack(Material.CROSSBOW);
        c.editMeta(CrossbowMeta.class, m -> {
            m.addChargedProjectile(new ItemStack(Material.ARROW));
            m.setUnbreakable(true);
        });
        crossbow = c;
        gapples = plugin.getConfig().getInt("palace.gapples", 50);
        eapples = 0;
        pearls = 0;
        totemsLeft = 1;
        boostAbsorption = true;
        rangedCd = 100 + random.nextInt(200);
        xbowCd = 100 + random.nextInt(200);
        mudCd = 80 + random.nextInt(120);
        webCd = 200 + random.nextInt(200);
    }

    private static ItemStack armor(Material m, TrimPattern pattern) {
        ItemStack it = new ItemStack(m);
        it.addUnsafeEnchantment(Enchantment.PROTECTION, 4);
        it.editMeta(ArmorMeta.class, meta -> {
            meta.setUnbreakable(true);
            if (pattern != null) meta.setTrim(new ArmorTrim(TrimMaterial.EMERALD, pattern));
        });
        return it;
    }

    @Override
    protected String root() {
        return "palace.";
    }

    @Override
    protected int lifeSeconds() {
        return 0;
    }

    @Override
    protected double speed() {
        return 0.29;
    }

    @Override
    protected boolean canFlyAway() {
        return false;
    }

    @Override
    protected void cleanup() {
        for (Temp t : temps) {
            if (t.block().getType() == t.expect()) t.block().setType(Material.AIR, false);
        }
        temps.clear();
    }

    @Override
    public void onAttacked(EntityDamageByEntityEvent e) {
        Player p = null;
        if (e.getDamager() instanceof Player pl) {
            p = pl;
        } else if (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player sp) {
            p = sp;
        }
        if (p != null && validTarget(p, summoner) && Palace.arena(p.getLocation())
                && (target == null || random.nextInt(3) == 0)) {
            target = p;
        }
    }

    // ---------- движение ----------

    private void hold(ItemStack item) {
        entity.getEquipment().setItemInMainHand(item);
    }

    private boolean blockedAhead(Vector m) {
        if (m.lengthSquared() < 1e-4) return false;
        Location ahead = entity.getLocation().add(m.clone().normalize().multiply(0.7));
        Block feet = ahead.getBlock();
        return !feet.isPassable() && feet.getRelative(BlockFace.UP).isPassable()
                && feet.getRelative(0, 2, 0).isPassable();
    }

    private boolean wallAhead(Vector m) {
        if (m.lengthSquared() < 1e-4) return false;
        Block feet = entity.getLocation().add(m.clone().normalize().multiply(0.8)).getBlock();
        return !feet.isPassable() && !feet.getRelative(BlockFace.UP).isPassable();
    }

    private void walk(Vector dir, double sp, boolean hop) {
        Vector m = dir.clone().setY(0);
        if (m.lengthSquared() < 1e-6) {
            holdStill();
            return;
        }
        m.normalize().multiply(sp);
        Vector v = entity.getVelocity();
        v.setX(m.getX()).setZ(m.getZ());
        if (entity.isOnGround() && (hop || blockedAhead(m))) v.setY(0.42);
        if (entity.isInWater()) v.setY(Math.max(v.getY(), 0.12));
        entity.setVelocity(v);
    }

    @Override
    protected void idle() {
        Location me = entity.getLocation();
        double d2 = me.distanceSquared(home);
        if (d2 > 130.0 * 130.0) {
            entity.teleport(home);
            return;
        }
        if (d2 > 6.25) {
            walk(home.toVector().subtract(me.toVector()), 0.2, false);
        } else {
            holdStill();
        }
    }

    // ---------- основной цикл боя ----------

    @Override
    protected boolean specialTick(double dist) {
        Location me = entity.getLocation();
        lastLoc = me;
        if (me.distanceSquared(home) > 130.0 * 130.0) {
            entity.teleport(home);
            target = null;
            return true;
        }
        if (target.isDead()) {
            say("Следующий!", 20000L);
            target = null;
            return true;
        }
        if (!Palace.arena(target.getLocation())) {
            target = null;
            return true;
        }
        if (rangedCd > 0) rangedCd--;
        if (xbowCd > 0) xbowCd--;
        if (mudCd > 0) mudCd--;
        if (webCd > 0) webCd--;
        if (styleCd > 0) styleCd--;
        if (tapTicks > 0) tapTicks--;
        expireTemps();

        double hp = entity.getHealth();
        double eatHp = plugin.getConfig().getDouble("palace.eat-health", 12.0);
        double fleeHp = plugin.getConfig().getDouble("palace.flee-health", 8.0);
        boolean canHeal = gapples > 0 || eapples > 0;
        if (!mgr.buffed && hp > eatHp && eatTicks == 0) {
            gather();
            return true;
        }

        tickEating();
        if (mode != Mode.MELEE && eatTicks == 0 && eatCd == 0 && hp <= eatHp && canHeal) {
            endRanged();
        }
        if (mode == Mode.MELEE) {
            int before = eatTicks;
            startEating();
            if (before == 0 && eatTicks > 0) {
                say(LOW[random.nextInt(LOW.length)], 60000L);
            }
        }
        if (eatTicks > 0) {
            retreat(hp < fleeHp);
            return true;
        }
        if (mode == Mode.MELEE && entity.getEquipment().getItemInMainHand().getType() != sword.getType()) {
            hold(sword);
        }
        if (mode == Mode.BOW) {
            bowTick(dist);
            return true;
        }
        if (mode == Mode.XBOW) {
            xbowTick(dist);
            return true;
        }
        if (pendTicks > 0) {
            runPending();
            return true;
        }
        pickRanged(dist);
        if (mode != Mode.MELEE) return true;

        face(target.getLocation().add(0, 1.0, 0), 35f);
        placements(dist, hp);
        fight(dist);
        return true;
    }

    private Vector flatTo(Location from, Location to) {
        return new Vector(to.getX() - from.getX(), 0, to.getZ() - from.getZ());
    }

    private void retreat(boolean flee) {
        Location me = entity.getLocation();
        Vector away = flatTo(target.getLocation(), me);
        if (away.lengthSquared() < 1e-4) away = new Vector(random.nextDouble() - 0.5, 0, random.nextDouble() - 0.5);
        away.normalize();
        if (--strafeTimer <= 0) {
            strafeDir = random.nextBoolean() ? 1 : -1;
            strafeTimer = 12 + random.nextInt(20);
        }
        Vector side = new Vector(-away.getZ(), 0, away.getX());
        Vector dir = away.clone().add(side.multiply(0.35 * strafeDir));
        if (wallAhead(dir)) {
            Vector s2 = new Vector(-away.getZ(), 0, away.getX()).multiply(strafeDir);
            dir = s2;
        }
        if (flee) {
            lookAlong(dir.clone().setY(0));
            walk(dir, 0.31, true);
        } else {
            face(target.getLocation().add(0, 1.0, 0), 40f);
            walk(dir, 0.23, false);
        }
    }

    private void pickRanged(double dist) {
        if (eatTicks > 0 || !entity.isOnGround()) return;
        if (rangedCd <= 0 && dist >= 10.0 && random.nextInt(50) == 0 && entity.hasLineOfSight(target)) {
            mode = Mode.BOW;
            shots = 3;
            shotCd = 14;
            modeAge = 0;
            hold(bow);
            return;
        }
        if (xbowCd <= 0 && dist >= 8.0 && dist <= 40.0 && random.nextInt(50) == 0
                && entity.hasLineOfSight(target) && mgr.xbowReady()) {
            mode = Mode.XBOW;
            shotCd = 30;
            modeAge = 0;
            mgr.markXbow();
            hold(crossbow);
        }
    }

    private void endRanged() {
        if (mode == Mode.BOW) rangedCd = 200 + random.nextInt(200);
        if (mode == Mode.XBOW) xbowCd = 300 + random.nextInt(300);
        mode = Mode.MELEE;
        shots = 0;
        hold(sword);
    }

    private void bowTick(double dist) {
        modeAge++;
        face(target.getEyeLocation(), 45f);
        if (dist < 5.0 || modeAge > 140 || !target.isValid()) {
            endRanged();
            return;
        }
        Vector side = new Vector(-(target.getLocation().getZ() - entity.getLocation().getZ()), 0,
                target.getLocation().getX() - entity.getLocation().getX());
        if (--strafeTimer <= 0) {
            strafeDir = random.nextBoolean() ? 1 : -1;
            strafeTimer = 15 + random.nextInt(20);
        }
        walk(side.multiply(strafeDir), 0.1, false);
        if (--shotCd <= 0) {
            fire(false);
            shots--;
            shotCd = 14;
            if (shots <= 0) endRanged();
        }
    }

    private void xbowTick(double dist) {
        modeAge++;
        face(target.getEyeLocation(), 45f);
        holdStill();
        if (modeAge > 100 || dist < 4.0) {
            endRanged();
            return;
        }
        if (--shotCd <= 0) {
            fire(true);
            endRanged();
        }
    }

    private void fire(boolean slowFall) {
        Location eye = entity.getEyeLocation();
        Location tl = target.getEyeLocation();
        double speed = 3.0;
        double d = eye.distance(tl);
        double t = d / speed;
        Vector tv = target.getVelocity();
        Vector aim = tl.toVector().add(new Vector(tv.getX(), 0, tv.getZ()).multiply(t * 0.8)).subtract(eye.toVector());
        aim.setY(aim.getY() + 0.5 * 0.05 * t * t);
        if (aim.lengthSquared() < 1e-4) return;
        Arrow a = entity.launchProjectile(Arrow.class, aim.normalize().multiply(speed));
        a.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        a.setCritical(true);
        a.addCustomEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 600, 0), true);
        if (!slowFall) {
            a.setDamage(5.0);
            a.setKnockbackStrength(2);
            a.setFireTicks(200);
        }
        entity.swingMainHand();
        entity.getWorld().playSound(entity.getLocation(), "entity.arrow.shoot", SoundCategory.HOSTILE, 1f, 1f);
    }

    private void fight(double dist) {
        Location pos = entity.getLocation();
        Location tl = target.getLocation();
        Vector fwd = flatTo(pos, tl);
        if (fwd.lengthSquared() < 1e-4) return;
        fwd.normalize();
        double reach = reach();
        if (styleCd <= 0) {
            critStyle = random.nextBoolean();
            styleCd = 50 + random.nextInt(80);
        }
        if (attackCd > 0) attackCd--;

        if (tapTicks > 0) {
            walk(fwd.clone().multiply(-1.0), 0.2, false);
            return;
        }
        boolean los = entity.hasLineOfSight(target);
        if (dist > reach - 0.2) {
            Vector dir = fwd.clone();
            if (!los) {
                dir = heading(fwd);
            } else if (dist > 5.0) {
                double k = Math.min(1.0, (dist - 4.0) / 10.0);
                double ang = (idx - 1.5) * 18.0 * k;
                dir = fwd.clone().rotateAroundY(Math.toRadians(ang));
            }
            for (PalaceBot o : mgr.group()) {
                if (o == this || !o.isAlive()) continue;
                Location ol = o.entity.getLocation();
                if (ol.getWorld() == pos.getWorld() && ol.distanceSquared(pos) < 2.6) {
                    dir.add(flatTo(ol, pos).multiply(0.5));
                }
            }
            walk(dir, speed(), dist > 3.2);
        } else {
            if (--strafeTimer <= 0) {
                strafeDir = random.nextInt(3) - 1;
                strafeTimer = 14 + random.nextInt(24);
            }
            Vector side = new Vector(-fwd.getZ(), 0, fwd.getX());
            Vector m = side.multiply(0.12 * strafeDir);
            if (dist < 1.3) m.add(fwd.clone().multiply(-0.15));
            walk(m, 0.12, false);
        }
        if (dist > reach || !los) {
            critWait = 0;
            return;
        }
        if (attackCd > 0) return;
        if (critStyle) {
            boolean falling = !entity.isOnGround() && entity.getVelocity().getY() < -0.08;
            if (falling || critWait >= 20) {
                hit(falling);
            } else {
                critWait++;
                if (entity.isOnGround()) {
                    Vector j = entity.getVelocity();
                    j.setY(0.42);
                    entity.setVelocity(j);
                }
            }
        } else {
            hit(false);
            tapTicks = 3 + random.nextInt(2);
        }
    }

    private void hit(boolean crit) {
        critWait = 0;
        attackCd = 12 + random.nextInt(4);
        entity.swingMainHand();
        if (random.nextInt(100) < 8) return;
        double dmg = crit ? meleeDamage * 1.5 : meleeDamage;
        boolean wasBlocking = target.isBlocking();
        double hpBefore = target.getHealth() + target.getAbsorptionAmount();
        Vector prev = target.getVelocity();
        target.damage(dmg, entity);
        boolean blocked = wasBlocking && target.getHealth() + target.getAbsorptionAmount() >= hpBefore;
        if (blocked) {
            target.setVelocity(prev);
            return;
        }
        if (crit) {
            target.getWorld().spawnParticle(Particle.CRIT, target.getLocation().add(0, 1.0, 0), 12, 0.3, 0.4, 0.3, 0.1);
        }
        Vector kb = target.getLocation().toVector().subtract(entity.getLocation().toVector()).setY(0);
        if (kb.lengthSquared() > 1e-4) {
            kb.normalize().multiply(crit ? 0.2 : 0.45).setY(0.1);
            target.setVelocity(target.getVelocity().add(kb));
        }
    }

    // ---------- сбор перед боем и зелье ----------

    boolean engaged() {
        return isAlive() && target != null;
    }

    private void gather() {
        PalaceBot lead = mgr.leader();
        if (lead == null || lead == this) {
            holdStill();
            face(target.getLocation().add(0, 1.0, 0), 35f);
            mgr.gatherTick();
            if (mgr.gathered(this) || mgr.gatherTicks() > 160) throwBuff();
            return;
        }
        Location me = entity.getLocation();
        Vector d = flatTo(me, lead.entity.getLocation());
        if (d.lengthSquared() > 6.25) {
            walk(d, 0.31, true);
        } else {
            holdStill();
            face(target.getLocation().add(0, 1.0, 0), 35f);
        }
    }

    private void throwBuff() {
        mgr.buffed = true;
        Location at = entity.getLocation();
        ItemStack pot = new ItemStack(Material.SPLASH_POTION);
        pot.editMeta(PotionMeta.class, m -> {
            m.addCustomEffect(new PotionEffect(PotionEffectType.SPEED, 1800, 1), true);
            m.addCustomEffect(new PotionEffect(PotionEffectType.RESISTANCE, 1800, 0), true);
            m.addCustomEffect(new PotionEffect(PotionEffectType.REGENERATION, 300, 0), true);
        });
        try {
            at.getWorld().spawn(at.clone().add(0, 1.5, 0), ThrownPotion.class, tp -> {
                tp.setItem(pot);
                tp.setShooter(entity);
                tp.setVelocity(new Vector(0, -0.4, 0));
            });
        } catch (Throwable ignored) {
        }
        entity.swingMainHand();
        mgr.buffAll(at);
        String n = target.getName();
        say(random.nextBoolean() ? "Go " + n + " Go " + n + "   Go " + n + " Go" : "Убейте его!", 90000L);
    }

    // ---------- блоки и паутина: бот ставит их сам, когда игрок рядом ----------

    private void queuePlace(Block b, Material m, int life) {
        Location c = b.getLocation().add(0.5, 0.5, 0.5);
        if (entity.getEyeLocation().distanceSquared(c) > 4.5 * 4.5) return;
        if (pend.isEmpty() && !entity.hasLineOfSight(c)) return;
        pend.add(new Pend(b, m, life));
        pendTicks = 5;
    }

    private void runPending() {
        if (pend.isEmpty()) {
            pendTicks = 0;
            return;
        }
        holdStill();
        face(pend.get(0).block().getLocation().add(0.5, 0.5, 0.5), 70f);
        if (--pendTicks > 0) return;
        for (Pend p : pend) tryPlace(p.block(), p.mat(), p.life());
        pend.clear();
    }

    private void placements(double dist, double hp) {
        if (dist > 6.0 || pendTicks > 0) return;
        if (mudCd <= 0 && random.nextInt(25) == 0) {
            mud(hp <= 14.0 || dist < 4.0);
            mudCd = 140 + random.nextInt(200);
        }
        if (webCd <= 0 && random.nextInt(25) == 0) {
            web();
            webCd = 240 + random.nextInt(300);
        }
    }

    private boolean tryPlace(Block b, Material m, int life) {
        if (target == null || !b.getType().isAir() || !Palace.arena(b.getLocation())) return false;
        Location c = b.getLocation().add(0.5, 0.5, 0.5);
        if (entity.getEyeLocation().distanceSquared(c) > 5.0 * 5.0) return false;
        BoundingBox bb = BoundingBox.of(b);
        if (bb.overlaps(target.getBoundingBox()) || bb.overlaps(entity.getBoundingBox())) return false;
        b.setType(m, false);
        temps.add(new Temp(b, m, age + life));
        entity.swingMainHand();
        String snd = m == Material.COBWEB ? "block.cobweb.place" : "block.mud.place";
        b.getWorld().playSound(b.getLocation(), snd, SoundCategory.BLOCKS, 1f, 1f);
        return true;
    }

    private void mud(boolean defend) {
        if (target == null) return;
        Location me = entity.getLocation();
        Vector fwd = flatTo(me, target.getLocation());
        if (fwd.lengthSquared() < 1e-4) return;
        fwd.normalize();
        if (defend) {
            Block b = me.clone().add(fwd.clone().multiply(1.3)).getBlock();
            queuePlace(b, Material.MUD, 160 + random.nextInt(120));
            queuePlace(b.getRelative(BlockFace.UP), Material.MUD, 160 + random.nextInt(120));
        } else {
            Vector side = new Vector(-fwd.getZ(), 0, fwd.getX()).multiply(random.nextBoolean() ? 1.2 : -1.2);
            queuePlace(target.getLocation().add(side).getBlock(), Material.MUD, 160 + random.nextInt(120));
        }
    }

    private void web() {
        if (target == null) return;
        double ang = random.nextDouble() * Math.PI * 2;
        double d = 1.0 + random.nextDouble();
        Location at = target.getLocation().add(Math.cos(ang) * d, 0, Math.sin(ang) * d);
        queuePlace(at.getBlock(), Material.COBWEB, 200 + random.nextInt(100));
    }

    private void expireTemps() {
        Iterator<Temp> it = temps.iterator();
        while (it.hasNext()) {
            Temp t = it.next();
            if (age >= t.expire()) {
                if (t.block().getType() == t.expect()) t.block().setType(Material.AIR, false);
                it.remove();
            }
        }
    }

    private void say(String msg, long ownGapMs) {
        if (!mgr.mayTalk(name(), ownGapMs)) return;
        Component c = Component.text("<" + name() + "> " + msg);
        Location me = entity.getLocation();
        World w = me.getWorld();
        for (Player p : w.getPlayers()) {
            if (p.getLocation().distanceSquared(me) <= 300.0 * 300.0) p.sendMessage(c);
        }
    }
}
