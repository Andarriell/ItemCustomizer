package fr.andariell.itemcustomizer;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.PluginIdentifiableCommand;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.function.Function;

/**
 * Nom sous lequel notre commande répond sur ce serveur. Un autre plugin peut avoir pris /ic (CMI en a fait un
 * raccourci, activé d'origine) : y envoyer le staff lancerait la commande de l'autre plugin. Relu à chaque fois, car
 * ces raccourcis s'installent après nous et se règlent en cours de route.
 */
final class CommandName {

    /** Du plus court au plus sûr : le dernier est le nom déclaré dans plugin.yml. */
    private static final List<String> NAMES = List.of("ic", "icustom", "itemcustomizer");

    private CommandName() {
    }

    static String current(Plugin ours) {
        return pick(name -> owner(name) == ours);
    }

    static String pick(Function<String, Boolean> isOurs) {
        for (String name : NAMES) if (isOurs.apply(name)) return name;
        return "itemcustomizer:itemcustomizer"; // forme complète, qu'aucun autre plugin ne peut prendre
    }

    /** « /icustom (/ic est pris par CMI) ». À appeler une fois tous les plugins démarrés. */
    static String describe(Plugin ours) {
        String name = current(ours);
        String shortest = NAMES.getFirst();
        return "/" + name + (name.equals(shortest) ? "" : " (/" + shortest + " est pris par " + holder(shortest) + ")");
    }

    private static Plugin owner(String name) {
        return Bukkit.getCommandMap().getCommand(name) instanceof PluginIdentifiableCommand c ? c.getPlugin() : null;
    }

    private static String holder(String name) {
        Plugin plugin = owner(name);
        if (plugin != null) return plugin.getName();
        Command c = Bukkit.getCommandMap().getCommand(name);
        try {
            if (c != null) return JavaPlugin.getProvidingPlugin(c.getClass()).getName(); // raccourcis de CMI
        } catch (IllegalArgumentException | IllegalStateException e) {
            // commande du serveur lui-même
        }
        return "une autre commande";
    }
}
