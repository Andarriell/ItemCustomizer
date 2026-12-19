package fr.andariell.itemcustomizer.gui;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/** Protection et distribution des clics de tous les menus du plugin, chacun réservé à {@link Menu#permission}. */
public final class MenuListener implements Listener {

    private final Plugin plugin;

    public MenuListener(Plugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof Menu menu)) return;
        // Tout est annulé, y compris dans l'inventaire du joueur : maj+clic, touches numériques, double-clic qui
        // ramasse les items du menu... L'aperçu de l'item est une copie : il ne doit jamais pouvoir être pris.
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player)) return;
        // Retirée pendant que le menu était ouvert : les menus, eux, n'ont pas à s'en occuper.
        if (!player.hasPermission(menu.permission())) {
            Bukkit.getScheduler().runTask(plugin, () -> player.closeInventory());
            return;
        }
        int slot = e.getRawSlot();
        ClickType click = e.getClick();
        // Un double-clic arrive en plus des deux clics simples : sans ce filtre, l'action serait faite deux fois
        // (deux fois la même ligne ajoutée, par exemple).
        if (slot < 0 || click == ClickType.DOUBLE_CLICK) return;
        if (slot < e.getView().getTopInventory().getSize()) {
            later(player, menu, () -> menu.onClick(slot, click));
        } else if (e.getCurrentItem() != null && !e.getCurrentItem().isEmpty()) {
            ItemStack item = e.getCurrentItem().clone();
            later(player, menu, () -> menu.onOwnItemClick(item, click));
        }
    }

    /** Au tick suivant : ouvrir ou fermer un inventaire pendant l'événement de clic est déconseillé. */
    private void later(Player player, Menu menu, Runnable action) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline() && player.getOpenInventory().getTopInventory().getHolder(false) == menu) action.run();
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof Menu) e.setCancelled(true);
    }
}
