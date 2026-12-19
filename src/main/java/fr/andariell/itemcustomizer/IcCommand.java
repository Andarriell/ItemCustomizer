package fr.andariell.itemcustomizer;

import fr.andariell.itemcustomizer.action.ActionListener;
import fr.andariell.itemcustomizer.action.ActionStore;
import fr.andariell.itemcustomizer.action.ItemBehavior;
import fr.andariell.itemcustomizer.edit.HeldItem;
import fr.andariell.itemcustomizer.edit.TextEditor;
import fr.andariell.itemcustomizer.edit.Values;
import fr.andariell.itemcustomizer.gui.CreativeMenu;
import fr.andariell.itemcustomizer.gui.HomeMenu;
import fr.andariell.itemcustomizer.gui.HubMenu;
import fr.andariell.itemcustomizer.gui.LibraryDeleteMenu;
import fr.andariell.itemcustomizer.gui.LibraryMenu;
import fr.andariell.itemcustomizer.gui.RecipeListMenu;
import fr.andariell.itemcustomizer.integration.ItemOrigins;
import fr.andariell.itemcustomizer.library.Certificate;
import fr.andariell.itemcustomizer.library.IngredientTag;
import fr.andariell.itemcustomizer.library.ItemLibrary;
import fr.andariell.itemcustomizer.library.LibraryActions;
import fr.andariell.itemcustomizer.library.Souvenirs;
import fr.andariell.itemcustomizer.text.ItemText;
import fr.andariell.itemcustomizer.text.Msg;
import fr.andariell.itemcustomizer.text.TextSource;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * /ic : éditeur en menu, et équivalents en commande (/ic nom, /ic lore ...) pour aller vite ou pour les items qu'on
 * prépare en série. Le serveur la refuse sans {@link Perms#ANIMATEUR} (plugin.yml) ; {@link #required} dit ce que
 * chaque sous-commande demande en plus.
 */
final class IcCommand implements TabExecutor {

    private static final List<String> LORE_ACTIONS = List.of("ajouter", "inserer", "modifier", "retirer", "vider");

    private final ItemCustomizerPlugin plugin;
    private final Msg msg;

    IcCommand(ItemCustomizerPlugin plugin) {
        this.plugin = plugin;
        this.msg = plugin.msg();
    }

    /** Permission de chaque sous-commande, aussi pour l'aide et la complétion : on ne propose que ce qui marchera. */
    private static String required(String sub) {
        return switch (sub) {
            case "creer", "nom", "lore", "sauver", "edition", "recettes" -> Perms.STAFF;
            case "supprimer", "reload" -> Perms.ADMIN;
            default -> Perms.ANIMATEUR; // menu, biblio, prendre, donner, liste, info, aide
        };
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             @NotNull String[] args) {
        String sub = args.length == 0 ? "menu" : args[0].toLowerCase(Locale.ROOT);
        if (!Perms.check(sender, required(sub), msg)) return true;
        LibraryActions library = plugin.library();
        switch (sub) {
            case "aide", "help" -> help(sender, label);
            case "reload" -> {
                plugin.reload();
                msg.send(sender, "<green>config.yml, creation.yml, recherche.yml, raretes.yml, "
                        + (plugin.integrations().brewingOffered() ? "recettes-en-test.yml " : "") + "et bibliotheque.yml rechargés.");
            }
            case "donner", "give" -> {
                if (args.length < 3) {
                    msg.send(sender, "<red>Usage : /" + Msg.escape(label) + " donner \\<joueur|@a> \\<id> [quantité]");
                    return true;
                }
                library.giveTo(sender, args[1], args[2], amount(args, 3));
            }
            case "supprimer" -> {
                if (args.length < 2) {
                    msg.send(sender, "<red>Usage : /" + Msg.escape(label) + " supprimer \\<id>");
                    return true;
                }
                // La console et les blocs de commande n'ont pas de menu : pour eux, l'identifiant écrit suffit.
                if (sender instanceof Player p) {
                    LibraryDeleteMenu.open(plugin, p, args[1], p::closeInventory, p::closeInventory);
                } else {
                    library.delete(sender, args[1]);
                }
            }
            case "edition" -> {
                if (args.length < 3) {
                    msg.send(sender, "<red>Usage : /" + Msg.escape(label) + " edition \\<id> \\<nombre|illimitee>");
                    return true;
                }
                int limit = args[2].equalsIgnoreCase("illimitee") ? 0 : amount(args, 2);
                library.setLimit(sender, args[1], limit);
            }
            case "liste" -> list(sender);
            case "menu", "creer", "nom", "lore", "biblio", "recettes", "sauver", "prendre", "info" -> {
                if (!(sender instanceof Player p)) {
                    msg.send(sender, "<red>Commande réservée aux joueurs.");
                    return true;
                }
                playerCommand(p, sub, args, label);
            }
            default -> msg.send(sender, "<red>Sous-commande inconnue. <gray>/" + Msg.escape(label) + " aide");
        }
        return true;
    }

    private void playerCommand(Player p, String sub, String[] args, String label) {
        LibraryActions library = plugin.library();
        switch (sub) {
            case "menu" -> {
                // Avec un item en main : l'éditeur. Sans : l'accueil. Un animateur ne modifie rien : pour lui, la
                // bibliothèque.
                if (!p.hasPermission(Perms.STAFF)) LibraryMenu.open(plugin, p);
                else if (!p.getInventory().getItemInMainHand().getType().isAir()) HubMenu.open(plugin, p);
                else HomeMenu.open(plugin, p);
            }
            case "creer" -> {
                if (args.length < 2) CreativeMenu.open(plugin, p, (Runnable) null);
                else CreativeMenu.open(plugin, p, join(args, 1));
            }
            case "info" -> info(p);
            case "biblio" -> LibraryMenu.open(plugin, p);
            case "recettes" -> RecipeListMenu.open(plugin, p, null);
            case "sauver" -> {
                if (args.length < 2) {
                    msg.send(p, "<red>Usage : /" + Msg.escape(label) + " sauver \\<id> [remplacer]");
                    return;
                }
                library.save(p, args[1], args.length >= 3 && args[2].equalsIgnoreCase("remplacer"));
            }
            case "prendre" -> {
                if (args.length < 2) {
                    msg.send(p, "<red>Usage : /" + Msg.escape(label) + " prendre \\<id> [quantité]");
                    return;
                }
                library.take(p, args[1], amount(args, 2));
            }
            default -> { // nom, lore
                HeldItem target = HeldItem.of(p);
                if (target == null) {
                    msg.send(p, "<red>Prends en main l'item à modifier.");
                    return;
                }
                if (sub.equals("nom")) rename(p, target, join(args, 1));
                else lore(p, target, args, label);
            }
        }
    }

    /** Quantité lue dans args[index] (1 par défaut) ; -1 si ce n'est pas un nombre (refusé avec un message). */
    private static int amount(String[] args, int index) {
        if (args.length <= index) return 1;
        try {
            return Integer.parseInt(args[index]);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Ce que l'item en main a de particulier : authenticité (certificat), exemplaire, protections, pouvoirs. */
    private void info(Player p) {
        ItemStack item = p.getInventory().getItemInMainHand();
        if (item.getType().isAir()) {
            msg.send(p, "<red>Prends en main l'item à consulter.");
            return;
        }
        msg.send(p, "<gold>Item : <item>", Msg.ph("item", item.effectiveName()));
        ItemOrigins.Origin origin = plugin.origins().of(item);
        if (origin != null) {
            p.sendMessage(Msg.parse("<gray>Fabriqué par : <white><o></white>" + (origin.plugin() == null
                    ? " <red>(plugin absent de ce serveur)" : ""), Msg.ph("o", origin.label())));
        }
        plugin.integrations().describe(item).forEach(p::sendMessage);
        Souvenirs.Drunk drunk = Souvenirs.drunk(item);
        if (drunk != null) {
            p.sendMessage(Msg.parse("<gray>Bouteille souvenir : bue par <white><p></white> le <white><d></white>.",
                    Msg.ph("p", drunk.player()), Msg.ph("d", formatDate(drunk.date()))));
        } else if (Souvenirs.applies(item) && Souvenirs.enabled(item)) {
            p.sendMessage(Msg.parse("<gray>Une fois bue, laisse une bouteille souvenir."));
        }
        LibraryActions library = plugin.library();
        String ingredient = IngredientTag.read(item, library.signer());
        if (ingredient != null) {
            p.sendMessage(Msg.parse("<green>✔ Ingrédient de brassage authentique <gray>: <white><id></white>"
                    + (library.library().isIngredient(ingredient) ? "" : " <red>(il n'est plus utilisé comme ingrédient)"),
                    Msg.ph("id", ingredient)));
        }
        Certificate.Read cert = Certificate.read(item, library.signer());
        switch (cert.status()) {
            case VALID -> {
                Certificate c = cert.certificate();
                ItemLibrary.Entry e = library.library().get(c.id());
                String number = c.number() <= 0 ? "" : " <gray>— exemplaire <white>n°" + c.number()
                        + (e != null && e.limit() > 0 ? "/" + e.limit() : "") + "</white>";
                p.sendMessage(Msg.parse("<green>✔ Authentique <gray>: <white><id></white>, remis à <white><to></white> le "
                                + "<white><date></white>" + number,
                        Msg.ph("id", c.id()), Msg.ph("to", c.player()), Msg.ph("date", formatDate(c.date()))));
            }
            case INVALID -> p.sendMessage(Msg.parse("<red>✘ Certificat non reconnu <gray>: copie fabriquée (créatif, "
                    + "éditeur) ou venue d'un autre serveur."));
            case NONE -> {
                if (ingredient == null) {
                    p.sendMessage(Msg.parse("<gray>Pas de certificat (item qui ne vient pas d'un don de la bibliothèque)."));
                }
            }
        }
        ActionStore.Read read = plugin.actions().store().read(item);
        if (read.status() == ActionStore.Status.INVALID) {
            p.sendMessage(Msg.parse("<red>Pouvoirs non reconnus par ce serveur : ils sont ignorés."));
        } else if (read.status() == ActionStore.Status.VALID) {
            ItemBehavior b = read.behavior();
            List<String> protections = new ArrayList<>();
            for (ItemBehavior.Protection pr : ItemBehavior.Protection.values()) {
                if (b.protections().contains(pr)) protections.add(pr.label);
            }
            if (!protections.isEmpty()) {
                p.sendMessage(Msg.parse("<gray>Protections : <white><list>", Msg.ph("list", String.join(", ", protections))));
            }
            if (!b.passives().isEmpty()) p.sendMessage(Msg.parse("<gray>Effets passifs : <white>" + b.passives().size()));
            if (!b.actions().isEmpty()) actionsInfo(p, item, b);
            for (ItemBehavior.Action a : plugin.actions().allowed().refused(b.actions())) {
                p.sendMessage(Msg.parse("<red>" + a.trigger().label + " : ne fait rien, <why>.",
                        Msg.ph("why", plugin.actions().allowed().problem(a))));
            }
            if (!p.hasPermission(Perms.UTILISER)) {
                p.sendMessage(Msg.parse("<red>Il te manque la permission <white>" + Perms.UTILISER
                        + "</white> : ses pouvoirs ne marchent pas pour toi."));
            }
        } else {
            p.sendMessage(Msg.parse("<gray>Aucun pouvoir : un clic avec ne déclenche rien de spécial."));
        }
    }

    /** De quoi comprendre un item « qui ne fait rien » : ce qui le déclenche, et s'il est en recharge pour ce joueur. */
    private static void actionsInfo(Player p, ItemStack item, ItemBehavior b) {
        for (ItemBehavior.Trigger t : ItemBehavior.Trigger.values()) {
            int count = b.actions(t).size();
            if (count > 0) p.sendMessage(Msg.parse("<gray>" + t.label + " : <white>" + count + " action(s)"));
        }
        if (b.maxUses() > 0) {
            p.sendMessage(Msg.parse("<gray>Utilisations : <white>" + ActionStore.usesLeft(item, b) + "/" + b.maxUses()));
        }
        if (b.cooldown() > 0) {
            double left = ActionListener.rechargeLeft(p, b);
            p.sendMessage(Msg.parse("<gray>Recharge : <white>" + Values.time(b.cooldown()) + "</white>, " + (left > 0
                    ? "<red>encore " + Values.time(Math.ceil(left)) + " à attendre" : "<green>prêt")));
        }
        if (ActionListener.isTrial(p)) {
            p.sendMessage(Msg.parse("<dark_gray>En créatif, l'équipe l'essaie sans recharge ni utilisation décomptée."));
        }
    }

    /** Date ISO d'un certificat, affichée au format de config.yml (telle quelle si ce format exige une heure). */
    private String formatDate(String iso) {
        try {
            return plugin.library().dateFormat().format(LocalDate.parse(iso));
        } catch (DateTimeException e) {
            return iso;
        }
    }

    private void list(CommandSender s) {
        var ids = plugin.library().library().ids();
        if (ids.isEmpty()) {
            msg.send(s, "<gray>La bibliothèque est vide. <yellow>" + msg.command() + " sauver \\<id>");
            return;
        }
        msg.send(s, "<gold>Bibliothèque (" + ids.size() + ") : <white><ids>", Msg.ph("ids", String.join(", ", ids)));
    }

    private void help(CommandSender to, String label) {
        String l = "/" + Msg.escape(label);
        msg.send(to, "<gold>ItemCustomizer — personnalisation d'items :");
        List<String> lines = new ArrayList<>(List.of(
                " creer [item] <gray>— crée un item de zéro (sans item : sélecteur façon créatif ; sinon son ID, ou une recherche)",
                " nom [texte] <gray>— renomme (sans texte : nom d'origine)",
                " lore <gray>— affiche le nom et la description (clic pour modifier)",
                " lore ajouter [texte] <gray>— ligne à la fin (sans texte : vide)",
                " lore inserer \\<n> [texte] <gray>— ligne avant la ligne n",
                " lore modifier \\<n> \\<texte> <gray>— remplace la ligne n",
                " lore retirer \\<n> <gray>/ <yellow>lore vider",
                " biblio <gray>— bibliothèque d'items en menu",
                " sauver \\<id> [remplacer] <gray>— enregistre l'item en main",
                " prendre \\<id> [quantité] <gray>— pour soi-même",
                " liste <gray>— identifiants de la bibliothèque",
                " donner \\<joueur|@a> \\<id> [quantité] <gray>— aussi depuis la console",
                " edition \\<id> \\<nombre|illimitee> <gray>— édition limitée (exemplaires numérotés avec {numero})",
                " supprimer \\<id> <gray>— retire de la bibliothèque (confirmation demandée)",
                " reload <gray>— recharge la config, la liste de création, les mots de la recherche, la charte de rareté et la bibliothèque"));
        if (plugin.recipes().brewery() != null) {
            lines.add(" recettes <gray>— recettes de TheBrewingProject en menu (créer, modifier, appliquer)");
        }
        lines.add(" info <gray>— authenticité et protections de l'item en main");
        lines.removeIf(line -> !to.hasPermission(required(line.strip().split(" ")[0])));
        boolean staff = to.hasPermission(Perms.STAFF);
        if (staff) lines.addFirst(" <gray>— éditeur en menu de l'item en main (sans item : accueil)");
        for (String line : lines) to.sendMessage(Msg.parse("<yellow>" + l + line));
        if (staff) to.sendMessage(Msg.parse("<gray>Couleurs : <white>\\<red>\\<bold>Texte</white>, "
                + "<white>\\<gradient:red:gold>Texte</white> ou <white>&c&lTexte"));
    }

    private void rename(Player p, HeldItem target, String text) {
        if (!plugin.texts().setName(target, text)) return;
        if (text.isBlank()) msg.send(p, "<green>Nom retiré : l'item reprend son nom d'origine.");
        else msg.send(p, "<green>Item renommé : <n>", Msg.ph("n", ItemText.parse(text)));
    }

    /** /ic lore [ajouter | inserer | modifier | retirer | vider] ... */
    private void lore(Player p, HeldItem target, String[] args, String label) {
        TextEditor texts = plugin.texts();
        String action = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        String l = "/" + label + " lore ";
        boolean ok = switch (action) {
            case "" -> true; // simple affichage
            case "ajouter" -> texts.addLine(target, -1, join(args, 2));
            case "inserer" -> {
                int line = line(p, args, l + "inserer <n> [texte]");
                yield line >= 0 && texts.addLine(target, line, join(args, 3));
            }
            case "modifier" -> {
                int line = line(p, args, l + "modifier <n> <texte>");
                yield line >= 0 && texts.setLine(target, line, join(args, 3));
            }
            case "retirer" -> {
                int line = line(p, args, l + "retirer <n>");
                yield line >= 0 && texts.removeLine(target, line);
            }
            case "vider" -> texts.clearLore(target);
            default -> {
                msg.send(p, "<red>Usage : " + Msg.escape(l) + "[ajouter | inserer | modifier | retirer | vider]");
                yield false;
            }
        };
        if (ok) show(p, target, label);
    }

    /** Numéro de ligne (à partir de 1) lu dans args[2], converti en index ; -1 avec un message si invalide. */
    private int line(Player p, String[] args, String usage) {
        int n;
        try {
            n = args.length >= 3 ? Integer.parseInt(args[2]) : -1;
        } catch (NumberFormatException e) {
            n = -1;
        }
        if (n < 1) {
            msg.send(p, "<red>Usage : " + Msg.escape(usage) + " <gray>(numéro de ligne à partir de 1)");
            return -1;
        }
        return n - 1;
    }

    /** Nom et description, chaque texte cliquable pour préparer sa commande de modification dans le chat. */
    private void show(Player p, HeldItem target, String label) {
        ItemStack item = target.current();
        if (item == null) return;
        ItemMeta meta = item.getItemMeta();
        String base = "/" + label + " ";
        Component name = ItemText.name(meta);
        msg.send(p, "<gold>Nom : <n>", Msg.ph("n", name == null
                ? Component.text("(nom d'origine)", NamedTextColor.DARK_GRAY)
                : editLink(name, base + "nom ", TextEditor.editableName(item))));
        List<Component> lore = ItemText.lore(meta);
        if (lore.isEmpty()) {
            msg.send(p, "<gray>Pas de description. <yellow>" + Msg.escape(base) + "lore ajouter \\<texte>");
            return;
        }
        msg.send(p, "<gold>Description <gray>(" + lore.size() + " ligne(s), clic sur une ligne pour la modifier) :");
        for (int i = 0; i < lore.size(); i++) {
            Component line = ItemText.isBlank(lore.get(i)) ? Component.text("(ligne vide)", NamedTextColor.DARK_GRAY)
                    : lore.get(i);
            p.sendMessage(Component.text("  " + (i + 1) + ". ", NamedTextColor.DARK_GRAY).append(
                    editLink(line, base + "lore modifier " + (i + 1) + " ", TextEditor.editableLine(item, i))));
        }
    }

    /** Texte cliquable qui écrit la commande de modification dans le chat, si elle tient dans la zone de saisie. */
    private static Component editLink(Component shown, String command, String current) {
        String full = command + (current == null ? "" : current);
        if (full.length() > TextSource.CHAT_MAX) return shown;
        return shown.clickEvent(ClickEvent.suggestCommand(full))
                .hoverEvent(HoverEvent.showText(Component.text("Clic : modifier ce texte", NamedTextColor.GRAY)));
    }

    private static String join(String[] args, int from) {
        return from >= args.length ? "" : String.join(" ", Arrays.copyOfRange(args, from, args.length));
    }

    // ------------------------------------------------------------------ autocomplétion

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias,
                                      @NotNull String[] args) {
        List<String> options = new ArrayList<>();
        Player player = sender instanceof Player p ? p : null;
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (args.length > 1 && !sender.hasPermission(required(sub))) return List.of();
        if (args.length == 1) {
            if (player != null) {
                options.addAll(List.of("menu", "creer", "nom", "lore", "biblio", "sauver", "prendre", "info"));
                if (plugin.recipes().brewery() != null) options.add("recettes");
            }
            options.addAll(List.of("donner", "liste", "edition", "supprimer", "aide", "reload"));
            options.removeIf(o -> !sender.hasPermission(required(o)));
        } else if (player != null && sub.equals("lore")) {
            if (args.length == 2) {
                options.addAll(LORE_ACTIONS);
            } else if (args.length == 3 && List.of("inserer", "modifier", "retirer").contains(args[1].toLowerCase(Locale.ROOT))) {
                ItemStack item = player.getInventory().getItemInMainHand();
                int size = item.getType().isAir() ? 0 : ItemText.lore(item.getItemMeta()).size();
                for (int i = 1; i <= size; i++) options.add(String.valueOf(i));
            }
        } else if (player != null && args.length == 2 && sub.equals("creer")) {
            // Déjà filtrés : « mace » doit aussi proposer minecraft:mace, comme les commandes du jeu.
            return plugin.catalog().complete(args[1].toLowerCase(Locale.ROOT), player.getWorld());
        } else if (args.length == 2 && List.of("prendre", "supprimer", "sauver", "edition").contains(sub)) {
            options.addAll(plugin.library().library().ids());
        } else if (args.length == 3 && sub.equals("sauver")) {
            options.add("remplacer");
        } else if (args.length == 3 && sub.equals("edition")) {
            options.addAll(List.of("illimitee", "10", "50", "100"));
        } else if (args.length == 2 && sub.equals("donner")) {
            options.add("@a");
            Bukkit.getOnlinePlayers().forEach(p -> options.add(p.getName()));
        } else if (args.length == 3 && sub.equals("donner")) {
            options.addAll(plugin.library().library().ids());
        }
        String typed = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(typed)).toList();
    }
}
