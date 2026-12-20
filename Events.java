import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class Events implements Listener {

    private final UnderworldPlugin pl;
    private final NamespacedKey procKey;
    private final NamespacedKey prevKey;
    private final Map<UUID, Boolean> lethalOurs = new HashMap<>();
    private final Set<UUID> moving = new HashSet<>();
    private final Set<UUID> switched = new HashSet<>();

    Events(UnderworldPlugin pl) {
        this.pl = pl;
        this.procKey = new NamespacedKey(pl, "processed");
        this.prevKey = new NamespacedKey(pl, "prevmode");
    }

    private boolean in(World w) {
        return w != null && pl.world != null && w.equals(pl.world);
    }

    private boolean bypass(Player p) {
        return p.hasPermission("underworld.bypass") || Loot.isTotem(p.getInventory().getItemInOffHand());
    }

    void tickModes() {
        World w = pl.world;
        if (w == null) return;
        for (Player p : w.getPlayers()) {
            if (p.hasPermission("underworld.bypass")) continue;
            GameMode gm = p.getGameMode();
            boolean totem = Loot.isTotem(p.getInventory().getItemInOffHand());
            boolean tool = Ench.isUnderground(p.getInventory().getItemInMainHand());
            if (totem || Loot.isTotem(p.getInventory().getItemInMainHand())) pl.ach.give(p, "totem");
            if ((totem || tool) && gm == GameMode.ADVENTURE) {
                p.setGameMode(GameMode.SURVIVAL);
                switched.add(p.getUniqueId());
            } else if (!totem && !tool && switched.contains(p.getUniqueId())) {
                switched.remove(p.getUniqueId());
                if (gm == GameMode.SURVIVAL) p.setGameMode(GameMode.ADVENTURE);
            }
        }
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent e) {
        if (!in(e.getWorld())) return;
        Chunk c = e.getChunk();
        PersistentDataContainer pdc = c.getPersistentDataContainer();
        long epoch = pl.refreshEpoch;
        if (!pdc.has(procKey, PersistentDataType.BYTE)) {
            pdc.set(procKey, PersistentDataType.BYTE, (byte) 1);
            Tower.process(c, false);
            Mega.process(c, pl.gen, pl.seed);
            Dungeons.process(c, pl.gen, pl.seed, pl.getConfig().getDouble("dungeons.chance-per-chunk", 0.015),
                    pl.getConfig().getDouble("dungeons.guard-chance", 0.5));
            pdc.set(pl.refillKey, PersistentDataType.LONG, epoch);
        } else {
            Long cur = pdc.get(pl.refillKey, PersistentDataType.LONG);
            if (cur == null || cur.longValue() != epoch) {
                if (Tower.process(c, true)) pdc.set(pl.refillKey, PersistentDataType.LONG, epoch);
            }
        }
        if (pl.getConfig().getBoolean("palace.enabled", true) && Palace.relevant(c)) {
            Long pe = pdc.get(pl.palaceKey, PersistentDataType.LONG);
            if (pe == null || pe.longValue() != pl.palaceEpoch) {
                Palace.process(c);
                pdc.set(pl.palaceKey, PersistentDataType.LONG, pl.palaceEpoch);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Location to = e.getTo();
        if (to == null || pl.world == null) return;
        World w = to.getWorld();
        if (w == null) return;
        Player p = e.getPlayer();
        final double x = to.getX();
        final double z = to.getZ();
        if (in(w)) {
            if (to.getY() < 3.0 && moving.add(p.getUniqueId())) {
                Bukkit.getScheduler().runTask(pl, () -> {
                    moving.remove(p.getUniqueId());
                    if (p.isOnline() && in(p.getWorld())) pl.leaveByAbyss(p, x, z);
                });
            }
            return;
        }
        if (to.getY() >= pl.enterY || w.getEnvironment() != World.Environment.NORMAL) return;
        if (!moving.add(p.getUniqueId())) return;
        Bukkit.getScheduler().runTask(pl, () -> {
            moving.remove(p.getUniqueId());
            if (p.isOnline() && !in(p.getWorld())) {
                p.teleport(pl.fallEntry(x, z));
                p.setFallDistance(0f);
                pl.fall.start(p);
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFall(EntityDamageEvent e) {
        if (e.getCause() != EntityDamageEvent.DamageCause.FALL || !(e.getEntity() instanceof Player p)) return;
        if (!pl.fall.falling(p)) return;
        e.setCancelled(true);
        pl.fall.stop(p);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (in(p.getWorld())) enter(p);
        else if (in(e.getFrom())) leave(p);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (in(e.getPlayer().getWorld())) enter(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        lethalOurs.remove(e.getPlayer().getUniqueId());
        moving.remove(e.getPlayer().getUniqueId());
        switched.remove(e.getPlayer().getUniqueId());
    }

    private void enter(Player p) {
        pl.ach.give(p, "enter");
        if (bypass(p)) return;
        GameMode gm = p.getGameMode();
        if (gm != GameMode.ADVENTURE) {
            PersistentDataContainer pdc = p.getPersistentDataContainer();
            if (!pdc.has(prevKey, PersistentDataType.STRING)) pdc.set(prevKey, PersistentDataType.STRING, gm.name());
            p.setGameMode(GameMode.ADVENTURE);
        }
    }

    private void leave(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        String s = pdc.get(prevKey, PersistentDataType.STRING);
        boolean sw = switched.remove(p.getUniqueId());
        if (s == null) return;
        pdc.remove(prevKey);
        if (p.getGameMode() != GameMode.ADVENTURE && !sw) return;
        try {
            p.setGameMode(GameMode.valueOf(s));
        } catch (IllegalArgumentException ignored) {
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (!in(e.getBlock().getWorld())) return;
        if (Palace.gateClosed && Palace.isGateBlock(e.getBlock())) {
            e.setCancelled(true);
            return;
        }
        if (!bypass(e.getPlayer()) && !Ench.isUnderground(e.getPlayer().getInventory().getItemInMainHand())) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent e) {
        if (pl.palace != null) pl.palace.onPlayerDeath(e.getEntity());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (in(e.getBlock().getWorld()) && !bypass(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        if (in(e.getBlock().getWorld()) && !bypass(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (in(e.getBlock().getWorld()) && !bypass(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        if (in(e.getLocation().getWorld())) e.blockList().clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (in(e.getBlock().getWorld())) e.blockList().clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onChange(EntityChangeBlockEvent e) {
        if (in(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.PHYSICAL || e.getClickedBlock() == null) return;
        if (e.getClickedBlock().getType() == Material.FARMLAND && in(e.getClickedBlock().getWorld())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFade(BlockFadeEvent e) {
        if (in(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        if (in(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (in(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFlow(BlockFromToEvent e) {
        if (in(e.getBlock().getWorld())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent e) {
        if (!in(e.getLocation().getWorld())) return;
        if (pl.getConfig().getBoolean("natural-mobs", false)) return;
        CreatureSpawnEvent.SpawnReason r = e.getSpawnReason();
        if (r == CreatureSpawnEvent.SpawnReason.CUSTOM
                || r == CreatureSpawnEvent.SpawnReason.COMMAND
                || r == CreatureSpawnEvent.SpawnReason.SPAWNER_EGG) return;
        e.setCancelled(true);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        LivingEntity ent = e.getEntity();
        if (!pl.boss.owns(ent)) {
            pl.mobs.handleDeath(e);
            return;
        }
        e.getDrops().clear();
        e.setDroppedExp(0);
        Location at = ent.getLocation();
        Player killer = ent.getKiller();
        if (killer != null) pl.ach.give(killer, "oathbinder");
        for (Player p : ent.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(at) <= 40.0 * 40.0) pl.ach.give(p, "oathbinder");
        }
        pl.boss.died(at);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBotHit(EntityDamageByEntityEvent e) {
        if (pl.boss.owns(e.getEntity())) {
            pl.boss.bot.onAttacked(e);
            return;
        }
        PvpBot b = pl.mobs.find(e.getEntity());
        if (b != null) b.onAttacked(e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBotHurt(EntityDamageEvent e) {
        if (pl.boss.owns(e.getEntity())) {
            pl.boss.bot.markHurt();
            return;
        }
        PvpBot b = pl.mobs.find(e.getEntity());
        if (b != null) b.markHurt();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (p.getHealth() - e.getFinalDamage() > 0) return;
        PlayerInventory inv = p.getInventory();
        ItemStack main = inv.getItemInMainHand();
        ItemStack used = main.getType() == Material.TOTEM_OF_UNDYING ? main : inv.getItemInOffHand();
        lethalOurs.put(p.getUniqueId(), Loot.isTotem(used));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onResurrect(EntityResurrectEvent e) {
        if (pl.boss.owns(e.getEntity())) {
            pl.boss.bot.onTotemPop();
            return;
        }
        PvpBot mob = pl.mobs.find(e.getEntity());
        if (mob != null) {
            mob.onTotemPop();
            return;
        }
        if (!(e.getEntity() instanceof Player p)) return;
        Boolean ours = lethalOurs.remove(p.getUniqueId());
        if (ours == null || !ours) return;
        Bukkit.getScheduler().runTask(pl, () -> {
            p.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 600, 0));
            p.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, 600, 1));
        });
    }

    @EventHandler
    public void onOpen(InventoryOpenEvent e) {
        if (!(e.getPlayer() instanceof Player p) || !in(p.getWorld())) return;
        if (e.getInventory().getHolder() instanceof org.bukkit.block.Chest ch) {
            Location l = ch.getLocation();
            if (Math.hypot(l.getX(), l.getZ()) < Tower.COURT_R + 2) {
                if (!pl.bossKilled && !p.hasPermission("underworld.bypass")) {
                    e.setCancelled(true);
                    p.sendActionBar(Component.text("Сундуки башни откроются, когда " + pl.boss.name() + " будет повержен.", NamedTextColor.RED));
                    return;
                }
                pl.ach.give(p, "tower_chest");
            } else {
                pl.ach.give(p, "dungeon");
            }
        }
    }

    @EventHandler
    public void onRead(PlayerInteractEvent e) {
        Action a = e.getAction();
        if (a != Action.RIGHT_CLICK_AIR && a != Action.RIGHT_CLICK_BLOCK) return;
        int idx = Notes.index(e.getItem());
        if (idx >= 0) pl.ach.noteRead(e.getPlayer(), idx);
    }

    @EventHandler
    public void onHorn(PlayerInteractEvent e) {
        Action a = e.getAction();
        if (a != Action.RIGHT_CLICK_AIR && a != Action.RIGHT_CLICK_BLOCK) return;
        if (e.useItemInHand() == Event.Result.DENY) return;
        ItemStack item = e.getItem();
        final EquipmentSlot hand = e.getHand();
        if (hand == null || !Horn.is(item)) return;
        final Player p = e.getPlayer();
        if (a == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null
                && e.getClickedBlock().getType().isInteractable() && !p.isSneaking()) return;
        pl.mobs.scheduleSummon(p);
        Bukkit.getScheduler().runTaskLater(pl, () -> {
            ItemStack cur = p.getInventory().getItem(hand);
            if (Horn.is(cur)) {
                if (cur.getAmount() > 1) cur.setAmount(cur.getAmount() - 1);
                else p.getInventory().setItem(hand, null);
            }
            p.setCooldown(Material.GOAT_HORN, 0);
        }, 2L);
    }

    @EventHandler(ignoreCancelled = true)
    public void onVehicle(VehicleEnterEvent e) {
        if (pl.boss.owns(e.getEntered())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMount(EntityMountEvent e) {
        if (pl.boss.owns(e.getEntity())) e.setCancelled(true);
    }
}
