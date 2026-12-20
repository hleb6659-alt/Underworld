import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class Achievements {

    record Def(String id, String title, String desc) {
    }

    static final List<Def> DEFS = List.of(
            new Def("enter", "Под бедроком", "Попасть в Underworld."),
            new Def("canyon", "На дне", "Спуститься в глубокую расщелину или яму."),
            new Def("dungeon", "Разрушенное прошлое", "Открыть сундук в руинах."),
            new Def("tower_chest", "Сокровищница", "Открыть сундук в башне."),
            new Def("field", "Запертые клятвой", "Зайти в поле вокруг башни."),
            new Def("wifies", "Кто-то наблюдает", "Увидеть, как wifies смотрит на тебя."),
            new Def("note", "Первая записка", "Прочитать записку из руин."),
            new Def("lore_master", "Хранитель историй", "Прочитать все записки."),
            new Def("totem", "Тотем Underworld", "Взять в руки Underworld totem."),
            new Def("oathbinder", "Клятва нарушена", "Победить TheOathBinder."),
            new Def("abyss", "Вырваться из бездны", "Выбраться из Underworld через бездну.")
    );

    private final NamespacedKey earnedKey;
    private final NamespacedKey notesKey;

    Achievements(UnderworldPlugin pl) {
        this.earnedKey = new NamespacedKey(pl, "ach");
        this.notesKey = new NamespacedKey(pl, "notes_read");
    }

    private Set<String> read(Player p, NamespacedKey k) {
        String s = p.getPersistentDataContainer().get(k, PersistentDataType.STRING);
        Set<String> out = new LinkedHashSet<>();
        if (s != null && !s.isEmpty()) out.addAll(Arrays.asList(s.split(",")));
        return out;
    }

    private void write(Player p, NamespacedKey k, Set<String> set) {
        p.getPersistentDataContainer().set(k, PersistentDataType.STRING, String.join(",", set));
    }

    private static Def find(String id) {
        for (Def d : DEFS) {
            if (d.id().equals(id)) return d;
        }
        return null;
    }

    boolean has(Player p, String id) {
        return read(p, earnedKey).contains(id);
    }

    void give(Player p, String id) {
        Def def = find(id);
        if (def == null) return;
        Set<String> got = read(p, earnedKey);
        if (!got.add(id)) return;
        write(p, earnedKey, got);
        p.sendMessage(Component.text("Достижение получено: ", NamedTextColor.GRAY)
                .append(Component.text(def.title(), NamedTextColor.YELLOW))
                .append(Component.text(" — " + def.desc(), NamedTextColor.GRAY)));
        p.showTitle(Title.title(Component.text("Достижение", NamedTextColor.GOLD),
                Component.text(def.title(), NamedTextColor.YELLOW)));
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
    }

    void noteRead(Player p, int idx) {
        Set<String> r = read(p, notesKey);
        if (r.add(String.valueOf(idx))) write(p, notesKey, r);
        give(p, "note");
        if (r.size() >= Notes.count()) give(p, "lore_master");
    }

    void show(Player p) {
        Set<String> got = read(p, earnedKey);
        p.sendMessage(Component.text("Достижения Underworld: " + got.size() + "/" + DEFS.size(), NamedTextColor.GOLD));
        for (Def d : DEFS) {
            boolean ok = got.contains(d.id());
            p.sendMessage(Component.text((ok ? "✔ " : "✘ ") + d.title(), ok ? NamedTextColor.YELLOW : NamedTextColor.DARK_GRAY)
                    .append(Component.text(" — " + d.desc(), ok ? NamedTextColor.GRAY : NamedTextColor.DARK_GRAY)));
        }
    }
}
