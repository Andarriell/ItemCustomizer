package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.edit.Values;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.tag.TagKey;
import net.kyori.adventure.key.Key;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemType;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Items proposés par le sélecteur « Créer un objet », lus dans creation.yml : une liste choisie (armes, trésors,
 * potions...) pour rester dans des items cohérents de RP et de récompense d'event, plutôt que tout le menu créatif.
 * <p>
 * La lecture ne plante jamais : un fichier illisible donne un sélecteur vide, un identifiant ou un tag inconnu est
 * signalé en console puis ignoré. Lu au démarrage et à /ic reload, sur le thread principal (petit fichier).
 */
public final class ItemCatalog {

    /** Une rangée du menu. */
    public static final int MAX_TABS = 9;

    /** Un item proposé et son identifiant (minecraft:diamond_sword). */
    public record Entry(ItemType type, String id) {
    }

    /** Un onglet : son nom (couleurs autorisées), son icône et ses items, sans doublon. */
    public record Tab(String name, ItemType icon, List<Entry> items) {
    }

    /** Recherche : lettres, chiffres, _ et espaces (un identifiant d'item n'a rien d'autre). */
    private static final Pattern QUERY = Pattern.compile("[a-z0-9_ ]{1,32}");
    private static final ItemCatalog EMPTY = new ItemCatalog(List.of());

    private final List<Tab> tabs;
    /** Tous les items des onglets, triés et sans doublon : la recherche ne sort pas de la liste choisie. */
    private final List<Entry> all;

    private ItemCatalog(List<Tab> tabs) {
        this.tabs = List.copyOf(tabs);
        TreeMap<String, Entry> union = new TreeMap<>();
        for (Tab t : tabs) for (Entry e : t.items()) union.putIfAbsent(e.id(), e);
        this.all = List.copyOf(union.values());
    }

    public List<Tab> tabs() {
        return tabs;
    }

    /** Lit {@code file} (creation.yml) ; les problèmes sont expliqués dans {@code log}. */
    public static ItemCatalog load(File file, Logger log) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            log.warning("creation.yml illisible, « Créer un objet » ne propose aucun item : " + e.getMessage());
            return EMPTY;
        }
        ConfigurationSection section = yaml.getConfigurationSection("onglets");
        if (section == null) {
            log.warning("creation.yml : section « onglets » absente, « Créer un objet » ne propose aucun item.");
            return EMPTY;
        }
        Registry<ItemType> registry = RegistryAccess.registryAccess().getRegistry(RegistryKey.ITEM);
        List<Tab> tabs = new ArrayList<>();
        List<String> unknown = new ArrayList<>();
        for (String tabId : section.getKeys(false)) {
            if (tabs.size() == MAX_TABS) {
                log.warning("creation.yml : " + MAX_TABS + " onglets au maximum, « " + tabId
                        + " » et les suivants sont ignorés.");
                break;
            }
            ConfigurationSection t = section.getConfigurationSection(tabId);
            if (t == null) {
                log.warning("creation.yml : « " + tabId + " » n'est pas un onglet (nom, icone, items), ignoré.");
                continue;
            }
            Set<Entry> items = new LinkedHashSet<>();
            for (String raw : t.getStringList("items")) items.addAll(resolve(registry, raw, tabId, unknown));
            if (items.isEmpty()) {
                log.warning("creation.yml : l'onglet « " + tabId + " » n'a aucun item valide, ignoré.");
                continue;
            }
            ItemType icon = item(registry, t.getString("icone", ""));
            if (icon == null) {
                if (t.contains("icone")) unknown.add(tabId + " (icone) : " + t.getString("icone"));
                icon = items.iterator().next().type();
            }
            tabs.add(new Tab(t.getString("nom", tabId), icon, List.copyOf(items)));
        }
        if (!unknown.isEmpty()) {
            log.warning("creation.yml : identifiants inconnus ignorés (faute de frappe, ou item d'une autre version "
                    + "de Minecraft) : " + String.join(", ", unknown));
        }
        return new ItemCatalog(tabs);
    }

    /** Un identifiant d'item, ou « #tag » pour tous les items du tag (triés, l'ordre d'un tag n'étant pas garanti). */
    private static List<Entry> resolve(Registry<ItemType> registry, String raw, String tabId, List<String> unknown) {
        String s = raw == null ? "" : raw.strip();
        if (s.startsWith("#")) {
            Key key = Values.key(s.substring(1));
            TagKey<ItemType> tag = key == null ? null : TagKey.create(RegistryKey.ITEM, key);
            if (tag == null || !registry.hasTag(tag)) {
                unknown.add(tabId + " : " + s);
                return List.of();
            }
            List<Entry> out = new ArrayList<>();
            for (ItemType type : registry.getTagValues(tag)) {
                Entry e = entry(type);
                if (e != null) out.add(e);
            }
            out.sort(Comparator.comparing(Entry::id));
            return out;
        }
        ItemType type = item(registry, s);
        if (type == null) {
            unknown.add(tabId + " : " + s);
            return List.of();
        }
        return List.of(entry(type));
    }

    /** L'item de cet identifiant, ou null (inconnu, ou l'air qui n'est pas un objet). */
    private static ItemType item(Registry<ItemType> registry, String raw) {
        Key key = raw == null ? null : Values.key(raw.strip());
        ItemType type = key == null ? null : registry.get(key);
        return type == null || entry(type) == null ? null : type;
    }

    private static Entry entry(ItemType type) {
        String id = type.key().asString();
        return id.equals("minecraft:air") ? null : new Entry(type, id);
    }

    /** Items d'un onglet, sans ceux que le monde n'active pas (fonctionnalités expérimentales désactivées). */
    public List<Entry> items(int tab, World world) {
        return tab < 0 || tab >= tabs.size() ? List.of() : enabled(tabs.get(tab).items(), world);
    }

    /**
     * Items (de la liste choisie) dont l'identifiant contient tous les mots de {@code query}, déjà normalisée par
     * {@link #normalize}.
     */
    public List<Entry> search(String query, World world) {
        String[] words = query.split(" ");
        List<Entry> found = new ArrayList<>();
        for (Entry e : all) {
            String path = e.type().key().value();
            boolean match = true;
            for (String w : words) {
                if (!path.contains(w)) {
                    match = false;
                    break;
                }
            }
            if (match) found.add(e);
        }
        return enabled(found, world);
    }

    /** Texte de recherche nettoyé (minuscules, espaces simples), ou null s'il contient autre chose. */
    public static String normalize(String raw) {
        if (raw == null) return null;
        String q = raw.strip().toLowerCase(Locale.ROOT).replace('-', '_').replaceAll("\\s+", " ");
        if (q.startsWith("minecraft:")) q = q.substring("minecraft:".length());
        return QUERY.matcher(q).matches() && !q.isBlank() ? q : null;
    }

    private static List<Entry> enabled(List<Entry> list, World world) {
        List<Entry> out = new ArrayList<>(list.size());
        for (Entry e : list) if (world.isEnabled(e.type())) out.add(e);
        return out;
    }
}
