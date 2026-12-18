package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.text.Msg;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;

/**
 * Accueil de /icustom, main vide : créer un objet, la bibliothèque, les items des autres plugins. Une quatrième case
 * n'apparaît que s'il y a un item en cours : un brouillon est perdu à la déconnexion, il faut pouvoir le retrouver.
 */
public final class HomeMenu implements Menu {

    private static final int SIZE = 27, RESUME = 22;

    private final ItemCustomizerPlugin plugin;
    private final Player player;
    private final MenuLook look;
    private final Inventory inv;
    private final Map<Integer, Runnable> buttons = new HashMap<>();

    private HomeMenu(ItemCustomizerPlugin plugin, Player player) {
        this.plugin = plugin;
        this.player = player;
        this.look = MenuLook.of(player);
        this.inv = look.inventory(this, SIZE, Msg.parse("<dark_aqua><bold>ItemCustomizer"));
    }

    public static void open(ItemCustomizerPlugin plugin, Player player) {
        if (!plugin.editor().allowed(player)) return;
        new HomeMenu(plugin, player).open();
    }

    private void open() {
        plugin.chat().cancel(player);
        render();
        player.openInventory(inv);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inv;
    }

    /** Recalculé à chaque ouverture : un autre plugin a pu s'arrêter, un brouillon commencer. */
    private void render() {
        buttons.clear();
        for (int i = 0; i < SIZE; i++) inv.setItem(i, look.filler());
        ItemStack plugins = PluginItemsMenu.accessIcon(plugin);
        button(plugins != null ? 11 : 12, Icons.of(Material.CRAFTING_TABLE, "<gold><bold>Créer un objet",
                "<gray>Choisir un item de base dans un menu",
                "<gray>façon créatif, puis le personnaliser.",
                "",
                "<yellow>Clic : ouvrir"), () -> CreativeMenu.open(plugin, player, this::open));
        button(plugins != null ? 13 : 14, Icons.of(Material.BOOKSHELF, "<gold><bold>Bibliothèque",
                "<gray>Items déjà enregistrés : prendre,",
                "<gray>donner, modifier.",
                "",
                "<yellow>Clic : ouvrir"), () -> LibraryMenu.open(plugin, player, this::open));
        if (plugins != null) button(15, plugins, () -> PluginItemsMenu.open(plugin, player, this::open));
        ItemStack resume = ResumeButton.icon(plugin, player);
        if (resume != null) button(RESUME, resume, () -> ResumeButton.open(plugin, player));
    }

    private void button(int slot, ItemStack icon, Runnable action) {
        inv.setItem(slot, icon);
        buttons.put(slot, action);
    }

    @Override
    public void onClick(int slot, ClickType click) {
        Runnable action = buttons.get(slot);
        if (action != null) action.run();
    }
}
