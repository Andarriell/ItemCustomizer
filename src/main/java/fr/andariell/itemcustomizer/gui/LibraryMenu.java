package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.Perms;
import fr.andariell.itemcustomizer.action.ActionStore;
import fr.andariell.itemcustomizer.integration.ItemOrigins;
import fr.andariell.itemcustomizer.library.Gifts;
import fr.andariell.itemcustomizer.library.ItemLibrary;
import fr.andariell.itemcustomizer.library.LibraryActions;
import fr.andariell.itemcustomizer.library.Souvenirs;
import fr.andariell.itemcustomizer.text.ItemText;
import fr.andariell.itemcustomizer.text.Msg;
import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Bibliothèque en menu : prendre une copie, donner à un joueur, supprimer (voir LibraryDeleteMenu), enregistrer l'item en
 * main, et filtrer par catégorie (plugin d'origine des items, voir ItemOrigins). Les items affichés sont des copies :
 * tous les clics sont annulés par MenuListener.
 */
public final class LibraryMenu implements Menu {

    private static final int PER_PAGE = 45, PREV = 45, BACK = 46, SAVE = 47, DELETE = 48, INFO = 49, CATEGORY = 50, CLOSE = 51,
            NEXT = 53;
    /** Catégorie des items sans plugin d'origine (créés ici ou vanilla). */
    private static final String OWN = "";
    /** Catégories listées au plus dans la description du bouton. */
    private static final int MAX_LISTED = 12;

    private final ItemCustomizerPlugin plugin;
    private final Player player;
    private final MenuLook look;
    private final Inventory inv;
    /** Identifiants affichés, dans l'ordre des cases (la bibliothèque a pu changer depuis l'affichage). */
    private final List<String> shown = new ArrayList<>();
    private int page;
    /** Catégorie affichée : null = toutes, {@link #OWN} = sans plugin d'origine, sinon le nom du plugin. */
    private String category;
    /** Catégories présentes au dernier affichage (dans l'ordre du bouton) et leur nombre d'items. */
    private Map<String, Integer> categories = Map.of();
    /** Case « Supprimer un item » cliquée : le prochain item choisi est celui à supprimer. */
    private boolean deleting;

    /** Menu d'où l'on vient (bouton « Retour ») ; null quand la bibliothèque est ouverte par commande. */
    private final Runnable onBack;

    private LibraryMenu(ItemCustomizerPlugin plugin, Player player, Runnable onBack) {
        this.plugin = plugin;
        this.player = player;
        this.onBack = onBack;
        this.look = MenuLook.of(player);
        this.inv = look.inventory(this, 54, Msg.parse("<dark_aqua><bold>Bibliothèque d'items"));
    }

    public static void open(ItemCustomizerPlugin plugin, Player player) {
        open(plugin, player, null);
    }

    /** {@code onBack} : rouvre le menu d'où l'on vient (null : pas de bouton « Retour »). */
    public static void open(ItemCustomizerPlugin plugin, Player player, Runnable onBack) {
        if (!Perms.check(player, Perms.ANIMATEUR, plugin.msg())) return;
        new LibraryMenu(plugin, player, onBack).open();
    }

    /** Rouvre la bibliothèque telle qu'on l'a laissée (page, catégorie). */
    void open() {
        plugin.chat().cancel(player);
        render();
        player.openInventory(inv);
    }

    private boolean canEdit() {
        return player.hasPermission(Perms.STAFF);
    }

    private boolean canDelete() {
        return player.hasPermission(Perms.ADMIN);
    }

    private LibraryActions actions() {
        return plugin.library();
    }

    @Override
    public String permission() {
        return Perms.ANIMATEUR;
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inv;
    }

    private void render() {
        inv.clear();
        shown.clear();
        // Catégories relues à chaque affichage : un item a pu être ajouté, un plugin retiré.
        Map<String, Integer> counts = new TreeMap<>(String.CASE_INSENSITIVE_ORDER); // OWN ("") en premier
        Map<String, ItemOrigins.Origin> origins = new HashMap<>();
        List<ItemLibrary.Entry> all = new ArrayList<>();
        for (ItemLibrary.Entry e : actions().library().entries().values()) {
            ItemOrigins.Origin o = plugin.origins().of(e.item());
            if (o != null) origins.put(e.id(), o);
            String c = o == null ? OWN : o.label();
            counts.merge(c, 1, Integer::sum);
            if (category == null || category.equals(c)) all.add(e);
        }
        categories = counts;
        if (category != null && !counts.containsKey(category)) { // plus aucun item de cette catégorie
            category = null;
            render();
            return;
        }
        if (all.isEmpty() || !canDelete()) deleting = false; // plus rien à choisir, ou plus le droit
        int pages = Math.max(1, (all.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.min(page, pages - 1);
        for (int i = 0; i < PER_PAGE && page * PER_PAGE + i < all.size(); i++) {
            ItemLibrary.Entry e = all.get(page * PER_PAGE + i);
            shown.add(e.id());
            inv.setItem(i, display(plugin, e, origins.get(e.id()), hints(e)));
        }
        ItemStack filler = deleting ? Icons.of(Material.RED_STAINED_GLASS_PANE, "<red>Choisis l'item à supprimer") : look.filler();
        for (int i = PER_PAGE; i < 54; i++) inv.setItem(i, filler);
        if (page > 0) inv.setItem(PREV, Icons.of(Material.ARROW, "<yellow>« Page précédente"));
        if (page < pages - 1) inv.setItem(NEXT, Icons.of(Material.ARROW, "<yellow>Page suivante »"));
        ItemStack held = player.getInventory().getItemInMainHand();
        if (canEdit()) inv.setItem(SAVE, held.getType().isAir()
                ? Icons.of(Material.WRITABLE_BOOK, "<white><bold>Enregistrer l'item en main", "<dark_gray>Prends un item en main.")
                : Icons.of(Material.WRITABLE_BOOK, "<white><bold>Enregistrer l'item en main",
                "<yellow>Clic gauche <gray>: enregistrer sous",
                "<white>" + Msg.escape(actions().suggestId(held)),
                "<yellow>Clic droit <gray>: autre identifiant (chat)"));
        if (!all.isEmpty() && canDelete()) inv.setItem(DELETE, deleteButton());
        inv.setItem(INFO, Icons.of(Material.BOOK, "<gold><bold>Bibliothèque",
                "<gray>" + all.size() + " item(s)" + (category != null ? " dans cette catégorie" : "")
                        + " — page " + (page + 1) + "/" + pages,
                actions().library().isBroken() ? "<red>Lecture seule : fichier illisible." : "",
                "<gray>Donner depuis la console ou un autre",
                "<gray>plugin : <white>" + plugin.msg().command() + " donner <joueur|@a> <id>",
                "",
                "<gray>Dans le nom et la description :",
                "<white>{joueur} {date} {numero} {max}",
                "<gray>sont remplacés au moment du don."));
        inv.setItem(CATEGORY, categoryButton());
        if (onBack != null) inv.setItem(BACK, Icons.of(Material.ARROW, "<yellow>« Retour"));
        inv.setItem(CLOSE, Icons.of(Material.BARRIER, "<red>Fermer"));
        ItemStack resume = ResumeButton.icon(plugin, player);
        if (resume != null) inv.setItem(ResumeButton.SLOT, resume);
    }

    private ItemStack deleteButton() {
        return deleting
                ? Icons.glow(Icons.of(Material.LAVA_BUCKET, "<red><bold>Choisis l'item à supprimer",
                "<gray>Clique sur l'item, au-dessus. Il faudra",
                "<gray>encore confirmer.", "", "<yellow>Clic : annuler"), true)
                : Icons.of(Material.LAVA_BUCKET, "<red><bold>Supprimer un item",
                "<gray>Clique ici, puis sur l'item à retirer",
                "<gray>de la bibliothèque. Une confirmation",
                "<gray>est toujours demandée.", "", "<yellow>Clic : choisir l'item");
    }

    private static String categoryName(String c) {
        return c == null ? "Tous" : c.equals(OWN) ? "ItemCustomizer" : c;
    }

    /** Bouton de catégorie : la catégorie affichée et la liste de toutes, avec leur nombre d'items. */
    private ItemStack categoryButton() {
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Items rangés selon le plugin qui");
        lore.add("<gray>les a fabriqués (Brewery...).");
        lore.add("");
        int total = categories.values().stream().mapToInt(Integer::intValue).sum();
        lore.add((category == null ? "<green>▶ " : "<gray>  ") + "Tous <dark_gray>(" + total + ")");
        int listed = 0;
        for (Map.Entry<String, Integer> c : categories.entrySet()) {
            if (listed++ == MAX_LISTED) {
                lore.add("<dark_gray>  ... et " + (categories.size() - MAX_LISTED) + " autre(s)");
                break;
            }
            lore.add((c.getKey().equals(category) ? "<green>▶ " : "<gray>  ") + Msg.escape(categoryName(c.getKey()))
                    + " <dark_gray>(" + c.getValue() + ")");
        }
        lore.add("");
        if (categories.size() <= 1) {
            lore.add("<dark_gray>Les items d'autres plugins enregistrés");
            lore.add("<dark_gray>ici auront leur propre catégorie.");
        } else {
            lore.add("<yellow>Clic gauche <gray>: catégorie suivante");
            lore.add("<yellow>Clic droit <gray>: catégorie précédente");
        }
        return Icons.glow(Icons.of(Material.HOPPER, "<gold><bold>Catégorie : <white>" + Msg.escape(categoryName(category)),
                lore), category != null);
    }

    /** Catégorie suivante ({@code step} = 1) ou précédente (-1) : Tous, puis chaque catégorie présente. */
    private void cycleCategory(int step) {
        List<String> order = new ArrayList<>();
        order.add(null);
        order.addAll(categories.keySet());
        int i = order.indexOf(category);
        category = order.get(Math.floorMod(i + step, order.size()));
        page = 0;
        render();
    }

    /** Ce que fait un clic sur l'item dans la liste, écrit sous sa description : seulement ce que le joueur peut faire. */
    private List<String> hints(ItemLibrary.Entry e) {
        if (deleting) return List.of("<red><bold>Clic : supprimer cet item");
        if (!actions().canHandOut(player, e)) {
            return List.of("<red>Lance des commandes : il faut", "<red>la permission <white>" + Perms.STAFF);
        }
        List<String> hints = new ArrayList<>();
        hints.add("<yellow>Clic gauche <gray>: ouvrir (" + (canEdit() ? "modifier, prendre...)" : "prendre, donner)"));
        hints.add("<yellow>Maj + clic gauche <gray>: en prendre " + (Gifts.numbered(e.item()) ? "1" : "une pile"));
        hints.add("<yellow>Clic droit <gray>: donner à un joueur");
        if (canEdit()) hints.add("<yellow>Touche Jeter (Q) <gray>: limiter l'édition");
        if (canDelete()) hints.add("<red>Maj + clic droit <gray>: supprimer");
        return hints;
    }

    /**
     * Copie affichée : l'item avec ses infos de bibliothèque ajoutées à la fin de sa description, puis les lignes
     * {@code hints} (ce que fait un clic dessus, là où il y en a un).
     */
    static ItemStack display(ItemCustomizerPlugin plugin, ItemLibrary.Entry e, ItemOrigins.Origin origin, List<String> hints) {
        ItemStack it = e.copy(1);
        ActionStore.strip(it);
        // Un item à l'infobulle masquée n'afficherait pas les instructions : l'aperçu la remet.
        it.resetData(DataComponentTypes.TOOLTIP_DISPLAY);
        it.editMeta(meta -> {
            List<Component> lore = ItemText.lore(meta);
            lore.add(Component.empty());
            lore.add(Msg.item("<dark_gray>ID : <gray><id>", Msg.ph("id", e.id())));
            if (origin != null) {
                lore.add(Msg.item("<dark_gray>Origine : <gray><o>" + (origin.plugin() == null ? " <red>(plugin absent)" : ""),
                        Msg.ph("o", origin.label())));
                lore.addAll(plugin.integrations().describe(e.item()));
            }
            if (Souvenirs.applies(e.item()) && Souvenirs.enabled(e.item())) {
                lore.add(Msg.item("<dark_gray>Laisse une bouteille souvenir une fois bue"));
            }
            if (e.ingredient()) lore.add(Msg.item("<light_purple>Ingrédient de brassage"));
            lore.add(Msg.item("<dark_gray>Par <a>, le <d>", Msg.ph("a", e.author()), Msg.ph("d", e.date())));
            String edition = e.limit() > 0
                    ? (e.remaining() == 0 ? "<red>épuisée" : "<white>" + e.distributed() + "/" + e.limit()) + " <dark_gray>(limitée)"
                    : "<white>" + e.distributed() + " <dark_gray>(illimitée)";
            lore.add(Msg.item("<dark_gray>Distribués : " + edition));
            if (Gifts.numbered(e.item())) lore.add(Msg.item("<dark_gray>Numéroté : chaque exemplaire est unique."));
            for (String hint : hints) lore.add(Msg.item(hint));
            meta.lore(lore);
        });
        return it;
    }

    @Override
    public void onClick(int slot, ClickType click) {
        if (slot < PER_PAGE) {
            if (slot < shown.size()) entryClick(shown.get(slot), click);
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
            case SAVE -> {
                if (!canEdit()) return;
                ItemStack held = player.getInventory().getItemInMainHand();
                if (held.getType().isAir()) return;
                if (!click.isRightClick()) {
                    actions().save(player, held, actions().suggestId(held), false);
                    render();
                    return;
                }
                plugin.chat().ask(player, "<yellow>Écris l'identifiant de l'item (a-z, 0-9, _ et -, ex. <white>epee_feu</white>).",
                        text -> {
                            if (text != null) actions().save(player, text, false);
                            if (player.hasPermission(Perms.STAFF)) open();
                        });
            }
            case DELETE -> {
                if (!canDelete()) return;
                deleting = !deleting;
                render();
            }
            case CATEGORY -> cycleCategory(click.isRightClick() ? -1 : 1);
            case BACK -> {
                if (onBack != null) onBack.run();
            }
            case ResumeButton.SLOT -> ResumeButton.open(plugin, player);
            case CLOSE -> player.closeInventory();
            default -> {
            }
        }
    }

    /** Quantité à donner à {@code target} (pseudo ou @a), puis le don lui-même (qui revérifie tout). */
    private void adjustAmount(ItemLibrary.Entry e, String target, Runnable back) {
        new ValueMenu(player, "<dark_aqua><bold>Combien ?", List.of(
                ValueMenu.field(target.equals("@a") ? "Quantité par joueur" : "Quantité", Material.CHEST,
                        1, LibraryActions.maxAmount(e.item()), String::valueOf, 1, 8, 64).value(1)),
                v -> e.copy(1), null, v -> {
            if (actions().giveTo(player, target, e.id(), (int) v[0])) back.run();
        }, back).open();
    }

    /** Édition limitée : nombre maximal d'exemplaires, ou illimitée ; {@code back} rouvre le menu d'où l'on vient. */
    void adjustLimit(ItemLibrary.Entry e, Runnable back) {
        new ValueMenu(player, "<dark_aqua><bold>Édition de « " + e.id() + " »", List.of(
                ValueMenu.field("Exemplaires au plus (" + e.distributed() + " déjà distribués)", Material.PAPER,
                                1, ItemLibrary.MAX_LIMIT, String::valueOf, 1, 10, 100)
                        .special(0, "Illimitée", Material.ENDER_EYE, Math.max(e.distributed(), 1))
                        .value(e.limit())),
                v -> e.copy(1), null, v -> {
            if (actions().setLimit(player, e.id(), (int) v[0])) back.run();
        }, back).open();
    }

    /** Don : choix du joueur (ou de tous), puis de la quantité ; {@code back} rouvre le menu d'où l'on vient. */
    void give(ItemLibrary.Entry e, Runnable back) {
        if (!actions().checkHandOut(player, e)) return;
        String id = e.id();
        Pickers.player(player, "<dark_aqua><bold>Donner « " + id + " » à…", true, name -> {
            if (name != null) {
                adjustAmount(e, name, back);
                return;
            }
            plugin.chat().ask(player, "<yellow>Écris le pseudo du joueur (ou un sélecteur comme <white>@a</white>), et la "
                            + "quantité si besoin (ex. <white>Steve 3</white>).",
                    text -> {
                        if (text != null) {
                            String[] parts = text.strip().split("\\s+");
                            int amount = 1;
                            if (parts.length >= 2) {
                                try {
                                    amount = Integer.parseInt(parts[1]);
                                } catch (NumberFormatException ex) {
                                    amount = -1; // refusé avec un message par giveTo
                                }
                            }
                            actions().giveTo(player, parts[0], id, amount);
                        }
                        if (player.hasPermission(Perms.ANIMATEUR)) back.run();
                    });
        }, back);
    }

    private void entryClick(String id, ClickType click) {
        ItemLibrary.Entry e = actions().library().get(id);
        if (e == null) { // supprimé entre-temps
            render();
            return;
        }
        if (deleting || click.isShiftClick() && click.isRightClick()) {
            deleting = false;
            LibraryDeleteMenu.open(plugin, player, id, this::open, this::open);
        } else if (click == ClickType.DROP || click == ClickType.CONTROL_DROP) {
            if (plugin.editor().allowed(player)) adjustLimit(e, this::open);
        } else if (click.isRightClick()) {
            give(e, this::open);
        } else if (click.isShiftClick()) {
            boolean stack = !Gifts.numbered(e.item());
            actions().take(player, id, stack ? e.item().getMaxStackSize() : 1);
            render();
        } else if (click.isLeftClick()) {
            new LibraryEntryMenu(plugin, player, id, this).open();
        }
    }
}
