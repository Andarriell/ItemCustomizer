package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.Perms;
import fr.andariell.itemcustomizer.text.Msg;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.function.Consumer;

/**
 * Choix d'une valeur dans une liste (enchantement, attribut, effet...), en pages de 45. Le choix appelle
 * {@code onPick} ; « Retour » appelle {@code onBack}. La permission est revérifiée à chaque clic par MenuListener, et
 * l'action finale la revérifie encore en appliquant.
 */
final class PickerMenu<T> implements Menu {

    record Option<T>(ItemStack icon, T value) {
    }

    private static final int PER_PAGE = 45, PREV = 45, BACK = 49, NEXT = 53;

    private final Player player;
    private final List<Option<T>> options;
    private final Consumer<T> onPick;
    private final Runnable onBack;
    private final MenuLook look;
    private final Inventory inv;
    private int page;

    PickerMenu(Player player, String title, List<Option<T>> options, Consumer<T> onPick,
               Runnable onBack) {
        this.player = player;
        this.options = List.copyOf(options);
        this.onPick = onPick;
        this.onBack = onBack;
        this.look = MenuLook.of(player);
        this.inv = look.inventory(this, 54, Msg.parse(title));
    }

    void open() {
        render();
        player.openInventory(inv);
    }

    private int pages() {
        return Math.max(1, (options.size() + PER_PAGE - 1) / PER_PAGE);
    }

    private void render() {
        inv.clear();
        int from = page * PER_PAGE;
        for (int i = 0; i < PER_PAGE && from + i < options.size(); i++) inv.setItem(i, options.get(from + i).icon());
        for (int i = PER_PAGE; i < 54; i++) inv.setItem(i, look.filler());
        if (page > 0) inv.setItem(PREV, Icons.of(Material.ARROW, "<yellow>« Page précédente"));
        if (page < pages() - 1) inv.setItem(NEXT, Icons.of(Material.ARROW, "<yellow>Page suivante »"));
        inv.setItem(BACK, Icons.of(Material.OAK_DOOR, "<yellow>Retour",
                "<dark_gray>Page " + (page + 1) + "/" + pages()));
    }

    /** Sert aussi à donner un item de la bibliothèque ; ce qui en est fait revérifie sa propre permission. */
    @Override
    public String permission() {
        return Perms.ANIMATEUR;
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inv;
    }

    @Override
    public void onClick(int slot, ClickType click) {
        if (slot < PER_PAGE) {
            int index = page * PER_PAGE + slot;
            if (index < options.size()) onPick.accept(options.get(index).value());
        } else if (slot == PREV && page > 0) {
            page--;
            render();
        } else if (slot == NEXT && page < pages() - 1) {
            page++;
            render();
        } else if (slot == BACK) {
            onBack.run();
        }
    }
}
