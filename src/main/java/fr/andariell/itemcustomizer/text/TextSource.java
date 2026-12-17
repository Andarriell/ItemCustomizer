package fr.andariell.itemcustomizer.text;

import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

/**
 * Texte d'origine du nom et des lignes de description, tel que le joueur l'a tapé, gardé dans l'item pour pouvoir le
 * reprendre et le corriger. Le reconstruire à partir de l'item ne suffit pas : un dégradé y est enregistré lettre par
 * lettre et donnerait un texte illisible, souvent trop long pour la zone de saisie du chat.
 */
public final class TextSource {

    public static final NamespacedKey NAME = NamespacedKey.fromString("itemcustomizer:nom_source");
    public static final NamespacedKey LORE = NamespacedKey.fromString("itemcustomizer:lore_source");
    /** Taille de la zone de saisie du chat : au-delà, le client couperait le texte proposé. */
    public static final int CHAT_MAX = 256;

    private TextSource() {
    }

    /**
     * Texte à proposer pour modifier {@code current} : sa source si elle correspond toujours à ce qui est affiché
     * (le nom a pu être changé depuis à l'enclume ou par un autre plugin), sinon une reconstruction. Null s'il n'y a
     * rien à reprendre.
     */
    public static String editable(String source, Component current) {
        if (current == null) return null;
        if (source != null && ItemText.plain(ItemText.parse(source)).equals(ItemText.plain(current))) return source;
        return ItemText.toMiniMessage(current);
    }

    public static String name(ItemMeta meta) {
        return meta == null ? null : meta.getPersistentDataContainer().get(NAME, PersistentDataType.STRING);
    }

    /** Sources des lignes, alignées sur la description : "" pour une ligne dont la source est inconnue. */
    public static List<String> lore(ItemMeta meta, int lines) {
        List<String> stored = meta == null ? null
                : meta.getPersistentDataContainer().get(LORE, PersistentDataType.LIST.strings());
        List<String> out = new ArrayList<>(lines);
        for (int i = 0; i < lines; i++) out.add(stored != null && i < stored.size() ? stored.get(i) : "");
        return out;
    }

    public static void write(ItemMeta meta, String name, List<String> lore) {
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        if (name == null || name.isEmpty()) pdc.remove(NAME);
        else pdc.set(NAME, PersistentDataType.STRING, name);
        if (lore.stream().allMatch(String::isEmpty)) pdc.remove(LORE);
        else pdc.set(LORE, PersistentDataType.LIST.strings(), List.copyOf(lore));
    }

    /** Poids ajouté par les sources (elles sont enregistrées dans l'item comme le reste). */
    public static int weight(String name, List<String> lore) {
        int w = name == null ? 0 : name.length();
        for (String line : lore) w += line.length();
        return w;
    }
}
