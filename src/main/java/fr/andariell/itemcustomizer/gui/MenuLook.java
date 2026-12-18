package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.pack.ServerPack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Apparence d'un menu : ordinaire, ou avec le décor apporté par le pack ({@link ServerPack}). Fixée quand le menu est créé, car le titre qui
 * porte l'image ne change plus ensuite : les cases vides doivent lui correspondre jusqu'au bout.
 *
 * @param titleColor couleur du titre sur le décor ; null : menu ordinaire
 */
record MenuLook(TextColor titleColor) {

    static MenuLook of(Player player) {
        return new MenuLook(JavaPlugin.getPlugin(ItemCustomizerPlugin.class).pack().menuTitle(player));
    }

    Inventory inventory(Menu menu, int size, Component title) {
        return Bukkit.createInventory(menu, size, titleColor == null ? title : DecorTitle.of(title, size / 9, titleColor));
    }

    /** Case vide : une vitre, ou rien avec le décor, que la vitre cacherait. */
    ItemStack filler() {
        return titleColor == null ? Icons.filler() : null;
    }
}
