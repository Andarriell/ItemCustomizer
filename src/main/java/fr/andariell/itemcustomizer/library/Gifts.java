package fr.andariell.itemcustomizer.library;

import fr.andariell.itemcustomizer.text.ItemText;
import fr.andariell.itemcustomizer.text.Msg;
import fr.andariell.itemcustomizer.text.TextSource;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Personnalisation des items au moment du don : {joueur}, {date}, {numero} et {max} sont remplacés dans le nom et la
 * description (« Remportée par {joueur} le {date} — n°{numero}/{max} »).
 * <p>
 * Le remplacement se fait dans le texte source gardé dans l'item (TextSource), puis le texte est reconstruit : dans
 * le texte affiché, un dégradé est enregistré lettre par lettre et « {joueur} » y serait découpé en morceaux.
 */
public final class Gifts {

    public static final String PLAYER = "{joueur}", DATE = "{date}", NUMBER = "{numero}", MAX = "{max}";
    private static final List<String> VARIABLES = List.of(PLAYER, DATE, NUMBER, MAX);

    private Gifts() {
    }

    /** L'item contient {numero} : chaque exemplaire donné est unique (et ne s'empile donc pas). */
    public static boolean numbered(ItemStack template) {
        return uses(template, NUMBER);
    }

    /** L'item contient au moins une variable : les exemplaires diffèrent selon la personne, le jour ou le numéro. */
    public static boolean personalized(ItemStack template) {
        return uses(template, PLAYER, DATE, NUMBER, MAX);
    }

    /** Le nom ou la description contient-il au moins une de ces variables ? */
    public static boolean uses(ItemStack template, String... variables) {
        for (String text : sources(template.getItemMeta())) {
            for (String v : variables) if (text.contains(v)) return true;
        }
        return false;
    }

    /**
     * Copie de {@code template} (une unité) avec les variables remplacées par {@code values} ; une variable sans
     * valeur reste telle quelle.
     */
    static ItemStack personalize(ItemStack template, Map<String, String> values) {
        ItemStack it = template.asOne();
        it.editMeta(meta -> {
            Component name = ItemText.name(meta);
            String nameSrc = TextSource.editable(TextSource.name(meta), name);
            List<Component> lore = ItemText.lore(meta);
            List<String> stored = TextSource.lore(meta, lore.size());
            boolean changed = false;
            if (nameSrc != null && hasVariable(nameSrc)) {
                nameSrc = fill(nameSrc, values);
                meta.displayName(ItemText.parse(nameSrc));
                changed = true;
            }
            List<Component> newLore = new ArrayList<>(lore);
            List<String> newSrc = new ArrayList<>(stored);
            for (int i = 0; i < lore.size(); i++) {
                String src = TextSource.editable(stored.get(i).isEmpty() ? null : stored.get(i), lore.get(i));
                if (src == null || !hasVariable(src)) continue;
                String filled = fill(src, values);
                newLore.set(i, ItemText.parse(filled));
                newSrc.set(i, filled);
                changed = true;
            }
            if (changed) {
                meta.lore(newLore.isEmpty() ? null : newLore);
                TextSource.write(meta, nameSrc, newSrc);
            }
        });
        return it;
    }

    /**
     * Remplace les variables d'un texte source (MiniMessage). Les valeurs sont échappées : un pseudo ou une date ne
     * peut pas introduire de balise de mise en forme.
     */
    static String fill(String source, Map<String, String> values) {
        String out = source;
        for (String variable : VARIABLES) {
            String value = values.get(variable);
            if (value != null) out = out.replace(variable, Msg.escape(value));
        }
        return out;
    }

    private static boolean hasVariable(String text) {
        for (String v : VARIABLES) if (text.contains(v)) return true;
        return false;
    }

    /** Textes de l'item où chercher les variables : sources si elles existent, sinon le texte affiché. */
    private static List<String> sources(ItemMeta meta) {
        List<String> out = new ArrayList<>();
        Component name = ItemText.name(meta);
        String nameSrc = TextSource.editable(TextSource.name(meta), name);
        if (nameSrc != null) out.add(nameSrc);
        List<Component> lore = ItemText.lore(meta);
        List<String> stored = TextSource.lore(meta, lore.size());
        for (int i = 0; i < lore.size(); i++) {
            String src = TextSource.editable(stored.get(i).isEmpty() ? null : stored.get(i), lore.get(i));
            if (src != null) out.add(src);
        }
        return out;
    }
}
