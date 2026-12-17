package fr.andariell.itemcustomizer.brewing;

import fr.andariell.itemcustomizer.AtomicFiles;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Logger;

/**
 * Recettes « en test » : le staff peut les brasser, pour les joueurs elles n'existent pas (voir {@link Brewery#reserve}).
 * Seuls leurs identifiants sont gardés ici, dans recettes-en-test.yml : les recettes restent dans recipes.yml, qui
 * appartient au plugin de brassage et qu'il réécrit lui-même.
 */
public final class TestRecipes {

    private static final String KEY = "en-test";
    private static final List<String> HEADER = List.of(
            "Recettes de TheBrewingProject réservées au staff (permission itemcustomizer.staff).",
            "Les joueurs ne peuvent pas les brasser. Se règle en jeu avec /itemcustomizer recettes ; après une",
            "modification à la main : /itemcustomizer reload.");

    private final Path file;
    private final Logger log;
    /** Remplacé, jamais modifié sur place : lu aussi par le thread qui charge les recettes. */
    private volatile Set<String> ids = Set.of();
    /** Fichier illisible : il n'est pas écrasé tant que personne ne l'a corrigé. */
    private boolean broken;

    public TestRecipes(Path file, Logger log) {
        this.file = file;
        this.log = log;
    }

    /** Relit le fichier ; s'il est illisible, garde la liste déjà connue. */
    public void load() {
        broken = false;
        if (!Files.exists(file)) {
            ids = Set.of();
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(Files.readString(file));
            ids = Set.copyOf(yaml.getStringList(KEY));
        } catch (IOException | InvalidConfigurationException e) {
            broken = true;
            log.severe(file.getFileName() + " ne se lit pas (" + e.getMessage() + ") : " + (ids.isEmpty()
                    ? "les recettes en test sont OUVERTES AUX JOUEURS" : "la liste d'avant est gardée")
                    + ". Corrige-le, puis /itemcustomizer reload.");
        }
    }

    public Set<String> ids() {
        return ids;
    }

    public boolean contains(String id) {
        return ids.contains(id);
    }

    /** Faux, et rien ne change, si le fichier ne peut pas être écrit (la raison est en console). */
    boolean set(String id, boolean test) {
        if (contains(id) == test) return true;
        if (broken) {
            log.severe(file.getFileName() + " ne se lit pas : il n'est pas modifié. Corrige-le, puis /itemcustomizer reload.");
            return false;
        }
        Set<String> next = new TreeSet<>(ids);
        if (test) next.add(id);
        else next.remove(id);
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().setHeader(HEADER);
        yaml.set(KEY, List.copyOf(next));
        try {
            AtomicFiles.write(file, yaml.saveToString());
        } catch (IOException e) {
            log.severe(file.getFileName() + " ne s'écrit pas : " + e.getMessage());
            return false;
        }
        ids = Set.copyOf(next);
        return true;
    }
}
