package fr.andariell.itemcustomizer;

import fr.andariell.itemcustomizer.action.AllowedCommands;
import org.bukkit.configuration.file.FileConfiguration;

import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Réglages de config.yml, lus à un seul endroit et bornés : une valeur absurde est ramenée dans les limites avec un
 * avertissement en console, au lieu de casser le plugin ou d'autoriser des items démesurés.
 */
public record Settings(String prefix, int weightMax, int inputSeconds,
                       DateTimeFormatter dateFormat, Set<String> ignoredOrigins, AllowedCommands commands,
                       boolean brewing) {

    /** Format de {date} dans les items donnés, si celui de config.yml est invalide. */
    public static final String DEFAULT_DATE = "dd/MM/yyyy";
    public static final String BREWING = "brassage";
    /** Espace de noms de clé tel que Minecraft l'accepte. */
    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9._-]{1,64}");
    /** Entrées de origines.ignorer gardées au plus (une liste démesurée ne sert à rien). */
    private static final int MAX_IGNORED = 64;

    public static Settings load(FileConfiguration c, Logger log) {
        return new Settings(
                c.getString("prefixe", ""),
                clamp(c, "limites.poids-max", 12000, 1000, 100_000, log),
                clamp(c, "saisie.delai", 60, 10, 600, log),
                dateFormat(c.getString("dons.format-date", DEFAULT_DATE), log),
                namespaces(c.getStringList("origines.ignorer"), log),
                AllowedCommands.of(commands(c, log), log),
                brewing(c, log));
    }

    /**
     * « brassage: true » allume l'éditeur de recettes, les ingrédients et les indices. Éteint d'origine, et absent exprès
     * du config.yml livré : c'est fait pour le serveur d'origine du plugin, pas pour la version partagée. Les boissons et
     * les items des autres plugins n'en dépendent pas.
     */
    private static boolean brewing(FileConfiguration c, Logger log) {
        if (c.contains(BREWING) && !c.isBoolean(BREWING)) {
            log.warning(BREWING + " = " + c.get(BREWING) + " : écrire true ou false. Éteint en attendant.");
        }
        return c.getBoolean(BREWING, false);
    }

    /** Liste de commandes permises ; illisible, elle est vide : rien n'est permis plutôt que tout. */
    private static List<String> commands(FileConfiguration c, Logger log) {
        String path = AllowedCommands.PATH;
        if (c.contains(path) && !c.isList(path)) {
            log.warning(path + " doit être une liste, une commande par ligne après un tiret : aucune n'est permise en attendant.");
            return List.of();
        }
        return c.getStringList(path);
    }

    /** origines.ignorer : espaces de noms valides, en minuscules ; une entrée invalide est signalée puis ignorée. */
    private static Set<String> namespaces(List<String> raw, Logger log) {
        Set<String> out = new TreeSet<>();
        for (String r : raw) {
            String ns = r == null ? "" : r.strip().toLowerCase(Locale.ROOT);
            if (!NAMESPACE.matcher(ns).matches()) {
                log.warning("origines.ignorer : « " + r + " » n'est pas un espace de noms (a-z, 0-9, . _ -), ignoré.");
            } else if (out.size() >= MAX_IGNORED) {
                log.warning("origines.ignorer : plus de " + MAX_IGNORED + " entrées, la suite est ignorée.");
                break;
            } else {
                out.add(ns);
            }
        }
        return Set.copyOf(out);
    }

    /** Motif de date (ex. dd/MM/yyyy) vérifié en formatant une date : un motif invalide est remplacé par le défaut. */
    private static DateTimeFormatter dateFormat(String pattern, Logger log) {
        try {
            if (pattern == null || pattern.isBlank() || pattern.length() > 32) throw new IllegalArgumentException("vide ou trop long");
            DateTimeFormatter f = DateTimeFormatter.ofPattern(pattern, Locale.FRANCE);
            f.format(LocalDateTime.now());
            return f;
        } catch (IllegalArgumentException | DateTimeException e) {
            log.warning("dons.format-date = \"" + pattern + "\" invalide (" + e.getMessage() + ") : " + DEFAULT_DATE + " utilisé.");
            return DateTimeFormatter.ofPattern(DEFAULT_DATE, Locale.FRANCE);
        }
    }

    private static int clamp(FileConfiguration c, String path, int def, int min, int max, Logger log) {
        int v = c.getInt(path, def);
        int r = Math.clamp(v, min, max);
        if (r != v) log.warning(path + " = " + v + " hors limites [" + min + " ; " + max + "] : " + r + " utilisé.");
        return r;
    }
}
