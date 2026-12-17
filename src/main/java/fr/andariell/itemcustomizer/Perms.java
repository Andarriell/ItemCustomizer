package fr.andariell.itemcustomizer;

import fr.andariell.itemcustomizer.text.Msg;
import org.bukkit.command.CommandSender;

/**
 * Les quatre permissions du plugin, chacune comprenant la précédente (déclarées dans plugin.yml, ce que vérifie
 * PluginResourcesTest). Une permission a pu être retirée entre-temps : les menus la revérifient à chaque clic, et
 * chaque action au moment d'agir.
 */
public final class Perms {

    /** La seule ouverte aux joueurs : sans elle, les items qu'on leur donne n'ont aucun pouvoir. */
    public static final String UTILISER = "itemcustomizer.utiliser";
    /**
     * Distribuer ce qui est prêt : bibliothèque (prendre, donner) et /ic info. Sans elle la commande n'existe pas
     * (plugin.yml). Les items qui lancent des commandes restent au staff : les donner, c'est pouvoir les lancer.
     */
    public static final String ANIMATEUR = "itemcustomizer.animateur";
    /**
     * Créer et modifier : items, bibliothèque, éditions limitées, recettes. Y compris les commandes dans les items,
     * parmi celles que config.yml permet (AllowedCommands) : cette liste ne se change pas en jeu.
     */
    public static final String STAFF = "itemcustomizer.staff";
    /** Ce qui ne se rattrape pas, ou touche tout le plugin : supprimer de la bibliothèque, /ic reload. */
    public static final String ADMIN = "itemcustomizer.admin";

    private Perms() {
    }

    /** A-t-il cette permission ? Sinon, le lui dit. */
    public static boolean check(CommandSender s, String perm, Msg msg) {
        if (s.hasPermission(perm)) return true;
        msg.send(s, "<red>Il te manque la permission <white><perm></white>.", Msg.ph("perm", perm));
        return false;
    }
}
