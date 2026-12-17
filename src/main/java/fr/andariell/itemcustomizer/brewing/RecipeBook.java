package fr.andariell.itemcustomizer.brewing;

import fr.andariell.itemcustomizer.AtomicFiles;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * recipes.yml sur le disque. Il appartient au plugin de brassage, qui le réécrit lui-même à chaque chargement, et le
 * staff peut l'ouvrir dans un éditeur : il est donc relu avant chaque modification, jamais gardé en mémoire, et la
 * version d'avant est mise de côté dans notre dossier avant d'écrire.
 */
public final class RecipeBook {

    /** Bien au-delà d'un vrai fichier de recettes : évite de bloquer le serveur sur un fichier mis là par erreur. */
    private static final long MAX_SIZE = 4_000_000;
    static final int BACKUPS = 20;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS");

    /** La recette a changé dans le fichier depuis que le joueur l'a ouverte. */
    public static final class Conflict extends Exception {
        Conflict() {
            super("recette modifiée entre-temps");
        }
    }

    private final Path file, backups;

    /** {@code backups} : dossier des copies de sauvegarde (les {@value #BACKUPS} dernières sont gardées). */
    public RecipeBook(Path file, Path backups) {
        this.file = file;
        this.backups = backups;
    }

    public RecipeFile read() throws RecipeFileException {
        try {
            if (!Files.isRegularFile(file)) throw new RecipeFileException("fichier absent");
            if (Files.size(file) > MAX_SIZE) throw new RecipeFileException("fichier trop gros");
            return RecipeFile.parse(Files.readString(file));
        } catch (CharacterCodingException e) {
            throw new RecipeFileException("il n'est pas enregistré en UTF-8", e);
        } catch (IOException e) {
            throw new RecipeFileException("lecture impossible (" + e.getMessage() + ")", e);
        }
    }

    /**
     * Écrit la recette. {@code expected} : son contenu quand le joueur l'a ouverte (null si elle n'existait pas) ; si
     * le fichier ne contient plus ça, {@link Conflict}, sauf avec {@code overwrite}.
     */
    public void save(String id, Map<String, Object> recipe, Map<String, Object> expected, boolean overwrite)
            throws RecipeFileException, Conflict {
        RecipeFile now = read();
        if (!overwrite && !Objects.equals(now.recipe(id), expected)) throw new Conflict();
        write(now, now.with(id, recipe));
    }

    public void delete(String id) throws RecipeFileException {
        RecipeFile now = read();
        write(now, now.without(id));
    }

    private void write(RecipeFile before, RecipeFile after) throws RecipeFileException {
        if (after.text().equals(before.text())) return;
        try {
            backup();
            // Lien vers un autre dossier (fichiers partagés entre serveurs) : on écrit la cible, le lien reste.
            AtomicFiles.write(file.toRealPath(), after.text());
        } catch (IOException e) {
            throw new RecipeFileException("écriture impossible (" + e.getMessage() + ")", e);
        }
    }

    private void backup() throws IOException {
        Files.createDirectories(backups);
        Files.copy(file, backups.resolve("recipes_" + LocalDateTime.now().format(STAMP) + ".yml"),
                StandardCopyOption.REPLACE_EXISTING);
        List<Path> all;
        try (Stream<Path> s = Files.list(backups)) {
            all = s.filter(p -> p.getFileName().toString().matches("recipes_[0-9_-]+\\.yml")).sorted().toList();
        }
        for (int i = 0; i < all.size() - BACKUPS; i++) Files.deleteIfExists(all.get(i));
    }
}
