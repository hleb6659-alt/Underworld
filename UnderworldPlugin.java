import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class UnderworldPlugin extends JavaPlugin implements TabExecutor {

    World world;
    UWGenerator gen;
    long seed;
    double enterY;
    Boss boss;
    Boss.FieldLock field;
    Wifies wifies;
    Ambience ambience;
    Achievements ach;
    Mobs mobs;
    Encounters encounters;
    Guards guards;
    Fall fall;
    PalaceBots palace;
    Ench ench;
    NamespacedKey palaceKey;
    long palaceEpoch;
    long lastPalaceRefresh;
    private List<String> palaceDead = new ArrayList<>();
    private boolean palaceLocked;
    boolean bossKilled;
    boolean lockedFlag;
    long lastRefresh;
    long refreshEpoch;
    NamespacedKey refillKey;
    private File dataFile;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        seed = getConfig().getLong("seed", 7351829L);
        enterY = getConfig().getDouble("enter-y", -64.0);
        Loot.load(getConfig(), this);
        Guards.key = new NamespacedKey(this, "dungeon");
        refillKey = new NamespacedKey(this, "refill");
        palaceKey = new NamespacedKey(this, "palace_epoch");
        Palace.configure(getConfig().getInt("palace.cages", 70));
        loadData();
        if (lastRefresh == 0L) {
            lastRefresh = System.currentTimeMillis();
            saveData();
        }
        if (lastPalaceRefresh == 0L) {
            lastPalaceRefresh = System.currentTimeMillis();
            saveData();
        }

        gen = new UWGenerator(seed);
        String name = getConfig().getString("world-name", "underworld");
        WorldCreator wc = new WorldCreator(name)
                .environment(World.Environment.NETHER)
                .generator(gen)
                .biomeProvider(new UWGenerator.Biomes())
                .seed(seed);
        world = Bukkit.createWorld(wc);
        if (world == null) {
            getLogger().severe("Could not create the Underworld world");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        world.setDifficulty(Difficulty.HARD);
        world.getWorldBorder().setSize(getConfig().getDouble("border-size", 150000.0));
        int sx = (int) Tower.FIELD_R + 15;
        world.setSpawnLocation(sx, gen.surfaceY(sx, 0) + 1, 0);

        ach = new Achievements(this);
        ambience = new Ambience(this);
        boss = new Boss(this);
        field = new Boss.FieldLock(this);
        wifies = new Wifies(this);
        wifies.reload();
        mobs = new Mobs(this);
        mobs.reload();
        encounters = new Encounters(this);
        guards = new Guards(this);
        fall = new Fall(this);
        palace = new PalaceBots(this);
        palace.reload();
        palace.restore(palaceDead, palaceLocked);
        ench = new Ench(this);
        getServer().getPluginManager().registerEvents(ench, this);
        getServer().getScheduler().runTaskTimer(this, ench, 40L, 10L);
        getServer().getScheduler().runTaskTimer(this, palace, 100L, 20L);
        Events events = new Events(this);
        getServer().getPluginManager().registerEvents(events, this);
        getServer().getScheduler().runTaskTimer(this, () -> events.tickModes(), 20L, 2L);
        getServer().getScheduler().runTaskTimer(this, boss, 40L, 1L);
        getServer().getScheduler().runTaskTimer(this, wifies, 60L, 1L);
        getServer().getScheduler().runTaskTimer(this, ambience, 100L, 20L);
        getServer().getScheduler().runTaskTimer(this, mobs, 40L, 1L);
        getServer().getScheduler().runTaskTimer(this, encounters, 200L, 20L);
        getServer().getScheduler().runTaskTimer(this, guards, 100L, 20L);
        getServer().getScheduler().runTaskTimer(this, fall, 40L, 1L);
        getServer().getScheduler().runTaskTimer(this, () -> checkRefresh(), 600L, 600L);
        getServer().getScheduler().runTaskTimer(this, field, 40L, 20L);
        field.cleanupOnStart();

        PluginCommand pc = getCommand("underworld");
        if (pc != null) {
            pc.setExecutor(this);
            pc.setTabCompleter(this);
        }
        PluginCommand ac = getCommand("uwach");
        if (ac != null) ac.setExecutor(this);
    }

    @Override
    public void onDisable() {
        if (boss != null) boss.removeBot();
        if (palace != null) palace.shutdown();
        if (wifies != null) wifies.dispose();
        if (encounters != null) encounters.clear();
        if (guards != null) guards.clear();
        if (mobs != null) mobs.clearAll();
    }

    private void loadData() {
        dataFile = new File(getDataFolder(), "data.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(dataFile);
        bossKilled = y.getBoolean("boss-killed", false);
        lockedFlag = y.getBoolean("locked", false);
        lastRefresh = y.getLong("last-refresh", 0L);
        refreshEpoch = y.getLong("refresh-epoch", 0L);
        palaceEpoch = y.getLong("palace-epoch", 0L);
        lastPalaceRefresh = y.getLong("palace-last-refresh", 0L);
        palaceDead = new ArrayList<>(y.getStringList("palace-dead"));
        palaceLocked = y.getBoolean("palace-locked", false);
    }

    void saveData() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("boss-killed", bossKilled);
        y.set("locked", lockedFlag);
        y.set("last-refresh", lastRefresh);
        y.set("refresh-epoch", refreshEpoch);
        y.set("palace-epoch", palaceEpoch);
        y.set("palace-last-refresh", lastPalaceRefresh);
        y.set("palace-dead", palace != null ? palace.deadList() : palaceDead);
        y.set("palace-locked", palace != null ? palace.locked : palaceLocked);
        try {
            y.save(dataFile);
        } catch (IOException ex) {
            getLogger().warning("Could not save data.yml: " + ex.getMessage());
        }
    }

    private void checkRefresh() {
        long ms = (long) (getConfig().getDouble("tower-refresh-hours", 3.0) * 3600000L);
        if (ms > 0L && System.currentTimeMillis() - lastRefresh >= ms) refreshTower();
        long pms = (long) (getConfig().getDouble("palace.refresh-hours", 5.0) * 3600000L);
        if (pms > 0L && getConfig().getBoolean("palace.enabled", true)
                && System.currentTimeMillis() - lastPalaceRefresh >= pms) refreshPalace();
    }

    void refreshPalace() {
        palaceEpoch++;
        lastPalaceRefresh = System.currentTimeMillis();
        palace.reset();
        saveData();
        Palace.restoreAll(world, palaceKey, palaceEpoch, this);
        Bukkit.broadcast(Component.text("Дворец Underworld полностью восстановлен вместе с ботами. Координаты: "
                + Palace.CX + " ~ " + Palace.CZ + " (вход с севера: " + Palace.CX + " ~ " + (Palace.BZ + 36) + ")",
                NamedTextColor.DARK_AQUA));
    }

    void refreshTower() {
        refreshEpoch++;
        lastRefresh = System.currentTimeMillis();
        bossKilled = false;
        saveData();
        field.unlock();
        boss.removeBot();
        Tower.restoreAll(world, refillKey, refreshEpoch, this);
        for (Player p : world.getPlayers()) {
            p.sendMessage(Component.text("Башня полностью восстановлена: блоки, сундуки и страж на месте.", NamedTextColor.DARK_AQUA));
        }
    }

    Location entry(double x, double z) {
        double b = getConfig().getDouble("border-size", 150000.0) / 2 - 20;
        x = Math.max(-b, Math.min(b, x));
        z = Math.max(-b, Math.min(b, z));
        double lim = Tower.FIELD_R + 12;
        double d = Math.hypot(x, z);
        if (d < lim) {
            if (d < 1) {
                x = lim + 3;
                z = 0;
            } else {
                x = x / d * (lim + 3);
                z = z / d * (lim + 3);
            }
        }
        int bx = (int) Math.floor(x);
        int bz = (int) Math.floor(z);
        for (int i = 0; i < 8 && (gen.nearAbyss(bx, bz, 45) || gen.lowered(bx, bz) > 6); i++) {
            bx += 90;
        }
        return new Location(world, bx + 0.5, gen.surfaceY(bx, bz) + 1, bz + 0.5);
    }

    Location fallEntry(double x, double z) {
        Location base = entry(x, z);
        return new Location(world, base.getX(), getConfig().getDouble("fall.start-y", 244.0), base.getZ());
    }

    void leaveByAbyss(Player p, double x, double z) {
        String name = getConfig().getString("overworld-name", "");
        World ow = name.isEmpty() ? null : Bukkit.getWorld(name);
        if (ow == null) {
            for (World w : Bukkit.getWorlds()) {
                if (w.getEnvironment() == World.Environment.NORMAL) {
                    ow = w;
                    break;
                }
            }
        }
        if (ow == null) return;
        int bx = (int) Math.floor(x);
        int bz = (int) Math.floor(z);
        Location to = new Location(ow, bx + 0.5, ow.getHighestBlockYAt(bx, bz) + 1, bz + 0.5);
        if (!ow.getWorldBorder().isInside(to)) to = ow.getSpawnLocation();
        p.teleport(to);
        p.setFallDistance(0f);
        fall.stop(p);
        ach.give(p, "abyss");
        p.sendMessage(Component.text("Ты вырвался из Underworld.", NamedTextColor.DARK_AQUA));
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (c.getName().equalsIgnoreCase("uwach")) {
            if (s instanceof Player p) ach.show(p);
            else s.sendMessage("Только для игроков.");
            return true;
        }
        if (!s.hasPermission("underworld.admin")) {
            s.sendMessage("Нет прав.");
            return true;
        }
        if (a.length == 0) {
            s.sendMessage("/underworld <tp|tower|exit|totem|refresh|boss|wifies|band|rare|abyss|mega|palace|palacerefresh|books|reload>");
            return true;
        }
        switch (a[0].toLowerCase()) {
            case "tp":
                if (s instanceof Player p) p.teleport(world.getSpawnLocation());
                break;
            case "tower":
                if (s instanceof Player p) p.teleport(new Location(world, 0.5, Tower.GY + 1, 44.5));
                break;
            case "exit":
                if (s instanceof Player p) p.teleport(Bukkit.getWorlds().get(0).getSpawnLocation());
                break;
            case "totem": {
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : (s instanceof Player p ? p : null);
                if (t == null) {
                    s.sendMessage("Игрок не найден.");
                } else {
                    t.getInventory().addItem(Loot.totem());
                    s.sendMessage("Тотем выдан: " + t.getName());
                }
                break;
            }
            case "refresh":
            case "refill":
                refreshTower();
                s.sendMessage("Башня обновлена.");
                break;
            case "boss":
                boss.forceSpawn();
                s.sendMessage("Бот создан.");
                break;
            case "wifies":
                if (s instanceof Player p && p.getWorld().equals(world)) {
                    s.sendMessage(wifies.force(p) ? "wifies создан." : "Не нашёл подходящее место.");
                } else {
                    s.sendMessage("Только для игрока в Underworld.");
                }
                break;
            case "band":
                if (s instanceof Player p && p.getWorld().equals(world)) {
                    s.sendMessage(encounters.forceBand(p) ? "Толпа создана." : "Не нашёл подходящее место.");
                } else {
                    s.sendMessage("Только для игрока в Underworld.");
                }
                break;
            case "rare":
                if (s instanceof Player p && p.getWorld().equals(world)) {
                    s.sendMessage(encounters.forceRare(p) ? "Враждебный бот создан." : "Не нашёл подходящее место.");
                } else {
                    s.sendMessage("Только для игрока в Underworld.");
                }
                break;
            case "abyss":
                if (s instanceof Player p && p.getWorld().equals(world)) {
                    double[] ab = gen.nearestAbyss(p.getLocation().getBlockX(), p.getLocation().getBlockZ());
                    if (ab == null) {
                        s.sendMessage("Бездна рядом не найдена.");
                    } else {
                        int bx = (int) ab[0] + 38;
                        int bz = (int) ab[1];
                        p.teleport(new Location(world, bx + 0.5, gen.surfaceY(bx, bz) + 1, bz + 0.5));
                        s.sendMessage("Воронка бездны в центре: " + (int) ab[0] + " " + (int) ab[1]);
                    }
                } else {
                    s.sendMessage("Только для игрока в Underworld.");
                }
                break;
            case "mega":
                if (s instanceof Player p && p.getWorld().equals(world) && a.length > 1) {
                    Mega.Kind kind = null;
                    for (Mega.Kind k : Mega.Kind.values()) {
                        if (k.name().equalsIgnoreCase(a[1])) kind = k;
                    }
                    if (kind == null) {
                        s.sendMessage("/underworld mega <bunker|mansion|fortress>");
                    } else {
                        Mega.Placed pl2 = Mega.nearest(gen, seed, kind, p.getLocation().getBlockX(), p.getLocation().getBlockZ());
                        if (pl2 == null) s.sendMessage("Рядом не найдено.");
                        else {
                            p.teleport(Mega.front(world, pl2));
                            s.sendMessage("Постройка: " + (pl2.bx + kind.sx / 2) + " " + (pl2.bz + kind.sz / 2));
                        }
                    }
                } else {
                    s.sendMessage("/underworld mega <bunker|mansion|fortress> (в Underworld)");
                }
                break;
            case "books": {
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : (s instanceof Player p ? p : null);
                if (t == null) {
                    s.sendMessage("Игрок не найден.");
                } else {
                    Ench.giveAll(t);
                    s.sendMessage("Книги зачарований выданы: " + t.getName());
                }
                break;
            }
            case "palace":
                if (s instanceof Player p) p.teleport(Palace.entrance(world));
                break;
            case "palacerefresh":
                refreshPalace();
                s.sendMessage("Дворец обновлён.");
                break;
            case "reload":
                reloadConfig();
                Loot.load(getConfig(), this);
                palace.reload();
                boss.reloadType();
                wifies.reload();
                mobs.reload();
                s.sendMessage("Конфиг перезагружен.");
                break;
            default:
                s.sendMessage("/underworld <tp|tower|exit|totem|refresh|boss|wifies|band|rare|abyss|mega|palace|palacerefresh|books|reload>");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            for (String o : new String[]{"tp", "tower", "exit", "totem", "refresh", "boss", "wifies", "band", "rare", "abyss", "mega", "palace", "palacerefresh", "books", "reload"}) {
                if (o.startsWith(a[0].toLowerCase())) out.add(o);
            }
        }
        return out;
    }
}
