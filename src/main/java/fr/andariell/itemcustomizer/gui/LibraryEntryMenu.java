package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.Perms;
import fr.andariell.itemcustomizer.edit.DraftItem;
import fr.andariell.itemcustomizer.integration.BrewingIngredients;
import fr.andariell.itemcustomizer.library.Gifts;
import fr.andariell.itemcustomizer.library.ItemLibrary;
import fr.andariell.itemcustomizer.library.LibraryActions;
import fr.andariell.itemcustomizer.text.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Fiche d'un item de la bibliothèque : chaque action a son bouton (modifier, prendre, donner, édition limitée,
 * ingrédient de brassage, supprimer), au lieu de raccourcis à retenir. Seules celles que le joueur a le droit de faire
 * sont montrées. Chaque clic relit l'item : un autre membre du staff a pu le modifier ou le supprimer entre-temps. Les
 * permissions sont revérifiées par LibraryActions.
 */
final class LibraryEntryMenu implements Menu {

    private static final int PREVIEW = 4, EDIT = 20, TAKE = 22, GIVE = 24, LIMIT = 30, BREWING = 31, DELETE = 32, BACK = 36,
            RESUME = 43, CLOSE = 44, SIZE = 45;
    /** Délai pour confirmer le remplacement d'un brouillon (second clic). */
    private static final long CONFIRM_MS = 5000;

    private final ItemCustomizerPlugin plugin;
    private final Player player;
    private final String id;
    /** La bibliothèque d'où l'on vient, rouverte telle qu'on l'a laissée (page, catégorie). */
    private final LibraryMenu library;
    private final MenuLook look;
    private final Inventory inv;
    /** Moment du premier clic sur « Modifier », s'il faut confirmer (0 : rien en attente). */
    private long editAskedAt;

    LibraryEntryMenu(ItemCustomizerPlugin plugin, Player player, String id, LibraryMenu library) {
        this.plugin = plugin;
        this.player = player;
        this.id = id;
        this.library = library;
        this.look = MenuLook.of(player);
        this.inv = look.inventory(this, SIZE, Msg.parse("<dark_aqua><bold>Bibliothèque : <id>", Msg.ph("id", id)));
    }

    void open() {
        plugin.chat().cancel(player);
        ItemLibrary.Entry e = entry();
        if (e == null) {
            gone();
            return;
        }
        render(e);
        player.openInventory(inv);
    }

    @Override
    public String permission() {
        return Perms.ANIMATEUR;
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inv;
    }

    private ItemLibrary.Entry entry() {
        return plugin.library().library().get(id);
    }

    /** L'item n'est plus dans la bibliothèque : on le dit et on y retourne. */
    private void gone() {
        plugin.msg().send(player, "<red>« <id> » n'est plus dans la bibliothèque.", Msg.ph("id", id));
        library.open();
    }

    /** Le joueur a-t-il le droit de se servir de cette case ? Sinon elle reste vide. */
    private boolean offered(int slot) {
        return switch (slot) {
            case EDIT, LIMIT, BREWING -> player.hasPermission(Perms.STAFF);
            case DELETE -> player.hasPermission(Perms.ADMIN);
            default -> true;
        };
    }

    private boolean editPending() {
        return editAskedAt != 0 && System.currentTimeMillis() - editAskedAt <= CONFIRM_MS;
    }

    private void render(ItemLibrary.Entry e) {
        inv.clear();
        for (int i = 0; i < SIZE; i++) inv.setItem(i, look.filler());
        inv.setItem(PREVIEW, LibraryMenu.display(plugin, e, plugin.origins().of(e.item()), List.of()));

        boolean confirm = editPending();
        inv.setItem(EDIT, Icons.glow(Icons.of(Material.ANVIL, "<gold><bold>Modifier",
                "<gray>Ouvre l'éditeur sur un brouillon de",
                "<gray>cet item ; « Mettre à jour » le",
                "<gray>remplace ensuite dans la bibliothèque.",
                "<dark_gray>Compteur et limite d'édition gardés,",
                "<dark_gray>exemplaires déjà donnés inchangés.",
                "",
                confirm ? "<red><bold>Clique à nouveau : remplace ton brouillon" : "<yellow>Clic : modifier"),
                confirm));

        boolean numbered = Gifts.numbered(e.item());
        String counted = LibraryActions.certified(e) ? "<dark_gray>Compté et certifié."
                : "<dark_gray>Compté, sans certificat : il s'empile.";
        String remaining = stock(e);
        boolean reserved = !plugin.library().canHandOut(player, e);
        inv.setItem(TAKE, reserved ? reservedIcon("Prendre") : numbered
                ? Icons.of(Material.CHEST, "<green><bold>Prendre un exemplaire", remaining,
                "<dark_gray>Numéroté, compté et certifié.", "", "<yellow>Clic : en prendre 1")
                : Icons.of(Material.CHEST, "<green><bold>Prendre", remaining,
                counted, "", "<yellow>Clic : en prendre 1",
                "<yellow>Maj + clic : en prendre une pile"));
        inv.setItem(GIVE, reserved ? reservedIcon("Donner") : Icons.of(Material.PLAYER_HEAD, "<aqua><bold>Donner à un joueur",
                "<gray>Un joueur connecté ou tous,",
                "<gray>puis la quantité.", "", "<yellow>Clic : choisir"));
        inv.setItem(LIMIT, Icons.of(Material.PAPER, "<gold><bold>Édition limitée",
                e.limit() > 0 ? "<gray>Limitée à <white>" + e.limit() + "</white> exemplaire(s)" : "<gray>Illimitée",
                "<gray>Déjà distribués : <white>" + e.distributed(), "", "<yellow>Clic : régler"));
        List<String> recipes = plugin.integrations().recipesUsing(id);
        if (brewingOffered()) inv.setItem(BREWING, brewingButton(e, recipes));
        inv.setItem(DELETE, Icons.of(Material.LAVA_BUCKET, "<red><bold>Supprimer",
                "<gray>Retire l'item de la bibliothèque.",
                "<dark_gray>Les exemplaires donnés restent",
                "<dark_gray>chez les joueurs.", "",
                "<yellow>Clic : supprimer (à confirmer)"));
        for (int slot : new int[]{EDIT, LIMIT, BREWING, DELETE}) if (!offered(slot)) inv.setItem(slot, look.filler());
        inv.setItem(BACK, Icons.of(Material.ARROW, "<yellow>« Retour à la bibliothèque"));
        inv.setItem(CLOSE, Icons.of(Material.BARRIER, "<red>Fermer"));
        ItemStack resume = ResumeButton.icon(plugin, player);
        if (resume != null) inv.setItem(RESUME, resume);
    }

    /** À la place de « Prendre » et « Donner » quand l'item lance des commandes (voir LibraryActions#canHandOut). */
    private static ItemStack reservedIcon(String name) {
        return Icons.of(Material.GRAY_DYE, "<dark_gray><bold>" + name,
                "<red>Cet item lance des commandes : il faut", "<red>la permission <white>" + Perms.STAFF);
    }

    /** Ce qu'il reste à distribuer, pour les cases qui en prennent un exemplaire. */
    static String stock(ItemLibrary.Entry e) {
        return e.limit() > 0 ? "<gray>Reste : <white>" + e.remaining() + "/" + e.limit() : "<gray>Édition illimitée";
    }

    private boolean brewingOffered() {
        return plugin.integrations().brewingOffered() && plugin.integrations().ingredients().declared();
    }

    /** Bouton « Ingrédient de brassage » : l'état, le nom à écrire dans une recette et celles qui l'utilisent. */
    private ItemStack brewingButton(ItemLibrary.Entry e, List<String> recipes) {
        String problem = BrewingIngredients.problem(e.item());
        if (problem != null && !e.ingredient()) {
            return Icons.of(Material.GRAY_DYE, "<dark_gray><bold>Ingrédient de brassage", problem);
        }
        List<String> lore = new ArrayList<>(List.of(
                "<gray>Utilisable dans les recettes de",
                "<gray>TheBrewingProject. Le chaudron exige cet",
                "<gray>item précis : un item ordinaire du même",
                "<gray>type, ou une imitation, ne compte pas.",
                "<dark_gray>« Pas un ingrédient » continue de bloquer",
                "<dark_gray>le craft et le four, pas le brassage."));
        if (Gifts.personalized(e.item())) {
            lore.add("<gold>Son texte change à chaque don ({joueur},");
            lore.add("<gold>{date}...) : il ne s'empilera pas.");
        }
        if (plugin.library().signer() == null) {
            lore.add("<red>Clé du serveur illisible (voir la console) :");
            lore.add("<red>le chaudron ne le reconnaîtra pas.");
        }
        lore.add("");
        lore.add("<gray>Actuel : " + (e.ingredient() ? "<green>oui" : "<red>non"));
        if (e.ingredient()) lore.add("<gray>Dans une recette : <white>" + BrewingIngredients.key(id));
        if (plugin.recipes().brewery() != null) {
            lore.add("<gray>Pour l'y mettre : <white>" + plugin.msg().command() + " recettes<gray>, case");
            lore.add("<gray>« Ingrédients » sous l'étape.");
        }
        if (!recipes.isEmpty()) {
            lore.add(e.ingredient() ? "<gray>Utilisé par :" : "<red>Recettes qui l'attendent :");
            addRecipes(lore, recipes);
        }
        lore.add("");
        lore.add("<yellow>Clic gauche <gray>: activer / désactiver");
        if (e.ingredient()) lore.add("<yellow>Clic droit <gray>: copier ce nom");
        return Icons.glow(Icons.of(Material.BREWING_STAND, "<light_purple><bold>Ingrédient de brassage", lore),
                e.ingredient());
    }

    /** Ajoute à une description les premières recettes de la liste, et le nombre des autres. */
    static void addRecipes(List<String> lore, List<String> recipes) {
        int shown = Math.min(recipes.size(), 5);
        for (String r : recipes.subList(0, shown)) lore.add("<white>  " + Msg.escape(r));
        if (recipes.size() > shown) lore.add("<dark_gray>  ... et " + (recipes.size() - shown) + " autre(s)");
    }

    private void brewing(ItemLibrary.Entry e, ClickType click) {
        if (!brewingOffered()) return;
        if (click.isRightClick()) {
            if (!e.ingredient()) return;
            String key = BrewingIngredients.key(id);
            player.sendMessage(Msg.parse("<gray>Nom de l'ingrédient : ").append(Component.text(key, NamedTextColor.WHITE)
                    .clickEvent(ClickEvent.copyToClipboard(key))
                    .hoverEvent(HoverEvent.showText(Component.text("Clic : copier", NamedTextColor.GRAY)))));
            return;
        }
        if (!e.ingredient() && BrewingIngredients.problem(e.item()) != null) return;
        if (plugin.library().setIngredient(player, id, !e.ingredient())) refresh();
    }

    @Override
    public void onClick(int slot, ClickType click) {
        if (slot == BACK) {
            library.open();
            return;
        }
        if (slot == RESUME) {
            ResumeButton.open(plugin, player);
            return;
        }
        if (slot == CLOSE) {
            player.closeInventory();
            return;
        }
        if (!offered(slot)) return;
        ItemLibrary.Entry e = entry();
        if (e == null) {
            gone();
            return;
        }
        LibraryActions actions = plugin.library();
        switch (slot) {
            case EDIT -> edit(e);
            case TAKE -> {
                boolean stack = click.isShiftClick() && !Gifts.numbered(e.item());
                actions.take(player, id, stack ? e.item().getMaxStackSize() : 1);
                refresh();
            }
            case GIVE -> library.give(e, this::open);
            case LIMIT -> library.adjustLimit(e, this::open);
            case BREWING -> brewing(e, click);
            case DELETE -> LibraryDeleteMenu.open(plugin, player, id, this::open, library::open);
            default -> {
            }
        }
    }

    /** Réaffiche la fiche (l'item a pu changer : compteur, limite...), ou retourne à la bibliothèque s'il a disparu. */
    private void refresh() {
        ItemLibrary.Entry e = entry();
        if (e == null) gone();
        else render(e);
    }

    /**
     * Ouvre l'éditeur sur un brouillon lié à cet item. Un brouillon en cours avec des changements non enregistrés
     * n'est remplacé qu'au second clic.
     */
    private void edit(ItemLibrary.Entry e) {
        DraftItem current = plugin.drafts().get(player);
        if (current != null && current.isCustomized() && !editPending()) {
            editAskedAt = System.currentTimeMillis();
            ResumeButton.warnReplace(plugin, current);
            render(e);
            return;
        }
        editAskedAt = 0;
        DraftItem draft = plugin.drafts().create(player, e.item(), e.id());
        new HubMenu(plugin, draft).open();
    }
}
