package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.edit.Values;
import fr.andariell.itemcustomizer.search.ItemSearch;
import fr.andariell.itemcustomizer.search.SearchWords;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.tag.Tag;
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
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Items proposés par le sélecteur « Créer un objet », lus dans creation.yml : une liste choisie (armes, trésors,
 * potions...) pour rester dans des items cohérents de RP et de récompense d'event, plutôt que tout le menu créatif. La
 * recherche (voir {@link ItemSearch}) va plus loin : tout Minecraft, les items de la liste en premier.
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

    /** Résultat d'une recherche ; {@code listed} : combien de ces items sont dans les onglets. */
    public record Found(ItemSearch.Result result, List<Entry> items, int listed) {
    }

    private final List<Tab> tabs;
    /** Tous les items du jeu, par identifiant sans « minecraft: ». */
    private final TreeMap<String, Entry> all = new TreeMap<>();
    /** Ceux des onglets. */
    private final Set<String> listed;
    private final ItemSearch search;

    private ItemCatalog(List<Tab> tabs, Registry<ItemType> registry, File words, Logger log) {
        this.tabs = List.copyOf(tabs);
        registry.stream().map(ItemCatalog::entry).filter(Objects::nonNull).forEach(e -> all.put(path(e), e));
        listed = tabs.stream().flatMap(t -> t.items().stream()).map(ItemCatalog::path).collect(Collectors.toUnmodifiableSet());
        search = new ItemSearch(all.keySet(), listed,
                SearchWords.load(words, word -> ItemSearch.known(all.keySet(), word), log), new GameTags(registry));
    }

    /** Les tags d'items du jeu et des datapacks. */
    private record GameTags(Registry<ItemType> registry) implements ItemSearch.Groups {
        @Override
        public Collection<String> names() {
            return registry.getTags().stream().map(Tag::tagKey).map(tag -> name(tag.key())).collect(Collectors.toSet());
        }

        @Override
        public Collection<String> items(String name) {
            TagKey<ItemType> tag = TagKey.create(RegistryKey.ITEM, Key.key(name)); // « swords » : minecraft:swords
            return registry.hasTag(tag) ? registry.getTagValues(tag).stream().map(type -> type.key().value()).toList() : List.of();
        }

        private static String name(Key key) {
            return key.namespace().equals(Key.MINECRAFT_NAMESPACE) ? key.value() : key.asString();
        }
    }

    private static String path(Entry e) {
        return e.type().key().value();
    }

    public List<Tab> tabs() {
        return tabs;
    }

    /** Lit {@code file} (creation.yml) et {@code words} (recherche.yml) ; les problèmes sont expliqués dans {@code log}. */
    public static ItemCatalog load(File file, File words, Logger log) {
        Registry<ItemType> registry = RegistryAccess.registryAccess().getRegistry(RegistryKey.ITEM);
        return new ItemCatalog(tabs(file, registry, log), registry, words, log);
    }

    private static List<Tab> tabs(File file, Registry<ItemType> registry, Logger log) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            log.warning("creation.yml illisible, « Créer un objet » ne propose aucun item : " + e.getMessage());
            return List.of();
        }
        ConfigurationSection section = yaml.getConfigurationSection("onglets");
        if (section == null) {
            log.warning("creation.yml : section « onglets » absente, « Créer un objet » ne propose aucun item.");
            return List.of();
        }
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
        return tabs;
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

    /** Recherche dans tous les items que ce monde active. */
    public Found search(String text, World world) {
        ItemSearch.Result result = search.find(text, usable(world));
        return new Found(result, result.items().stream().map(all::get).toList(),
                (int) result.items().stream().filter(listed::contains).count());
    }

    /** L'item dont {@code text} est l'identifiant exact, avec ou sans « minecraft: », ou null. */
    public Entry exact(String text, World world) {
        String path = search.exact(text, usable(world));
        return path == null ? null : all.get(path);
    }

    /** Identifiants dont le début est {@code typed}, avec ou sans « minecraft: » : pour compléter une commande. */
    public List<String> complete(String typed, World world) {
        return all.values().stream().filter(e -> e.id().startsWith(typed) || path(e).startsWith(typed))
                .filter(e -> world.isEnabled(e.type())).map(Entry::id).toList();
    }

    private Predicate<String> usable(World world) {
        return path -> world.isEnabled(all.get(path).type());
    }

    private static List<Entry> enabled(List<Entry> list, World world) {
        List<Entry> out = new ArrayList<>(list.size());
        for (Entry e : list) if (world.isEnabled(e.type())) out.add(e);
        return out;
    }
}
