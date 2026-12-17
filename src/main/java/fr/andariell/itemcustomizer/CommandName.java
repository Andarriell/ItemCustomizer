package fr.andariell.itemcustomizer;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginIdentifiableCommand;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.function.Predicate;

/**
 * Nom de commande à afficher dans les menus et les messages.
 *
 * <p>Le raccourci /ic marche sur la plupart des serveurs mais n'est jamais proposé : CMI en fait un des siens (activé
 * d'origine) et l'attrape quand un joueur le tape, même quand le serveur nous l'a attribué. Rien ne permet de le savoir
 * d'ici, et y envoyer l'équipe lui donnerait « You don't have permission! ».
 */
final class CommandName {

    /** Du plus court au plus sûr : le dernier est le nom déclaré dans plugin.yml. */
    private static final List<String> NAMES = List.of("icustom", "itemcustomizer");

    private CommandName() {
    }

    /** Relu à chaque fois : un autre plugin peut prendre un nom après notre démarrage. */
    static String current(Plugin ours) {
        return pick(name -> Bukkit.getCommandMap().getCommand(name) instanceof PluginIdentifiableCommand c
                && c.getPlugin() == ours);
    }

    static String pick(Predicate<String> isOurs) {
        for (String name : NAMES) if (isOurs.test(name)) return name;
        return "itemcustomizer:itemcustomizer"; // forme complète, qu'aucun autre plugin ne peut prendre
    }
}
