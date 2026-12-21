import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

final class Ench implements Listener, Runnable {

    static final String STEALTH = "stealth";
    static final String FIERY = "fiery";
    static final String REINF_HELM = "reinf_helm";
    static final String UNDERGROUND = "underground";
    static final String REINF_TOTEM = "reinf_totem";

    private static NamespacedKey bookKey;
    private static NamespacedKey stealthMod;

    private final UnderworldPlugin pl;

    Ench(UnderworldPlugin pl) {
        this.pl = pl;
        bookKey = new NamespacedKey(pl, "uw_book");
        stealthMod = new NamespacedKey(pl, "uw_stealth");
    }

    private static NamespacedKey key(String id) {
        return new NamespacedKey("underworld", "uw_e_" + id);
    }

    static int level(ItemStack it, String id) {
        if (it == null || it.getType().isAir() || !it.hasItemMeta()) return 0;
        Integer v = it.getItemMeta().getPersistentDataContainer().get(key(id), PersistentDataType.INTEGER);
        return v == null ? 0 : v;
    }

    static boolean isUnderground(ItemStack it) {
        return level(it, UNDERGROUND) > 0;
    }

    private static String roman(int n) {
        switch (n) {
            case 1: return "I";
            case 2: return "II";
            case 3: return "III";
            default: return "IV";
        }
    }

    private static String name(String id) {
        switch (id) {
            case STEALTH: return "Скрытность";
            case FIERY: return "Огненный";
            case UNDERGROUND: return "Подземный";
            default: return "Усиленный";
        }
    }

    private static String title(String id, int level) {
        if (id.equals(UNDERGROUND)) return name(id);
        return name(id) + " " + roman(level);
    }

    private static String describe(String id, int level) {
        switch (id) {
            case STEALTH:
                return "Шлем: пока надет, ваша метка пропадает с панели над инвентарём";
            case FIERY:
                return "Нагрудник: время горения меньше на 50%";
            case REINF_HELM:
                return "Шлем: урон от булавы меньше на " + (10 * level) + "%";
            case UNDERGROUND:
                return "Любой инструмент: можно ломать блоки в Underworld без тотема";
            default:
                return "Обычный тотем: во второй руке +" + fmt(0.5 * level) + " к урону, +" + fmt(0.3 * level)
                        + " к броне, +" + (2 * level) + "% к скорости атаки";
        }
    }

    private static String fmt(double v) {
        String s = String.format(java.util.Locale.US, "%.1f", v);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }

    private static Component gray(String s) {
        return Component.text(s, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false);
    }

    private static Component byPrime() {
        return Component.text("~ By Prime", NamedTextColor.GOLD).decorate(TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false);
    }

    static ItemStack book(String id, int level) {
        ItemStack it = new ItemStack(Material.ENCHANTED_BOOK);
        it.editMeta(m -> {
            m.displayName(Component.text(title(id, level), NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false));
            List<Component> lore = new ArrayList<>();
            lore.add(gray(describe(id, level)));
            lore.add(gray("Применяется на наковальне"));
            lore.add(gray("Выпадает только с ботов дворца"));
            lore.add(byPrime());
            m.lore(lore);
            m.setEnchantmentGlintOverride(true);
            m.getPersistentDataContainer().set(bookKey, PersistentDataType.STRING, id + ":" + level);
        });
        return it;
    }

    private static String[] readBook(ItemStack it) {
        if (it == null || it.getType() != Material.ENCHANTED_BOOK || !it.hasItemMeta()) return null;
        String v = it.getItemMeta().getPersistentDataContainer().get(bookKey, PersistentDataType.STRING);
        if (v == null) return null;
        String[] p = v.split(":");
        return p.length == 2 ? p : null;
    }

    private static boolean ends(ItemStack it, String suffix) {
        return it.getType().name().endsWith(suffix);
    }

    private static boolean isTool(ItemStack it) {
        return ends(it, "_PICKAXE") || ends(it, "_AXE") || ends(it, "_SHOVEL") || ends(it, "_HOE");
    }

    private static boolean fits(ItemStack base, String id) {
        switch (id) {
            case STEALTH:
            case REINF_HELM:
                return ends(base, "_HELMET");
            case FIERY:
                return ends(base, "_CHESTPLATE");
            case UNDERGROUND:
                return isTool(base);
            default:
                return base.getType() == Material.TOTEM_OF_UNDYING && !Loot.isTotem(base);
        }
    }

    static ItemStack apply(ItemStack base, String id, int lvl) {
        if (base == null || base.getType().isAir() || lvl < 1) return null;
        if (!fits(base, id)) return null;
        int cur = level(base, id);
        if (cur >= lvl) return null;
        ItemStack out = base.clone();
        final String prefix = name(id) + (id.equals(UNDERGROUND) ? "" : " ");
        out.editMeta(m -> {
            m.getPersistentDataContainer().set(key(id), PersistentDataType.INTEGER, lvl);
            List<Component> old = m.lore();
            List<Component> lore = new ArrayList<>();
            lore.add(gray(title(id, lvl)));
            if (old != null) {
                for (Component c : old) {
                    String plain = PlainTextComponentSerializer.plainText().serialize(c);
                    if (!plain.startsWith(prefix)) lore.add(c);
                }
            }
            m.lore(lore);
            if (id.equals(REINF_TOTEM)) retotem(m, lvl);
        });
        return out;
    }

    private static void retotem(ItemMeta m, int lvl) {
        m.removeAttributeModifier(Attribute.ATTACK_DAMAGE);
        m.removeAttributeModifier(Attribute.ARMOR);
        m.removeAttributeModifier(Attribute.ATTACK_SPEED);
        m.addAttributeModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(
                new NamespacedKey("underworld", "reinf_damage"), 0.5 * lvl,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.OFFHAND));
        m.addAttributeModifier(Attribute.ARMOR, new AttributeModifier(
                new NamespacedKey("underworld", "reinf_armor"), 0.3 * lvl,
                AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.OFFHAND));
        m.addAttributeModifier(Attribute.ATTACK_SPEED, new AttributeModifier(
                new NamespacedKey("underworld", "reinf_speed"), 0.02 * lvl,
                AttributeModifier.Operation.ADD_SCALAR, EquipmentSlotGroup.OFFHAND));
    }

    static void giveAll(Player p) {
        p.getInventory().addItem(book(STEALTH, 1), book(FIERY, 1), book(REINF_HELM, 1), book(REINF_HELM, 2),
                book(UNDERGROUND, 1), book(REINF_TOTEM, 1), book(REINF_TOTEM, 2), book(REINF_TOTEM, 3),
                book(REINF_TOTEM, 4));
    }

    /** Предмет, который может выпасть с бота дворца (один на выпадение). */
    static ItemStack randomDrop(Random r) {
        switch (r.nextInt(6)) {
            case 0: return brokenArmor(r);
            case 1: return book(STEALTH, 1);
            case 2: return book(FIERY, 1);
            case 3: return book(REINF_HELM, 1 + r.nextInt(2));
            case 4: return book(UNDERGROUND, 1);
            default: return book(REINF_TOTEM, 1 + r.nextInt(4));
        }
    }

    static ItemStack brokenArmor(Random r) {
        int part = r.nextInt(4);
        Material mat = part == 0 ? Material.NETHERITE_HELMET : part == 1 ? Material.NETHERITE_CHESTPLATE
                : part == 2 ? Material.NETHERITE_LEGGINGS : Material.NETHERITE_BOOTS;
        ItemStack it = new ItemStack(mat);
        it.addUnsafeEnchantment(Enchantment.PROTECTION, 4);
        it.addUnsafeEnchantment(Enchantment.UNBREAKING, 3);
        final int max = mat.getMaxDurability();
        final int remain = 10 + r.nextInt(161);
        final int pt = part;
        it.editMeta(Damageable.class, d -> d.setDamage(Math.max(0, max - remain)));
        if (part <= 1) {
            it.editMeta(ArmorMeta.class, meta -> meta.setTrim(new ArmorTrim(TrimMaterial.EMERALD,
                    pt == 0 ? TrimPattern.SENTRY : TrimPattern.VEX)));
        }
        return it;
    }

    @EventHandler
    public void onAnvil(PrepareAnvilEvent e) {
        ItemStack a = e.getInventory().getFirstItem();
        ItemStack b = e.getInventory().getSecondItem();
        if (a == null || b == null) return;
        String[] bk = readBook(b);
        if (bk == null) return;
        int lvl;
        try {
            lvl = Integer.parseInt(bk[1]);
        } catch (NumberFormatException ex) {
            e.setResult(null);
            return;
        }
        ItemStack res = apply(a, bk[0], lvl);
        if (res == null) {
            e.setResult(null);
            return;
        }
        e.setResult(res);
        e.getView().setRepairCost(4 + 3 * lvl);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCombust(EntityCombustEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (level(p.getInventory().getChestplate(), FIERY) > 0) {
            e.setDuration(e.getDuration() * 0.5f);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMace(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        if (!(e.getDamager() instanceof LivingEntity att) || att.getEquipment() == null) return;
        if (att.getEquipment().getItemInMainHand().getType() != Material.MACE) return;
        int lvl = level(victim.getInventory().getHelmet(), REINF_HELM);
        if (lvl > 0) e.setDamage(e.getDamage() * (1.0 - 0.1 * lvl));
    }

    @Override
    public void run() {
        Attribute wp = Registry.ATTRIBUTE.get(NamespacedKey.minecraft("waypoint_transmit_range"));
        if (wp == null) return;
        for (Player p : pl.getServer().getOnlinePlayers()) {
            AttributeInstance ai = p.getAttribute(wp);
            if (ai == null) continue;
            AttributeModifier mod = null;
            for (AttributeModifier m : ai.getModifiers()) {
                if (stealthMod.equals(m.getKey())) {
                    mod = m;
                    break;
                }
            }
            boolean want = level(p.getInventory().getHelmet(), STEALTH) > 0;
            if (want && mod == null) {
                ai.addModifier(new AttributeModifier(stealthMod, -1.0,
                        AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY));
            } else if (!want && mod != null) {
                ai.removeModifier(mod);
            }
        }
    }
}
