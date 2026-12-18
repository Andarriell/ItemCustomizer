package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.Perms;
import fr.andariell.itemcustomizer.library.Gifts;
import fr.andariell.itemcustomizer.library.ItemLibrary;
import fr.andariell.itemcustomizer.text.Msg;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Confirmation avant de supprimer un item de la bibliothèque : l'item, ce qui sera perdu, oui ou non. Un joueur y
 * passe toujours, qu'il vienne de la liste, de la fiche de l'item ou de la commande ; fermer le menu revient à « non ».
 */
public final class LibraryDeleteMenu implements Menu {

    private static final int YES = 11, PREVIEW = 13, NO = 15, SIZE = 27;
    /** Juste après l'ouverture, un clic de trop (double-clic sur l'item) pourrait tomber sur « Oui » : il est ignoré. */
    private static final long IGNORED_MS = 500;

    private final ItemCustomizerPlugin plugin;
    private final Player player;
    private final String id;
    private final Runnable onCancel, onDone;
    private final MenuLook look;
    private final Inventory inv;
    private final long openedAt = System.currentTimeMillis();

    private LibraryDeleteMenu(ItemCustomizerPlugin plugin, Player player, ItemLibrary.Entry e, Runnable onCancel,
                              Runnable onDone) {
        this.plugin = plugin;
        this.player = player;
        this.id = e.id();
        this.onCancel = onCancel;
        this.onDone = onDone;
        this.look = MenuLook.of(player);
        this.inv = look.inventory(this, SIZE, Msg.parse("<dark_red><bold>Supprimer « <id> » ?", Msg.ph("id", id)));
        render(e);
    }

    /**
     * Demande confirmation. {@code onCancel} : suite si la réponse est non, ou si l'item ne peut pas être supprimé (le
     * message a expliqué pourquoi) ; {@code onDone} : suite après un oui.
     */
    public static void open(ItemCustomizerPlugin plugin, Player player, String rawId, Runnable onCancel, Runnable onDone) {
        ItemLibrary.Entry e = plugin.library().deletable(player, rawId);
        if (e == null) {
            onCancel.run();
            return;
        }
        plugin.chat().cancel(player);
        player.openInventory(new LibraryDeleteMenu(plugin, player, e, onCancel, onDone).inv);
    }

    @Override
    public String permission() {
        return Perms.ADMIN;
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inv;
    }

    private void render(ItemLibrary.Entry e) {
        for (int i = 0; i < SIZE; i++) inv.setItem(i, look.filler());
        inv.setItem(PREVIEW, LibraryMenu.display(plugin, e, plugin.origins().of(e.item()), List.of()));
        // L'identifiant en entier : le titre peut être coupé, et deux identifiants ne différer que par la fin.
        List<String> lore = new ArrayList<>(List.of("<white>" + Msg.escape(id), "<gray>Retire l'item de la bibliothèque.",
                "<red>Définitif : pas de retour en arrière."));
        if (e.distributed() > 0) {
            lore.add("");
            lore.add("<gray>Exemplaires déjà sortis : <white>" + e.distributed() + "</white>. Ils");
            lore.add("<gray>restent chez les joueurs.");
            if (e.limit() > 0 || Gifts.numbered(e.item())) {
                lore.add("<red>Leur compte est perdu : recréé, l'item");
                lore.add("<red>repartirait de zéro.");
            }
        }
        List<String> recipes = plugin.integrations().recipesUsing(id);
        if (!recipes.isEmpty()) {
            lore.add("");
            lore.add("<red>Recettes qui l'utilisent, et qui");
            lore.add("<red>deviendront irréalisables :");
            LibraryEntryMenu.addRecipes(lore, recipes);
        }
        lore.add("");
        lore.add("<yellow>Clic : supprimer");
        inv.setItem(YES, Icons.of(Material.LAVA_BUCKET, "<red><bold>Oui, supprimer", lore));
        inv.setItem(NO, Icons.of(Material.LIME_CONCRETE, "<green><bold>Non, garder l'item",
                "<gray>Rien n'est supprimé.", "", "<yellow>Clic : revenir"));
    }

    @Override
    public void onClick(int slot, ClickType click) {
        if (slot == NO) {
            onCancel.run();
        } else if (slot == YES && System.currentTimeMillis() - openedAt >= IGNORED_MS) {
            // Permission et existence revérifiées par delete, qui prévient le joueur dans tous les cas.
            if (plugin.library().delete(player, id)) {
                plugin.getLogger().info("Item « " + id + " » supprimé de la bibliothèque par " + player.getName() + ".");
            }
            onDone.run();
        }
    }
}
