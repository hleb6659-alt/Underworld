import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

final class Notes {

    record Note(String title, String text) {
    }

    private static final Note[] ALL = {
            new Note("Записка №1", "Мы упали ниже бедрока. Здесь нет неба, только зелёный туман. Земля мягкая и чёрная, как грязь после дождя, которого тут никогда не было."),
            new Note("Записка №2", "В центре стоит Башня. Вокруг неё растёт пшеница, которую никто не сеял. Стоит войти в поле, и оно запирается за спиной."),
            new Note("Записка №3", "Страж башни называет себя Связывающим клятвы. Бьётся как человек и ест золотые яблоки. Говорят, у него есть тотем."),
            new Note("Записка №4", "Башня не помнит повреждений. Раз в три часа она собирается заново: стены, сундуки, страж. Приходить дважды за утро бессмысленно."),
            new Note("Записка №5", "Если на горизонте стоит кто-то и смотрит, не иди к нему. Он не нападает. Он просто убегает, когда ты замечаешь его."),
            new Note("Записка №6", "Расщелины глубокие, но пологие, выход всегда найдётся. Ямы под руинами глубже. Без лестницы там делать нечего."),
            new Note("Записка №7", "Тотем Underworld даёт силу и забирает силу. После срабатывания руки слабеют на тридцать секунд. Зато с ним в руке земля слушается: ломай и строй."),
            new Note("Записка №8", "Руины тёмные, но не пустые. В каждой один-два сундука. В башне богаче, но башня не отпускает даром."),
            new Note("Записка №9", "Нашёл склеп. Паутина, кости, плиты. Крышка открыта. Значит, кто-то уже был здесь и вышел. Или не вышел."),
            new Note("Записка №10", "Если ты читаешь это, ты уже слишком глубоко. Вверх пути нет. Остаётся идти вперёд.")
    };

    static int count() {
        return ALL.length;
    }

    static ItemStack random(Random r) {
        return item(r.nextInt(ALL.length));
    }

    static ItemStack item(int idx) {
        Note n = ALL[idx];
        ItemStack it = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta m = (BookMeta) it.getItemMeta();
        m.setTitle(n.title());
        m.setAuthor("Неизвестный");
        m.addPages(Component.text(n.text()));
        m.displayName(Component.text(n.title(), NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false));
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("~ By Prime", NamedTextColor.GOLD)
                .decorate(TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        m.lore(lore);
        m.getPersistentDataContainer().set(Loot.noteKey, PersistentDataType.INTEGER, idx);
        it.setItemMeta(m);
        return it;
    }

    static int index(ItemStack it) {
        if (it == null || it.getType() != Material.WRITTEN_BOOK || !it.hasItemMeta()) return -1;
        Integer v = it.getItemMeta().getPersistentDataContainer().get(Loot.noteKey, PersistentDataType.INTEGER);
        return v == null ? -1 : v;
    }
}
