import com.destroystokyo.paper.profile.ProfileProperty;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Bots {

    private final UnderworldPlugin plugin;
    private final NamespacedKey markKey;
    private final Map<String, ResolvableProfile> skins = new ConcurrentHashMap<>();
    private final File skinFile;
    private final YamlConfiguration skinCache;

    Bots(UnderworldPlugin plugin) {
        this.plugin = plugin;
        this.markKey = new NamespacedKey(plugin, "uw_bot_mark");
        this.skinFile = new File(plugin.getDataFolder(), "skins.yml");
        this.skinCache = YamlConfiguration.loadConfiguration(skinFile);
    }

    void loadSkin(String name) {
        String key = name.toLowerCase();
        String manual = plugin.getConfig().getString("boss.skin-value", "");
        if (!manual.isEmpty()) {
            applySkin(name, manual, plugin.getConfig().getString("boss.skin-signature", ""), null);
            return;
        }
        String cached = skinCache.getString("skins." + key + ".value", "");
        if (!cached.isEmpty()) {
            applySkin(name, cached, skinCache.getString("skins." + key + ".signature", ""),
                    skinCache.getString("skins." + key + ".id", ""));
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                String[] r = fetchMojang(name);
                Bukkit.getScheduler().runTask(plugin, () -> {
                    skinCache.set("skins." + key + ".id", r[0]);
                    skinCache.set("skins." + key + ".value", r[1]);
                    skinCache.set("skins." + key + ".signature", r[2]);
                    try {
                        skinCache.save(skinFile);
                    } catch (IOException ex) {
                        plugin.getLogger().warning("Could not save skins.yml: " + ex);
                    }
                    applySkin(name, r[1], r[2], r[0]);
                });
            } catch (Exception ex) {
                plugin.getLogger().warning("Skin " + name + ": Mojang lookup failed (" + ex + ")");
                Bukkit.getScheduler().runTask(plugin, () -> loadSkinViaBukkit(name));
            }
        });
    }

    private String[] fetchMojang(String name) throws Exception {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
        String r1 = client.send(HttpRequest.newBuilder(URI.create(
                "https://api.mojang.com/users/profiles/minecraft/" + URLEncoder.encode(name, StandardCharsets.UTF_8)))
                .timeout(Duration.ofSeconds(8)).GET().build(), HttpResponse.BodyHandlers.ofString()).body();
        Matcher m = Pattern.compile("\"id\"\\s*:\\s*\"([0-9a-fA-F]{32})\"").matcher(r1);
        if (!m.find()) {
            throw new IllegalStateException("name not found");
        }
        String id = m.group(1);
        String r2 = client.send(HttpRequest.newBuilder(URI.create(
                "https://sessionserver.mojang.com/session/minecraft/profile/" + id + "?unsigned=false"))
                .timeout(Duration.ofSeconds(8)).GET().build(), HttpResponse.BodyHandlers.ofString()).body();
        Matcher v = Pattern.compile("\"value\"\\s*:\\s*\"([^\"]+)\"").matcher(r2);
        Matcher sg = Pattern.compile("\"signature\"\\s*:\\s*\"([^\"]+)\"").matcher(r2);
        if (!v.find()) {
            throw new IllegalStateException("no textures");
        }
        return new String[]{id, v.group(1), sg.find() ? sg.group(1) : ""};
    }

    private void applySkin(String name, String value, String signature, String id) {
        UUID uuid;
        if (id != null && id.length() == 32) {
            uuid = UUID.fromString(id.replaceFirst(
                    "(\\p{XDigit}{8})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}+)", "$1-$2-$3-$4-$5"));
        } else {
            uuid = UUID.nameUUIDFromBytes(("underworld:" + name).getBytes(StandardCharsets.UTF_8));
        }
        var builder = ResolvableProfile.resolvableProfile();
        builder.uuid(uuid);
        builder.name(name);
        builder.addProperty(new ProfileProperty("textures", value,
                signature == null || signature.isEmpty() ? null : signature));
        skins.put(name.toLowerCase(), builder.build());
    }

    private void loadSkinViaBukkit(String name) {
        Bukkit.createProfile(name).update().thenAccept(p -> {
            var builder = ResolvableProfile.resolvableProfile();
            if (p.getId() != null) {
                builder.uuid(p.getId());
            }
            if (p.getName() != null) {
                builder.name(p.getName());
            }
            for (ProfileProperty prop : p.getProperties()) {
                builder.addProperty(prop);
            }
            skins.put(name.toLowerCase(), builder.build());
        }).exceptionally(ex -> {
            plugin.getLogger().warning("Could not load skin " + name + ": " + ex);
            return null;
        });
    }

    ResolvableProfile skin(String name) {
        return skins.get(name.toLowerCase());
    }

    void mark(Entity e) {
        e.getPersistentDataContainer().set(markKey, PersistentDataType.BYTE, (byte) 1);
    }

    void markVictim(Player p, PvpBot bot) {
    }
}
