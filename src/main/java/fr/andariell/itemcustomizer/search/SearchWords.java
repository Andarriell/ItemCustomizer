package fr.andariell.itemcustomizer.search;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Dictionnaire de la recherche : des mots français vers ceux des identifiants de Minecraft (« épée » : sword). Le serveur
 * ne connaît que les identifiants, en anglais ; les noms français n'existent que chez le client.
 * <p>
 * Les mots livrés sont dans le jar, pour suivre les versions du plugin ; recherche.yml ne contient que ceux du serveur,
 * ajoutés ou remplacés.
 */
public final class SearchWords {

    static final String BUNDLED = "/mots-francais.txt";
    private static final String SECTION = "mots";
    private static final Pattern WORD = Pattern.compile("[a-z0-9]{1,32}");

    /** Mot français (voir {@link #plain}) : mots d'identifiants, ou identifiants entiers. */
    private final Map<String, List<String>> words;

    SearchWords(Map<String, List<String>> words) {
        this.words = Map.copyOf(words);
    }

    /**
     * Les mots du jar, puis ceux de {@code own} (recherche.yml). {@code known} : ce mot existe-t-il dans un identifiant ?
     * Ne plante jamais : ce qui est illisible ou inconnu est signalé dans {@code log}, puis ignoré.
     */
    public static SearchWords load(File own, Predicate<String> known, Logger log) {
        Map<String, List<String>> all = new HashMap<>();
        try {
            all.putAll(bundled());
        } catch (IOException e) {
            log.warning("Mots français de la recherche illisibles dans le jar : " + e.getMessage());
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(own);
            all.putAll(own(yaml, known, log));
        } catch (IOException | InvalidConfigurationException e) {
            log.warning("recherche.yml illisible, la recherche n'a que les mots d'origine : " + e.getMessage());
        }
        return new SearchWords(all);
    }

    /** Les mots livrés : un par ligne, « mot: mots anglais ». */
    static Map<String, List<String>> bundled() throws IOException {
        Map<String, List<String>> out = new HashMap<>();
        try (InputStream in = SearchWords.class.getResourceAsStream(BUNDLED)) {
            if (in == null) throw new IOException(BUNDLED + " absent");
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                int colon = line.indexOf(':');
                if (line.startsWith("#") || colon < 0) continue;
                out.put(line.substring(0, colon).strip(), List.of(line.substring(colon + 1).strip().split("\\s+")));
            }
        }
        return out;
    }

    /** Les mots de recherche.yml, vérifiés. */
    static Map<String, List<String>> own(YamlConfiguration yaml, Predicate<String> known, Logger log) {
        ConfigurationSection section = yaml.getConfigurationSection(SECTION);
        if (section == null) {
            // « mots: » sans rien dessous, comme dans le fichier livré : aucun mot ajouté, ce n'est pas une erreur.
            if (yaml.get(SECTION) != null) log.warning("recherche.yml : « mots » doit contenir une ligne par mot, ignoré.");
            return Map.of();
        }
        Map<String, List<String>> out = new HashMap<>();
        List<String> refused = new ArrayList<>();
        for (Map.Entry<String, Object> line : section.getValues(false).entrySet()) {
            String word = plain(line.getKey().strip());
            if (!WORD.matcher(word).matches()) {
                refused.add("« " + line.getKey() + " » (un seul mot par ligne)");
                continue;
            }
            Set<String> targets = new LinkedHashSet<>();
            String value = line.getValue() instanceof List<?> list
                    ? String.join(" ", list.stream().map(String::valueOf).toList()) : String.valueOf(line.getValue());
            for (String target : value.toLowerCase(Locale.ROOT).replace("minecraft:", "").split("[\\s,]+")) {
                if (target.isEmpty()) continue;
                if (known.test(target)) targets.add(target);
                else refused.add("« " + target + " » pour « " + line.getKey() + " »");
            }
            if (!targets.isEmpty()) out.put(word, List.copyOf(targets));
        }
        if (!refused.isEmpty()) {
            log.warning("recherche.yml : ignoré, absent des identifiants de Minecraft ou mal écrit : "
                    + String.join(", ", refused));
        }
        return out;
    }

    /** Ce que veut dire ce mot (déjà passé par {@link #plain}), au pluriel ou au féminin aussi ; vide s'il est inconnu. */
    List<String> translate(String word) {
        for (String form : forms(word)) {
            List<String> found = words.get(form);
            if (found != null) return found;
        }
        return List.of();
    }

    /** Le mot, puis ses formes au singulier et au masculin : « noires » : noire, noir ; « blanche » : blanc. */
    static List<String> forms(String word) {
        List<String> forms = new ArrayList<>(List.of(word));
        if (word.length() > 3 && (word.endsWith("s") || word.endsWith("x"))) forms.add(word.substring(0, word.length() - 1));
        for (String w : List.copyOf(forms)) {
            if (w.length() > 3 && w.endsWith("e")) forms.add(w.substring(0, w.length() - 1));
            if (w.endsWith("che") || w.endsWith("ette")) forms.add(w.substring(0, w.length() - 2));
            if (w.endsWith("se")) forms.add(w.substring(0, w.length() - 2) + "x");
        }
        return forms;
    }

    /** Minuscules, sans accent : « Épée » et « epee » sont le même mot. */
    static String plain(String text) {
        String lower = text.toLowerCase(Locale.ROOT).replace("œ", "oe").replace("æ", "ae");
        return Normalizer.normalize(lower, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    }
}
