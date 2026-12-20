import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

final class Loot {

    record Entry(Material mat, int min, int max, double chance, String special) {
    }

    static List<Entry> dungeon = new ArrayList<>();
    static List<Entry> guarded = new ArrayList<>();
    static List<Entry> bunker = new ArrayList<>();
    static List<Entry> mansion = new ArrayList<>();
    static List<Entry> fortress = new ArrayList<>();
    static List<Entry> tower = new ArrayList<>();
    static NamespacedKey totemKey;
    static NamespacedKey noteKey;

    static void load(FileConfiguration cfg, UnderworldPlugin pl) {
        totemKey = new NamespacedKey(pl, "underworld_totem");
        noteKey = new NamespacedKey(pl, "underworld_note");
        Horn.key = new NamespacedKey(pl, "call_horn");
        dungeon = parse(cfg.getStringList("loot.dungeon"), pl);
        guarded = parse(cfg.getStringList("loot.guarded"), pl);
        tower = parse(cfg.getStringList("loot.tower"), pl);
        bunker = parse(cfg.getStringList("loot.bunker"), pl);
        mansion = parse(cfg.getStringList("loot.mansion"), pl);
        fortress = parse(cfg.getStringList("loot.fortress"), pl);
    }

    private static List<Entry> parse(List<String> lines, UnderworldPlugin pl) {
        List<Entry> out = new ArrayList<>();
        for (String line : lines) {
            String[] p = line.trim().split("\\s+");
            if (p.length < 4) continue;
            String special = p[0].equalsIgnoreCase("NOTE") ? "note" : p[0].equalsIgnoreCase("HORN") ? "horn" : "";
            Material m = special.equals("note") ? Material.WRITTEN_BOOK : special.equals("horn") ? Material.GOAT_HORN : Material.matchMaterial(p[0]);
            if (m == null || m.isAir()) {
                pl.getLogger().warning("Loot: unknown material " + p[0]);
                continue;
            }
            try {
                int min = Integer.parseInt(p[1]);
                int max = Integer.parseInt(p[2]);
                double ch = Double.parseDouble(p[3]);
                out.add(new Entry(m, Math.min(min, max), Math.max(min, max), ch, special));
            } catch (NumberFormatException ex) {
                pl.getLogger().warning("Loot: bad line " + line);
            }
        }
        return out;
    }

    static void fill(Inventory inv, List<Entry> table, Random r) {
        inv.clear();
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < inv.getSize(); i++) slots.add(i);
        Collections.shuffle(slots, r);
        int idx = 0;
        for (Entry e : table) {
            if (idx >= slots.size()) break;
            if (r.nextDouble() * 100.0 >= e.chance()) continue;
            int amount = e.min() + (e.max() > e.min() ? r.nextInt(e.max() - e.min() + 1) : 0);
            if (e.special().equals("note")) {
                for (int i = 0; i < amount && idx < slots.size(); i++) inv.setItem(slots.get(idx++), Notes.random(r));
                continue;
            }
            if (e.special().equals("horn")) {
                inv.setItem(slots.get(idx++), Horn.create());
                continue;
            }
            if (e.mat() == Material.ENCHANTED_BOOK) {
                for (int i = 0; i < amount && idx < slots.size(); i++) inv.setItem(slots.get(idx++), randomBook(r));
                continue;
            }
            amount = Math.max(1, Math.min(amount, e.mat().getMaxStackSize()));
            inv.setItem(slots.get(idx++), new ItemStack(e.mat(), amount));
        }
    }

    static List<Entry> table(String name) {
        switch (name) {
            case "bunker": return bunker;
            case "mansion": return mansion;
            case "fortress": return fortress;
            default: return dungeon;
        }
    }

    static ItemStack randomBook(Random r) {
        List<Enchantment> list = new ArrayList<>();
        for (Enchantment en : Registry.ENCHANTMENT) {
            if (!en.isCursed()) list.add(en);
        }
        Enchantment pick = list.get(r.nextInt(list.size()));
        ItemStack it = new ItemStack(Material.ENCHANTED_BOOK);
        EnchantmentStorageMeta m = (EnchantmentStorageMeta) it.getItemMeta();
        m.addStoredEnchant(pick, 1 + r.nextInt(pick.getMaxLevel()), true);
        it.setItemMeta(m);
        return it;
    }

    static void fillChest(Block b, List<Entry> table) {
        if (b.getState() instanceof Chest chest) {
            fill(chest.getBlockInventory(), table, new Random());
        }
    }

    static boolean isTotem(ItemStack it) {
        if (it == null || it.getType() != Material.TOTEM_OF_UNDYING || !it.hasItemMeta()) return false;
        return it.getItemMeta().getPersistentDataContainer().has(totemKey, PersistentDataType.BYTE);
    }

    static ItemStack totem() {
        ItemStack it = new ItemStack(Material.TOTEM_OF_UNDYING);
        ItemMeta m = it.getItemMeta();
        m.displayName(Component.text("Underworld Totem", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false));
        m.addEnchant(Enchantment.VANISHING_CURSE, 1, true);
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("При срабатывании: Слабость I и Утомление II на 30 с", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text("Во второй руке: можно ломать и ставить блоки в Underworld", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text("~ By Prime", NamedTextColor.GOLD)
                .decorate(TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        m.lore(lore);
        m.addAttributeModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(
                new NamespacedKey("underworld", "totem_damage"), 3.0,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.OFFHAND));
        m.addAttributeModifier(Attribute.ARMOR, new AttributeModifier(
                new NamespacedKey("underworld", "totem_armor"), 1.0,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.OFFHAND));
        m.addAttributeModifier(Attribute.ATTACK_SPEED, new AttributeModifier(
                new NamespacedKey("underworld", "totem_speed"), 0.1,
                AttributeModifier.Operation.ADD_SCALAR, EquipmentSlotGroup.OFFHAND));
        m.getPersistentDataContainer().set(totemKey, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(m);
        return it;
    }
}
