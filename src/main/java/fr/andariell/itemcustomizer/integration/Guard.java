package fr.andariell.itemcustomizer.integration;

import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Appels vers un plugin externe : aucune de ses erreurs (ou de son API, si sa version a changé) ne sort d'ici. La
 * première est écrite en console avec sa trace, les suivantes ne le sont plus (pas de spam à chaque ouverture de menu).
 */
final class Guard {

    private final String plugin, consequence;
    private final Logger log;
    private boolean reported;

    /** {@code consequence} : ce que l'utilisateur perd, pour la console (« son catalogue est ignoré »). */
    Guard(String plugin, String consequence, Logger log) {
        this.plugin = plugin;
        this.consequence = consequence;
        this.log = log;
    }

    <T> T call(Supplier<T> action, T fallback) {
        try {
            return action.get();
        } catch (RuntimeException | LinkageError e) {
            if (!reported) {
                reported = true;
                log.log(Level.WARNING, "Erreur de l'intégration " + plugin + " (sa version a peut-être changé) : "
                        + consequence + ".", e);
            }
            return fallback;
        }
    }
}
