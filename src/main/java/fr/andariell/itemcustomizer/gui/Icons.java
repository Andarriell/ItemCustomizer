package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.action.ActionStore;
import fr.andariell.itemcustomizer.pack.MenuButton;
import fr.andariell.itemcustomizer.text.Msg;
import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Petits constructeurs d'icônes pour les menus. Toutes sont des boutons ({@link MenuButton}), sauf la case vide. */
final class Icons {

    /** Composants qui ajoutent leurs propres lignes à l'infobulle. */
    private static final Set<DataComponentType> STATS = Set.of(DataComponentTypes.ATTRIBUTE_MODIFIERS,
            DataComponentTypes.POTION_CONTENTS, DataComponentTypes.ENCHANTMENTS, DataComponentTypes.INSTRUMENT,
            DataComponentTypes.FIREWORKS, DataComponentTypes.DYED_COLOR, DataComponentTypes.TRIM);

    private Icons() {
    }

    static ItemStack of(Material m, String name, String... lore) {
        return of(m, name, List.of(lore));
    }

    static ItemStack of(Material m, String name, List<String> lore) {
        List<Component> l = new ArrayList<>(lore.size());
        for (String line : lore) l.add(Msg.item(line));
        return of(m, Msg.item(name), l);
    }

    /** Icône avec un nom et une description déjà construits (texte saisi par un joueur, par exemple). */
    static ItemStack of(Material m, Component name, List<Component> lore) {
        return MenuButton.mark(plain(m, name, lore));
    }

    private static ItemStack plain(Material m, Component name, List<Component> lore) {
        ItemStack it = new ItemStack(m);
        it.editMeta(meta -> {
            meta.displayName(name.decoration(TextDecoration.ITALIC, false));
            List<Component> l = new ArrayList<>(lore.size());
            for (Component line : lore) l.add(line.decoration(TextDecoration.ITALIC, false));
            meta.lore(l);
        });
        return it;
    }

    /** Retire les lignes de caractéristiques (dégâts, effets...) ; le nom et la description restent visibles. */
    static ItemStack bare(ItemStack it) {
        it.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hiddenComponents(STATS).build());
        return it;
    }

    /** Un effet de potion : son icône si ce joueur a un pack qui la contient, sinon une fiole. */
    static ItemStack effect(Player viewer, PotionEffectType type, Component name, List<Component> lore) {
        return effect(viewer, type.key(), bare(of(Material.POTION, name, lore)));
    }

    /**
     * Donne à {@code icon} l'image de cet effet si ce joueur a un pack qui la contient ; sinon elle reste telle quelle (le jeu
     * montrerait un cube violet et noir).
     */
    static ItemStack effect(Player viewer, Key effect, ItemStack icon) {
        if (effect.namespace().equals(Key.MINECRAFT_NAMESPACE)
                && JavaPlugin.getPlugin(ItemCustomizerPlugin.class).pack().effects(viewer)) {
            icon.setData(DataComponentTypes.ITEM_MODEL, Key.key("itemcustomizer", "effet/" + effect.value()));
        }
        return icon;
    }

    static ItemStack glow(ItemStack it, boolean glow) {
        if (glow) it.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        return it;
    }

    /**
     * Numéro affiché par la quantité de l'icône. La taille de pile est relevée d'abord : une pile « 2/1 » (potion...)
     * est une quantité que Minecraft n'accepte pas.
     */
    static ItemStack numbered(ItemStack it, int n) {
        it.setData(DataComponentTypes.MAX_STACK_SIZE, 99);
        it.setAmount(Math.clamp(n, 1, 99));
        return it;
    }

    static ItemStack filler() {
        return plain(Material.BLACK_STAINED_GLASS_PANE, Component.text(" "), List.of());
    }

    /**
     * Avertissement des menus de pouvoirs (actions, protections, effets passifs) : clé du serveur illisible, ou
     * comportement de l'item non reconnu. Null si tout va bien.
     */
    static ItemStack behaviorProblem(boolean available, ActionStore.Status status) {
        if (!available) {
            return of(Material.REDSTONE_BLOCK, "<red><bold>Pouvoirs désactivés",
                    "<gray>La clé du serveur (cle-actions.key)", "<gray>est illisible. Voir la console.");
        }
        if (status == ActionStore.Status.INVALID) {
            return of(Material.REDSTONE_TORCH, "<red><bold>Pouvoirs non reconnus",
                    "<gray>Cet item porte des pouvoirs qui n'ont",
                    "<gray>pas été créés sur ce serveur (créatif,",
                    "<gray>éditeur NBT, autre serveur) : ils sont",
                    "<gray>ignorés et seront effacés à la",
                    "<gray>prochaine modification.");
        }
        return null;
    }

    static String onOff(boolean on) {
        return on ? "<green>oui" : "<red>non";
    }
}
