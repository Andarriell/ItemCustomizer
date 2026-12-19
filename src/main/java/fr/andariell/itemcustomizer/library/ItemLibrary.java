package fr.andariell.itemcustomizer.library;

import fr.andariell.itemcustomizer.AtomicFiles;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.io.IOException;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Bibliothèque d'items enregistrés (bibliotheque.yml). Les items sont encodés par Paper (serializeAsBytes), qui garde
 * la version des données : à une mise à jour de Minecraft, ils sont convertis automatiquement à la lecture.
 *
 * <p>Le fichier YAML chargé reste la référence : on n'y change que les entrées modifiées, si bien qu'une entrée
 * illisible (encodée par une version plus récente, abîmée à la main...) est réécrite telle quelle au lieu d'être
 * perdue. Si le fichier entier est illisible, la bibliothèque passe en lecture seule plutôt que de l'écraser.
 */
public final class ItemLibrary {

    /** Identifiant d'un item : sert de clé YAML (donc jamais de point) et se tape dans les commandes. */
    public static final Pattern ID = Pattern.compile("[a-z0-9_-]{1,32}");
    /**
     * Identifiant de bibliothèque posé sur chaque exemplaire. Un pack de ressources s'en sert pour reconnaître l'item et
     * lui donner sa texture (voir le README) : ne pas renommer cette clé.
     */
    public static final NamespacedKey ID_TAG = NamespacedKey.fromString("itemcustomizer:id");

    /** Limite d'édition maximale (exemplaires d'un même item). */
    public static final int MAX_LIMIT = 100_000;

    /**
     * @param distributed copies déjà sorties de la bibliothèque (dons et copies du staff)
     * @param limit       nombre maximal de copies (édition limitée), 0 = illimité
     * @param ingredient  utilisable dans les recettes d'un plugin de brassage (voir IngredientTag)
     */
    public record Entry(String id, ItemStack item, String author, String date, int distributed, int limit,
                        boolean ingredient) {

        private Entry withDistributed(int n) {
            return new Entry(id, item, author, date, n, limit, ingredient);
        }

        private Entry withLimit(int n) {
            return new Entry(id, item, author, date, distributed, n, ingredient);
        }

        private Entry withIngredient(boolean on) {
            return new Entry(id, item, author, date, distributed, limit, on);
        }

        /** Copies que l'on peut encore sortir ; Integer.MAX_VALUE si illimité. */
        public int remaining() {
            return limit <= 0 ? Integer.MAX_VALUE : Math.max(0, limit - distributed);
        }

        /** Copie de l'item, à donner ou afficher (l'item gardé en mémoire n'est jamais modifié). */
        public ItemStack copy(int amount) {
            ItemStack it = item.clone();
            it.setAmount(amount);
            return it;
        }
    }

    private final File file;
    private final Logger log;
    /** Une seule écriture à la fois, dans l'ordre : la dernière demandée gagne. */
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ItemCustomizer-bibliotheque");
        t.setDaemon(true);
        return t;
    });

    private YamlConfiguration yaml = new YamlConfiguration();
    private final Map<String, Entry> entries = new TreeMap<>();
    /**
     * Items marqués « ingrédient », refaits à chaque changement et jamais modifiés ensuite : le plugin de brassage les
     * lit depuis d'autres threads.
     */
    private volatile Map<String, ItemStack> ingredients = Map.of();
    private boolean broken;
    private int unreadable;

    public ItemLibrary(File file, Logger log) {
        this.file = file;
        this.log = log;
    }

    /** Identifiant normalisé (minuscules), ou null s'il est invalide. */
    public static String normalize(String raw) {
        String id = raw == null ? "" : raw.strip().toLowerCase(Locale.ROOT);
        return ID.matcher(id).matches() ? id : null;
    }

    /**
     * Identifiant tiré d'un texte : minuscules sans accents, le reste remplacé par « _ » (« Épée de feu » donne
     * epee_de_feu). Vide si rien n'est utilisable.
     */
    public static String slug(String text) {
        String s = Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        if (s.length() > 32) s = s.substring(0, 32).replaceAll("_+$", "");
        return s;
    }

    /**
     * Identifiant libre proposé pour un item : son nom (ou à défaut son type) passé par {@link #slug}, suivi de _2,
     * _3... s'il est déjà pris.
     */
    public String suggestId(String name, String type) {
        String base = slug(name);
        if (base.isEmpty()) base = slug(type);
        return free(base.isEmpty() ? "item" : base, entries::containsKey);
    }

    /** {@code base}, ou base_2, base_3... : le premier identifiant qui n'est pas déjà pris. */
    public static String free(String base, Predicate<String> taken) {
        String id = base;
        for (int n = 2; taken.test(id); n++) {
            String suffix = "_" + n;
            id = base.substring(0, Math.min(base.length(), 32 - suffix.length())) + suffix;
        }
        return id;
    }

    /** Identifiant de bibliothèque que porte cet exemplaire, ou null. */
    public static String idOf(ItemStack item) {
        return item.getPersistentDataContainer().get(ID_TAG, PersistentDataType.STRING);
    }

    /** Copie de cet exemplaire, avec cet identifiant. */
    static ItemStack marked(ItemStack item, String id) {
        ItemStack copy = item.clone();
        copy.editPersistentDataContainer(pdc -> pdc.set(ID_TAG, PersistentDataType.STRING, id));
        return copy;
    }

    /** {@code now} est-il {@code before} (qui n'avait pas d'identifiant), tel qu'il est resté ou une fois identifié ? */
    public static boolean sameOrMarked(ItemStack now, ItemStack before) {
        if (now.isSimilar(before)) return true;
        String id = idOf(now);
        return id != null && idOf(before) == null && now.isSimilar(marked(before, id));
    }

    // ------------------------------------------------------------------ lecture

    public void load() {
        entries.clear();
        refreshIngredients();
        broken = false;
        unreadable = 0;
        yaml = new YamlConfiguration();
        if (!file.exists()) return;
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            broken = true;
            log.log(Level.SEVERE, file.getName() + " est illisible : la bibliothèque est en lecture seule pour ne pas "
                    + "l'écraser. Corrige le fichier (ou renomme-le) puis /itemcustomizer reload.", e);
            return;
        }
        ConfigurationSection items = yaml.getConfigurationSection("items");
        if (items == null) return;
        for (String id : items.getKeys(false)) {
            try {
                if (!ID.matcher(id).matches()) throw new IllegalArgumentException("identifiant invalide");
                String data = items.getString(id + ".item");
                if (data == null) throw new IllegalArgumentException("champ « item » manquant");
                ItemStack item = ItemStack.deserializeBytes(Base64.getDecoder().decode(data));
                entries.put(id, new Entry(id, item, items.getString(id + ".auteur", "?"), items.getString(id + ".date", "?"),
                        Math.max(0, items.getInt(id + ".distribues", 0)),
                        Math.clamp(items.getInt(id + ".limite", 0), 0, MAX_LIMIT),
                        items.getBoolean(id + ".ingredient", false)));
            } catch (RuntimeException e) {
                // Entrée gardée telle quelle dans le fichier (voir la doc de la classe), simplement pas utilisable.
                unreadable++;
                log.warning("Item « " + id + " » de la bibliothèque illisible, ignoré (conservé dans le fichier) : " + e);
            }
        }
        refreshIngredients();
    }

    public boolean isBroken() {
        return broken;
    }

    /** Entrées du fichier ignorées au dernier chargement (gardées telles quelles, voir la doc de la classe). */
    public int unreadable() {
        return unreadable;
    }

    public Entry get(String id) {
        return entries.get(id);
    }

    public Set<String> ids() {
        return Collections.unmodifiableSet(entries.keySet());
    }

    public Map<String, Entry> entries() {
        return Collections.unmodifiableMap(entries);
    }

    private void refreshIngredients() {
        Map<String, ItemStack> out = new HashMap<>();
        for (Entry e : entries.values()) if (e.ingredient()) out.put(e.id(), e.item());
        ingredients = Map.copyOf(out);
    }

    /** Cet item existe-t-il et est-il marqué « ingrédient » ? Utilisable depuis n'importe quel thread. */
    public boolean isIngredient(String id) {
        return ingredients.containsKey(id);
    }

    /** Copie de l'ingrédient, ou null s'il n'existe pas ou n'est pas marqué. Utilisable depuis n'importe quel thread. */
    public ItemStack ingredient(String id) {
        ItemStack item = ingredients.get(id);
        return item == null ? null : item.clone();
    }

    // ------------------------------------------------------------------ écriture

    /**
     * Enregistre (ou remplace) l'item sous {@code id}. À appeler sur le thread principal. Un remplacement garde le
     * compteur de copies, la limite d'édition et la marque « ingrédient » : corriger une faute dans la description ne
     * remet pas les numéros à 1.
     */
    public void put(String id, ItemStack source, String author) {
        checkWritable();
        ItemStack item = marked(source, id);
        item.setAmount(1);
        String date = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        yaml.set("items." + id + ".item", Base64.getEncoder().encodeToString(item.serializeAsBytes()));
        yaml.set("items." + id + ".auteur", author);
        yaml.set("items." + id + ".date", date);
        Entry old = entries.get(id);
        entries.put(id, new Entry(id, item, author, date, old == null ? 0 : old.distributed(),
                old == null ? 0 : old.limit(), old != null && old.ingredient()));
        refreshIngredients();
        save();
    }

    /** Compte {@code n} copies de plus sorties de la bibliothèque (numérotation, éditions limitées). */
    public void recordGiven(String id, int n) {
        checkWritable();
        Entry e = entries.get(id);
        if (e == null || n <= 0) return;
        int total = (int) Math.min(Integer.MAX_VALUE, (long) e.distributed() + n);
        yaml.set("items." + id + ".distribues", total);
        entries.put(id, e.withDistributed(total));
        save();
    }

    /** Limite d'édition (0 = illimitée). */
    public void setLimit(String id, int limit) {
        checkWritable();
        Entry e = entries.get(id);
        if (e == null) return;
        int l = Math.clamp(limit, 0, MAX_LIMIT);
        yaml.set("items." + id + ".limite", l == 0 ? null : l);
        entries.put(id, e.withLimit(l));
        save();
    }

    /** Marque l'item « ingrédient de brassage », ou retire la marque. */
    public void setIngredient(String id, boolean on) {
        checkWritable();
        Entry e = entries.get(id);
        if (e == null || e.ingredient() == on) return;
        yaml.set("items." + id + ".ingredient", on ? true : null);
        entries.put(id, e.withIngredient(on));
        refreshIngredients();
        save();
    }

    public boolean remove(String id) {
        checkWritable();
        if (entries.remove(id) == null) return false;
        yaml.set("items." + id, null);
        refreshIngredients();
        save();
        return true;
    }

    private void checkWritable() {
        if (broken) throw new IllegalStateException(file.getName() + " est illisible : la bibliothèque est en "
                + "lecture seule pour ne pas l'écraser. Corrige le fichier puis /itemcustomizer reload.");
    }

    /**
     * Le texte est construit ici (thread principal), l'écriture se fait en arrière-plan.
     */
    private void save() {
        yaml.options().setHeader(java.util.List.of(
                "Bibliothèque d'items d'ItemCustomizer (modifiée en jeu avec /itemcustomizer biblio).",
                "Les items sont encodés : ne pas les modifier à la main. Dernière écriture : " + Instant.now()));
        yaml.set("version", 1);
        String content = yaml.saveToString();
        writer.execute(() -> write(content));
    }

    private void write(String content) {
        try {
            AtomicFiles.write(file.toPath(), content);
        } catch (IOException e) {
            log.log(Level.SEVERE, "Écriture de " + file.getName() + " impossible", e);
        }
    }

    /** À l'arrêt : termine les écritures en attente. */
    public void shutdown() {
        writer.shutdown();
        try {
            if (!writer.awaitTermination(10, TimeUnit.SECONDS)) {
                log.severe("Écriture de " + file.getName() + " interrompue à l'arrêt (plus de 10 s).");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
