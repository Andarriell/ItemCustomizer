package fr.andariell.itemcustomizer.library;

import fr.andariell.itemcustomizer.Perms;
import fr.andariell.itemcustomizer.action.ActionSigner;
import fr.andariell.itemcustomizer.action.ActionStore;
import fr.andariell.itemcustomizer.action.ItemBehavior;
import fr.andariell.itemcustomizer.integration.ItemOrigins;
import fr.andariell.itemcustomizer.text.ItemText;
import fr.andariell.itemcustomizer.text.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Actions sur la bibliothèque, communes aux commandes et au menu : chacune revérifie la permission (une
 * commande et un bouton de menu passent par la même porte). Renvoient true si l'action a eu lieu.
 * <p>
 * Toute copie sortie de la bibliothèque (don ou copie du staff) est comptée, personnalisée ({joueur}, {date},
 * {numero}, {max}) et certifiée : sinon le staff pourrait contourner une édition limitée en se servant lui-même.
 */
public final class LibraryActions {

    /** Permission de Minecraft pour les sélecteurs (@p, @a[distance=..20]...). */
    private static final String SELECTORS = "minecraft.command.selector";

    /** Exemplaires numérotés : chacun est unique et occupe une case, donc au plus un inventaire plein. */
    public static final int MAX_NUMBERED = 36;

    private final ItemLibrary library;
    private final Msg msg;
    /** Clé du serveur pour les certificats ; null si illisible (les items partent alors sans certificat). */
    private final ActionSigner signer;
    private final ActionStore powers;
    private final Supplier<DateTimeFormatter> dateFormat;

    public LibraryActions(ItemLibrary library, Msg msg, ActionSigner signer, ActionStore powers,
                          Supplier<DateTimeFormatter> dateFormat) {
        this.library = library;
        this.msg = msg;
        this.signer = signer;
        this.powers = powers;
        this.dateFormat = dateFormat;
    }

    public ItemLibrary library() {
        return library;
    }

    public ActionSigner signer() {
        return signer;
    }

    public DateTimeFormatter dateFormat() {
        return dateFormat.get();
    }

    private boolean allowed(CommandSender s, String perm) {
        return Perms.check(s, perm, msg);
    }

    /**
     * Peut-il prendre ou donner cet item ? Celui qui lance des commandes reste au staff : le donner à quelqu'un, ou à
     * soi-même, c'est pouvoir les lancer.
     */
    public boolean canHandOut(CommandSender s, ItemLibrary.Entry e) {
        if (s.hasPermission(Perms.STAFF)) return true;
        ItemBehavior b = powers.behavior(e.item());
        return b == null || !b.hasCommands();
    }

    /** {@link #canHandOut}, en expliquant un refus. */
    public boolean checkHandOut(CommandSender s, ItemLibrary.Entry e) {
        if (canHandOut(s, e)) return true;
        msg.send(s, "<red>« <id> » lance des commandes : pour le prendre ou le donner, il faut la permission <white>"
                + Perms.STAFF + "</white>.", Msg.ph("id", e.id()));
        return false;
    }

    private boolean writable(CommandSender s) {
        if (!library.isBroken()) return true;
        msg.send(s, "<red>bibliotheque.yml n'a pas pu être lu : la bibliothèque est en lecture seule pour ne pas "
                + "l'écraser. Corrige le fichier (voir la console) puis " + msg.command() + " reload.");
        return false;
    }

    private ItemLibrary.Entry find(CommandSender s, String rawId) {
        String id = ItemLibrary.normalize(rawId);
        ItemLibrary.Entry e = id == null ? null : library.get(id);
        if (e == null) msg.send(s, "<red>Aucun item « <id> » dans la bibliothèque.", Msg.ph("id", String.valueOf(rawId)));
        return e;
    }

    /** Identifiant libre proposé pour cet item, tiré de son nom (voir {@link ItemLibrary#suggestId}). */
    public String suggestId(ItemStack item) {
        Component name = ItemText.name(item.getItemMeta());
        return library.suggestId(name == null ? "" : ItemText.plain(name), item.getType().getKey().getKey());
    }

    /** Enregistre l'item tenu en main ; un identifiant déjà pris n'est remplacé qu'avec {@code replace}. */
    public boolean save(Player p, String rawId, boolean replace) {
        return save(p, p.getInventory().getItemInMainHand(), rawId, replace);
    }

    /** Enregistre {@code held} (l'item en cours d'édition, vérifié par l'appelant). */
    public boolean save(Player p, ItemStack held, String rawId, boolean replace) {
        if (!allowed(p, Perms.STAFF) || !writable(p)) return false;
        String id = ItemLibrary.normalize(rawId);
        if (id == null) {
            msg.send(p, "<red>Identifiant invalide : 1 à 32 caractères parmi <white>a-z 0-9 _ -</white> (ex. epee_feu).");
            return false;
        }
        if (held == null || held.getType().isAir()) {
            msg.send(p, "<red>Prends en main l'item à enregistrer.");
            return false;
        }
        if (library.get(id) != null && !replace) {
            msg.send(p, "<red>« <id> » existe déjà. <gray>Pour le remplacer : <white>" + msg.command()
                    + " sauver <id> remplacer", Msg.ph("id", id));
            return false;
        }
        library.put(id, held, p.getName());
        msg.send(p, "<green>Item enregistré dans la bibliothèque sous « <id> ».", Msg.ph("id", id));
        markCopies(p, id);
        return true;
    }

    /**
     * Remplace l'item enregistré sous {@code rawId} par sa version modifiée (brouillon ouvert depuis la
     * bibliothèque). Le compteur de copies et la limite d'édition sont gardés ; les exemplaires déjà donnés sont des
     * items à part, ils ne changent pas.
     */
    public boolean update(Player p, ItemStack edited, String rawId) {
        if (!allowed(p, Perms.STAFF) || !writable(p)) return false;
        String id = ItemLibrary.normalize(rawId);
        ItemLibrary.Entry e = id == null ? null : library.get(id);
        if (e == null) {
            msg.send(p, "<red>« <id> » n'est plus dans la bibliothèque (supprimé entre-temps). <gray>Clic droit : "
                    + "l'enregistrer comme nouvel item.", Msg.ph("id", String.valueOf(rawId)));
            return false;
        }
        if (edited == null || edited.isEmpty()) return false;
        if (edited.isSimilar(e.item())) {
            msg.send(p, "<gray>Aucune modification à enregistrer dans « <id> ».", Msg.ph("id", e.id()));
            return false;
        }
        library.put(e.id(), edited, p.getName());
        msg.send(p, "<green>« <id> » mis à jour : les prochains dons utiliseront cette version."
                + (e.distributed() > 0 ? " <gray>Les " + e.distributed() + " exemplaire(s) déjà donné(s) ne changent pas." : ""),
                Msg.ph("id", e.id()));
        markCopies(p, e.id());
        return true;
    }

    /**
     * Pose l'identifiant sur les exemplaires identiques que le joueur a sur lui. Pris avant l'enregistrement, ils ne
     * l'ont pas : le pack de ressources ne les reconnaît pas, et un objet resterait sans texture à côté d'un autre,
     * pareil, qui l'a. Rien d'autre ne change : ni comptés ni certifiés, ils n'entrent pas dans une édition limitée.
     * Jamais un item ordinaire (il ne s'empilerait plus avec les autres) ni celui d'un autre plugin.
     */
    private void markCopies(Player p, String id) {
        ItemStack saved = library.get(id).item(), mine = draftCopy(p, saved);
        PlayerInventory inv = p.getInventory();
        int count = 0;
        for (int slot = 0; slot < inv.getSize(); slot++) {
            ItemStack item = inv.getItem(slot);
            if (!ItemOrigins.madeHere(item) || ItemLibrary.idOf(item) != null) continue;
            ItemStack marked = ItemLibrary.marked(item, id);
            if (!marked.isSimilar(saved) && !marked.isSimilar(mine)) continue;
            inv.setItem(slot, marked);
            count += marked.getAmount();
        }
        if (count > 0) {
            msg.send(p, "<gray>Identifiant posé aussi sur <white>" + count + "</white> exemplaire(s) identique(s) de ton "
                    + "inventaire, hors compteur et sans certificat.");
        }
    }

    /** Item que {@code s} peut supprimer, ou null (avec un message) : à lire pour demander confirmation avant {@link #delete}. */
    public ItemLibrary.Entry deletable(CommandSender s, String rawId) {
        return allowed(s, Perms.ADMIN) && writable(s) ? find(s, rawId) : null;
    }

    /** Supprime sans rien demander : la confirmation est l'affaire de l'appelant. */
    public boolean delete(CommandSender s, String rawId) {
        ItemLibrary.Entry e = deletable(s, rawId);
        if (e == null) return false;
        library.remove(e.id());
        msg.send(s, "<green>« <id> » retiré de la bibliothèque.", Msg.ph("id", e.id()));
        return true;
    }

    /** Édition limitée : {@code limit} exemplaires au plus (0 = illimitée). */
    public boolean setLimit(CommandSender s, String rawId, int limit) {
        if (!allowed(s, Perms.STAFF) || !writable(s)) return false;
        ItemLibrary.Entry e = find(s, rawId);
        if (e == null) return false;
        if (limit < 0 || limit > ItemLibrary.MAX_LIMIT) {
            msg.send(s, "<red>Limite de 1 à " + ItemLibrary.MAX_LIMIT + " exemplaires (ou « illimitee »).");
            return false;
        }
        library.setLimit(e.id(), limit);
        if (limit == 0) {
            msg.send(s, "<green>« <id> » : édition illimitée.", Msg.ph("id", e.id()));
        } else {
            msg.send(s, "<green>« <id> » : édition limitée à <white>" + limit + "</white> exemplaire(s) ("
                    + e.distributed() + " déjà distribué(s)).", Msg.ph("id", e.id()));
            if (e.distributed() >= limit) msg.send(s, "<gray>L'édition est déjà épuisée : plus aucune copie ne sortira.");
        }
        return true;
    }

    /** Marque l'item « ingrédient de brassage » (reconnu par le chaudron, voir IngredientTag) ou retire la marque. */
    public boolean setIngredient(CommandSender s, String rawId, boolean on) {
        if (!allowed(s, Perms.STAFF) || !writable(s)) return false;
        ItemLibrary.Entry e = find(s, rawId);
        if (e == null) return false;
        library.setIngredient(e.id(), on);
        return true;
    }

    /**
     * Copie d'un brouillon pour celui qui le crée : {joueur} et {date} sont remplacés comme au don. {numero} et {max}
     * restent : ils n'ont de valeur que pour un item de la bibliothèque, dont les exemplaires sont comptés.
     */
    public ItemStack draftCopy(Player p, ItemStack draft) {
        return Gifts.personalize(draft, Map.of(
                Gifts.PLAYER, p.getName(),
                Gifts.DATE, dateFormat.get().format(LocalDateTime.now())));
    }

    /** Donne au joueur l'item qu'il vient de créer dans un menu, et le lui dit. */
    public void receive(Player p, ItemStack item, int amount) {
        int dropped = give(p, item, amount);
        msg.send(p, "<green>Reçu : <white>" + amount + " × </white><item>" + droppedNote(dropped),
                Msg.ph("item", item.effectiveName()));
    }

    /** Copie pour soi-même (staff qui prépare des items). */
    public boolean take(Player p, String rawId, int amount) {
        if (!allowed(p, Perms.ANIMATEUR) || !writable(p)) return false;
        ItemLibrary.Entry e = find(p, rawId);
        if (e == null || !checkHandOut(p, e) || !checkAmount(p, e, amount, 1)) return false;
        int dropped = deliver(e, List.of(p), amount);
        msg.send(p, "<green>Reçu : <white>" + amount + " × </white><item>" + droppedNote(dropped),
                Msg.ph("item", e.item().effectiveName()));
        return true;
    }

    /**
     * Don à un joueur, ou à plusieurs avec un sélecteur (@a, @a[distance=..20]...), aussi depuis la console ou un
     * bloc de commande (pour d'autres plugins, des quêtes, des événements).
     */
    public boolean giveTo(CommandSender s, String target, String rawId, int amount) {
        if (!allowed(s, Perms.ANIMATEUR) || !writable(s)) return false;
        List<Player> to = targets(s, target);
        if (to == null) return false;
        ItemLibrary.Entry e = find(s, rawId);
        if (e == null || !checkHandOut(s, e) || !checkAmount(s, e, amount, to.size())) return false;
        given(s, to, e.item(), amount, deliver(e, to, amount));
        return true;
    }

    /**
     * Don d'un item préparé dans un menu (papier de recette...), hors bibliothèque : ni compté, ni certifié. Mêmes
     * cibles que {@link #giveTo} ; chacun en reçoit un.
     */
    public boolean giveItem(CommandSender s, String target, ItemStack item) {
        if (!allowed(s, Perms.STAFF)) return false;
        List<Player> to = targets(s, target);
        if (to == null) return false;
        int dropped = 0;
        for (Player p : to) dropped += give(p, item, 1);
        given(s, to, item, 1, dropped);
        return true;
    }

    private void given(CommandSender s, List<Player> to, ItemStack item, int amount, int dropped) {
        String who = to.size() == 1 ? "<white>" + Msg.escape(to.getFirst().getName()) + "</white>" : "<white>" + to.size() + " joueurs</white>";
        msg.send(s, "<green>Donné à " + who + " : " + amount + " × <item>" + droppedNote(dropped),
                Msg.ph("item", item.effectiveName()));
    }

    /** Joueurs visés : un pseudo (connecté) ou un sélecteur ; null (avec un message) si personne ne correspond. */
    private List<Player> targets(CommandSender s, String target) {
        if (!target.startsWith("@")) {
            Player p = Bukkit.getPlayerExact(target);
            if (p == null) msg.send(s, "<red>Joueur « <p> » introuvable (il doit être connecté).", Msg.ph("p", target));
            return p == null ? null : List.of(p);
        }
        List<Player> out = new ArrayList<>();
        if (target.equals("@a")) {
            out.addAll(Bukkit.getOnlinePlayers()); // sans passer par Minecraft, qui réserve les sélecteurs aux op
        } else {
            try {
                for (Entity en : Bukkit.selectEntities(s, target)) if (en instanceof Player p) out.add(p);
            } catch (IllegalArgumentException ex) {
                msg.send(s, s.hasPermission(SELECTORS) ? "<red>Sélecteur invalide : <white><sel>"
                        : "<red>Minecraft réserve <white><sel></white> à ceux qui ont <white>" + SELECTORS
                        + "</white> : <gray>donne un pseudo, ou <white>@a</white> pour tout le monde.", Msg.ph("sel", target));
                return null;
            }
        }
        if (out.isEmpty()) msg.send(s, "<red>Aucun joueur ne correspond à <white><sel></white>.", Msg.ph("sel", target));
        return out.isEmpty() ? null : out;
    }

    /** Quantité maximale par joueur : 36 exemplaires numérotés, sinon 36 piles (un inventaire plein). */
    public static int maxAmount(ItemStack item) {
        return Gifts.numbered(item) ? MAX_NUMBERED : item.getMaxStackSize() * 36;
    }

    private boolean checkAmount(CommandSender s, ItemLibrary.Entry e, int amount, int players) {
        int max = maxAmount(e.item());
        if (amount < 1 || amount > max) {
            msg.send(s, "<red>Quantité de 1 à " + max + " pour cet item" + (max == MAX_NUMBERED ? " (numéroté)." : "."));
            return false;
        }
        long total = (long) amount * players;
        if (total > e.remaining()) {
            msg.send(s, "<red>Édition limitée : il reste <white>" + e.remaining() + "</white> exemplaire(s) sur "
                    + e.limit() + ", il en faudrait " + total + ".");
            return false;
        }
        return true;
    }

    /**
     * Sort les copies, personnalisées et certifiées, puis les compte. Un item numéroté est donné exemplaire par
     * exemplaire (chacun a son numéro), les autres par piles. Renvoie le nombre d'items tombés au sol.
     */
    private int deliver(ItemLibrary.Entry e, List<Player> to, int amount) {
        boolean numbered = Gifts.numbered(e.item());
        String shownDate = dateFormat.get().format(LocalDateTime.now());
        String isoDate = LocalDate.now().toString();
        String max = e.limit() > 0 ? String.valueOf(e.limit()) : "∞";
        int next = e.distributed() + 1, dropped = 0;
        for (Player p : to) {
            if (numbered) {
                for (int i = 0; i < amount; i++, next++) {
                    dropped += give(p, copy(e, p, shownDate, isoDate, max, next), 1);
                }
            } else {
                dropped += give(p, copy(e, p, shownDate, isoDate, max, 0), amount);
            }
        }
        library.recordGiven(e.id(), amount * to.size());
        return dropped;
    }

    private ItemStack copy(ItemLibrary.Entry e, Player p, String shownDate, String isoDate, String max, int number) {
        ItemStack it = Gifts.personalize(e.item(), Map.of(
                Gifts.PLAYER, p.getName(),
                Gifts.DATE, shownDate,
                Gifts.NUMBER, number > 0 ? String.valueOf(number) : "",
                Gifts.MAX, max));
        // Un item enregistré depuis la main a pu garder les marques de l'exemplaire d'où il vient.
        Certificate.strip(it);
        IngredientTag.strip(it);
        if (e.ingredient()) IngredientTag.write(it, e.id(), signer);
        if (certified(e)) {
            Certificate.write(it, new Certificate(e.id(), p.getName(), isoDate, number), signer);
        }
        return it;
    }

    /**
     * Les exemplaires de cet item portent-ils un certificat ? Pas un ingrédient : le pseudo et la date du certificat
     * l'empêcheraient de s'empiler avec ceux des autres jours, sa marque signée suffit à prouver d'où il vient. Sauf
     * s'il est personnalisé : il ne s'empile déjà pas.
     */
    public static boolean certified(ItemLibrary.Entry e) {
        return !e.ingredient() || Gifts.personalized(e.item());
    }

    private static String droppedNote(int dropped) {
        return dropped > 0 ? " <gray>(" + dropped + " au sol, inventaire plein)" : "";
    }

    /**
     * Donne {@code amount} copies par piles ; ce qui ne rentre pas tombe aux pieds du joueur, réservé à lui (les
     * autres ne peuvent pas le ramasser). Renvoie le nombre d'items tombés au sol.
     */
    public static int give(Player p, ItemStack template, int amount) {
        int max = template.getMaxStackSize();
        int dropped = 0;
        for (int left = amount; left > 0; left -= max) {
            for (ItemStack rest : p.getInventory().addItem(template.asQuantity(Math.min(left, max))).values()) {
                p.getWorld().dropItem(p.getLocation(), rest, item -> item.setOwner(p.getUniqueId()));
                dropped += rest.getAmount();
            }
        }
        return dropped;
    }
}
