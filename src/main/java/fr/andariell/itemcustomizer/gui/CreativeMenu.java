package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.Perms;
import fr.andariell.itemcustomizer.edit.DraftItem;
import fr.andariell.itemcustomizer.edit.HeldItem;
import fr.andariell.itemcustomizer.pack.MenuButton;
import fr.andariell.itemcustomizer.search.ItemSearch;
import fr.andariell.itemcustomizer.text.ItemText;
import fr.andariell.itemcustomizer.text.Msg;
import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ItemType;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * « Créer un objet » : choix de l'item de base façon menu créatif (onglets en haut, recherche en bas), sans avoir
 * l'item en main. Les onglets montrent la liste choisie dans creation.yml, la recherche va dans tout Minecraft (voir
 * ItemCatalog). Le choix démarre un brouillon (voir DraftItem) et ouvre l'éditeur dessus. Le même sélecteur sert aussi à
 * choisir un item dont on veut l'apparence ({@link #choose}). Les icônes sont des copies affichées : MenuListener annule
 * tous les clics, rien ne peut être pris directement.
 */
public final class CreativeMenu implements Menu {

    private static final int FIRST = 9, PER_PAGE = 36;
    private static final int PREV = 45, LIBRARY = 46, SEARCH = 47, RECIPES = 48, BACK = 49, PLUGINS = 50, HELD = 51,
            NEXT = 53;
    /** Délai pour confirmer le remplacement d'un brouillon déjà personnalisé (second clic). */
    private static final long CONFIRM_MS = 5000;

    private final ItemCustomizerPlugin plugin;
    private final Player player;
    /** « Retour » (menu d'où l'on vient) ; null : le bouton ferme le menu. */
    private final Runnable onBack;
    private final MenuLook look;
    private final Inventory inv;
    /** Non null : mode « choisir un item » (pas de brouillon). */
    private final Consumer<ItemType> chooser;
    /** Onglet ouvert (index dans ItemCatalog#tabs). */
    private int tab;
    /** Non null : la page affiche les résultats de cette recherche au lieu d'un onglet, refaite à chaque affichage. */
    private String query;
    /** Items affichés (la liste filtrée au dernier affichage, dans l'ordre des cases). */
    private List<ItemCatalog.Entry> shown = List.of();
    private int page;
    private ItemType pendingReplace;
    private long pendingReplaceAt;

    private CreativeMenu(ItemCustomizerPlugin plugin, Player player, String title, Consumer<ItemType> chooser,
                         Runnable onBack) {
        this.plugin = plugin;
        this.player = player;
        this.chooser = chooser;
        this.onBack = onBack;
        this.look = MenuLook.of(player);
        this.inv = look.inventory(this, 54, Msg.parse(title));
    }

    /** Ouvre le sélecteur ; {@code onBack} : action du bouton « Retour » (null : « Fermer »). */
    public static void open(ItemCustomizerPlugin plugin, Player player, Runnable onBack) {
        if (!plugin.editor().allowed(player)) return;
        new CreativeMenu(plugin, player, "<dark_aqua><bold>Créer un objet", null, onBack).open();
    }

    /**
     * « /icustom creer ... » : un identifiant exact ouvre l'éditeur dessus, autre chose lance la recherche. Un brouillon déjà
     * personnalisé n'est pas remplacé pour autant : l'item est alors montré, à cliquer pour confirmer.
     */
    public static void open(ItemCustomizerPlugin plugin, Player player, String text) {
        if (!plugin.editor().allowed(player)) return;
        CreativeMenu menu = new CreativeMenu(plugin, player, "<dark_aqua><bold>Créer un objet", null, null);
        ItemCatalog.Entry exact = plugin.catalog().exact(text, player.getWorld());
        if (exact == null) {
            SearchDialog.search(plugin, player, text, menu::show);
        } else {
            menu.query = exact.id();
            if (!menu.pick(exact.type())) menu.open();
        }
    }

    /** Choix d'un item de la même liste, sans créer de brouillon (pour prendre son apparence, par exemple). */
    static void choose(ItemCustomizerPlugin plugin, Player player, String title, Consumer<ItemType> onPick,
                       Runnable onBack) {
        new CreativeMenu(plugin, player, title, onPick, onBack).open();
    }

    private void open() {
        render();
        player.openInventory(inv);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inv;
    }

    private void render() {
        inv.clear();
        ItemCatalog catalog = plugin.catalog(); // relu à chaque affichage : /ic reload a pu le changer
        List<ItemCatalog.Tab> tabs = catalog.tabs();
        tab = Math.clamp(tab, 0, Math.max(0, tabs.size() - 1));
        ItemCatalog.Found found = query == null ? null : catalog.search(query, player.getWorld());
        shown = found != null ? found.items() : catalog.items(tab, player.getWorld());
        int pages = Math.max(1, (shown.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.clamp(page, 0, pages - 1);

        for (int i = 0; i < FIRST; i++) {
            inv.setItem(i, i < tabs.size() ? tabIcon(i, tabs.get(i), catalog) : look.filler());
        }
        for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < shown.size(); i++) {
            inv.setItem(FIRST + i, icon(shown.get(page * PER_PAGE + i)));
        }
        if (tabs.isEmpty() && found == null) {
            inv.setItem(22, Icons.of(Material.BARRIER, "<red><bold>Aucun item proposé",
                    "<gray>La liste se règle dans",
                    "<white>plugins/ItemCustomizer/creation.yml",
                    "<gray>(voir la console au démarrage).",
                    "<gray>Puis <white>" + plugin.msg().command() + " reload</white>.",
                    "<gray>La recherche marche quand même."));
        }
        for (int i = FIRST + PER_PAGE; i < 54; i++) inv.setItem(i, look.filler());

        if (page > 0) inv.setItem(PREV, Icons.of(Material.ARROW, "<yellow>« Page précédente"));
        if (page < pages - 1) inv.setItem(NEXT, Icons.of(Material.ARROW, "<yellow>Page suivante »"));
        if (chooser == null) {
            inv.setItem(LIBRARY, Icons.of(Material.BOOKSHELF, "<gold><bold>Bibliothèque",
                    "<gray>Items déjà enregistrés.", "", "<yellow>Clic : ouvrir"));
        }
        inv.setItem(SEARCH, Icons.glow(searchIcon(found), found != null));
        ItemStack plugins = chooser == null ? PluginItemsMenu.accessIcon(plugin) : null;
        if (plugins != null) inv.setItem(PLUGINS, plugins);
        ItemStack recipes = chooser == null ? RecipeListMenu.accessIcon(plugin, player) : null;
        if (recipes != null) inv.setItem(RECIPES, recipes);
        inv.setItem(BACK, onBack != null
                ? Icons.of(Material.ARROW, "<yellow>« Retour", "<dark_gray>Page " + (page + 1) + "/" + pages)
                : Icons.of(Material.BARRIER, "<red>Fermer", "<dark_gray>Page " + (page + 1) + "/" + pages));
        if (chooser == null) inv.setItem(HELD, heldIcon());
        ItemStack resume = chooser == null ? ResumeButton.icon(plugin, player) : null;
        if (resume != null) inv.setItem(ResumeButton.SLOT, resume);
    }

    /** La boussole ; {@code found} : recherche affichée, ou null. */
    private static ItemStack searchIcon(ItemCatalog.Found found) {
        List<Component> lore = new ArrayList<>();
        if (found == null) {
            lore.add(Msg.item("<gray>Dans tout Minecraft : un nom, un ID, un groupe."));
            lore.add(Msg.item("<white>épée en diamant</white><gray>, <white>minecraft:mace</white>, <white>#swords"));
            lore.add(Component.empty());
            lore.add(Msg.item("<yellow>Clic : chercher"));
        } else {
            ItemSearch.Result result = found.result();
            lore.add(Msg.item("<gray>Recherche : <white><q>", Msg.ph("q", result.text())));
            lore.add(Msg.item(switch (result.kind()) {
                case EXACT -> "<gray>ID exact";
                case GROUP -> "<gray>" + found.items().size() + " item(s) dans ce groupe";
                default -> "<gray>" + found.items().size() + " résultat(s), dont " + found.listed() + " de la liste, en premier";
            }));
            if (result.kind() == ItemSearch.Kind.WORDS) {
                result.notes().stream().limit(5).forEach(note -> lore.add(Msg.item("<dark_gray>Compris : <n>", Msg.ph("n", note))));
            }
            lore.add(Component.empty());
            lore.add(Msg.item("<yellow>Clic : nouvelle recherche"));
            lore.add(Msg.item("<yellow>Un onglet en haut : quitter la recherche"));
        }
        return Icons.of(Material.COMPASS, Msg.item("<gold><bold>Rechercher"), lore);
    }

    /** Suite d'une recherche ; null : « Annuler », le menu revient comme il était. */
    private void show(ItemCatalog.Found found) {
        if (found != null) {
            query = found.result().text();
            page = 0;
            pendingReplace = null;
        }
        if (player.hasPermission(Perms.STAFF)) open();
    }

    /** Case « Item en main » : partir de l'item que le joueur tient au lieu d'en choisir un dans la liste. */
    private ItemStack heldIcon() {
        HeldItem held = HeldItem.of(player);
        if (held == null) {
            return Icons.of(Material.GRAY_DYE, "<dark_gray><bold>Item en main",
                    "<dark_gray>Tu n'as rien en main. Avec un item, cette",
                    "<dark_gray>case ouvre l'éditeur dessus.");
        }
        ItemStack it = MenuButton.mark(Icons.bare(held.current().asOne()));
        it.editMeta(meta -> {
            meta.displayName(Msg.item("<gold><bold>Item en main :</bold> <white><n>", Msg.ph("n", held.current().effectiveName()))
                    .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(Msg.item("<gray>Modifie directement l'item que tu tiens."), Component.empty(),
                    Msg.item("<yellow>Clic : ouvrir l'éditeur")));
        });
        return it;
    }

    /** Icône d'onglet : l'item choisi dans creation.yml, sans ses lignes de caractéristiques (dégâts, effets...). */
    private ItemStack tabIcon(int index, ItemCatalog.Tab t, ItemCatalog catalog) {
        boolean open = query == null && index == tab;
        int count = catalog.items(index, player.getWorld()).size();
        ItemStack it = MenuButton.mark(Icons.bare(t.icon().createItemStack()));
        it.editMeta(meta -> {
            meta.displayName(Msg.item(open ? "<green><bold><n>" : "<gold><n>", Msg.ph("n", ItemText.parse(t.name())))
                    .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(Msg.item("<gray>" + count + " item(s)"), Component.empty(),
                    Msg.item(open ? "<green>Onglet ouvert" : "<yellow>Clic : ouvrir")));
        });
        return Icons.glow(it, open);
    }

    /** L'item tel que le jeu le crée (nom traduit par le client), avec son identifiant et l'instruction. */
    private ItemStack icon(ItemCatalog.Entry e) {
        ItemStack it = MenuButton.mark(e.type().createItemStack());
        boolean confirm = e.type().equals(pendingReplace);
        it.editMeta(meta -> meta.lore(List.of(
                Msg.item("<dark_gray><id>", Msg.ph("id", e.id())),
                confirm ? Msg.item("<red><bold>Clique à nouveau : remplace ton brouillon")
                        : Msg.item(chooser != null ? "<yellow>Clic : choisir celui-ci"
                        : "<yellow>Clic : créer un objet à partir de celui-ci"))));
        if (confirm) it.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        return it;
    }

    @Override
    public void onClick(int slot, ClickType click) {
        if (slot < FIRST) {
            if (slot < plugin.catalog().tabs().size()) {
                tab = slot;
                query = null;
                page = 0;
                pendingReplace = null;
                render();
            }
            return;
        }
        if (slot < FIRST + PER_PAGE) {
            int index = page * PER_PAGE + slot - FIRST;
            if (index < shown.size()) {
                if (chooser != null) chooser.accept(shown.get(index).type());
                else pick(shown.get(index).type());
            }
            return;
        }
        switch (slot) {
            case PREV -> {
                page--;
                render();
            }
            case NEXT -> {
                page++;
                render();
            }
            case SEARCH -> SearchDialog.open(plugin, player, this::show);
            case PLUGINS -> {
                if (chooser == null && !plugin.integrations().available().isEmpty()) {
                    PluginItemsMenu.open(plugin, player, this::open);
                }
            }
            case LIBRARY -> {
                if (chooser == null) LibraryMenu.open(plugin, player, this::open);
            }
            case RECIPES -> {
                if (chooser == null && RecipeListMenu.accessIcon(plugin, player) != null) {
                    RecipeListMenu.access(plugin, player, this::open, click);
                }
            }
            case HELD -> {
                if (chooser == null && HeldItem.of(player) != null) HubMenu.open(plugin, player);
            }
            case BACK -> {
                if (onBack != null) onBack.run();
                else player.closeInventory();
            }
            case ResumeButton.SLOT -> {
                if (chooser == null) ResumeButton.open(plugin, player);
            }
            default -> {
            }
        }
    }

    /**
     * Démarre un brouillon sur cet item et ouvre l'éditeur ; un brouillon déjà personnalisé n'est remplacé qu'au second clic.
     * Renvoie false si ce second clic est attendu.
     */
    private boolean pick(ItemType type) {
        if (!plugin.editor().allowed(player)) return true;
        DraftItem current = plugin.drafts().get(player);
        long now = System.currentTimeMillis();
        boolean confirmed = type.equals(pendingReplace) && now - pendingReplaceAt <= CONFIRM_MS;
        if (current != null && current.isCustomized() && !confirmed) {
            pendingReplace = type;
            pendingReplaceAt = now;
            ResumeButton.warnReplace(plugin, current);
            render();
            return false;
        }
        DraftItem draft = plugin.drafts().create(player, type.createItemStack());
        new HubMenu(plugin, draft).open();
        return true;
    }
}
