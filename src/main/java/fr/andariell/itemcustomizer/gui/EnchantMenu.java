package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.edit.EditTarget;
import fr.andariell.itemcustomizer.text.Msg;
import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemEnchantments;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Enchantements (jusqu'au niveau 255, sur n'importe quel item), incassable, durabilité et coût de réparation. Pour un
 * livre enchanté, ce sont ses enchantements stockés qui sont modifiés (ceux qu'il transmet à l'enclume).
 */
final class EnchantMenu extends EditorMenu {

    private static final int ADD = 10, UNBREAKABLE = 12, MAX_DAMAGE = 13, REPAIR = 14, REPAIR_COST = 15;
    /** Emplacements des enchantements actuels : 3 rangées de 7. */
    private static final int[] LIST_SLOTS = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};
    static final int MAX_LEVEL = 255;
    static final int MAX_DURABILITY = 100_000;

    EnchantMenu(ItemCustomizerPlugin plugin, EditTarget target) {
        super(plugin, target, "<dark_aqua><bold>Enchantements et durabilité");
    }

    /** Composant modifié : enchantements stockés pour un livre enchanté, enchantements actifs sinon. */
    private static DataComponentType.Valued<ItemEnchantments> enchantType(ItemStack item) {
        return item.getType() == Material.ENCHANTED_BOOK ? DataComponentTypes.STORED_ENCHANTMENTS
                : DataComponentTypes.ENCHANTMENTS;
    }

    private static Map<Enchantment, Integer> enchantments(ItemStack item) {
        ItemEnchantments e = item.getData(enchantType(item));
        return e == null ? new LinkedHashMap<>() : new LinkedHashMap<>(e.enchantments());
    }

    @Override
    protected void draw(ItemStack item) {
        Map<Enchantment, Integer> current = enchantments(item);

        button(ADD, Icons.of(Material.ENCHANTING_TABLE, "<white><bold>Ajouter un enchantement",
                "<gray>N'importe lequel, sur n'importe quel",
                "<gray>item, jusqu'au niveau " + MAX_LEVEL + ".",
                "",
                "<yellow>Clic : choisir"), c -> pickEnchantment());

        int i = 0;
        for (Map.Entry<Enchantment, Integer> e : current.entrySet()) {
            if (i >= LIST_SLOTS.length) break; // au-delà de 21, ils restent sur l'item sans être affichés
            Enchantment ench = e.getKey();
            int level = e.getValue();
            button(LIST_SLOTS[i++], Icons.of(Material.ENCHANTED_BOOK, ench.displayName(level), List.of(
                    Msg.item("<dark_gray>" + ench.getKey().asString()),
                    Msg.item("<gray>Niveau : <white>" + level + " <dark_gray>(normal : 1 à " + ench.getMaxLevel() + ")"),
                    Component.empty(),
                    Msg.item("<yellow>Clic gauche <gray>: changer le niveau"),
                    Msg.item("<yellow>Maj + clic <gray>: retirer"))), c -> {
                if (c.isShiftClick()) {
                    edit(it -> setEnchantment(it, ench, 0));
                } else if (c.isLeftClick()) {
                    askLevel(ench, level);
                }
            });
        }

        drawUnbreakable(item);
        drawDurability(item);
        drawRepairCost(item);
    }

    private void pickEnchantment() {
        List<PickerMenu.Option<Enchantment>> options = new ArrayList<>();
        RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).stream()
                .sorted(Comparator.comparing(e -> e.getKey().asString()))
                .forEach(e -> options.add(new PickerMenu.Option<>(Icons.of(Material.ENCHANTED_BOOK,
                        e.description(), List.of(
                                Msg.item("<dark_gray>" + e.getKey().asString()),
                                Msg.item("<gray>Niveau normal : 1 à " + e.getMaxLevel()),
                                Component.empty(),
                                Msg.item("<yellow>Clic : choisir le niveau"))), e)));
        new PickerMenu<>(player, "<dark_aqua><bold>Choisir un enchantement", options,
                e -> askLevel(e, e.getMaxLevel()), this::open).open();
    }

    private void askLevel(Enchantment ench, int suggested) {
        adjustItem("<dark_aqua><bold>Niveau d'enchantement", List.of(ValueMenu.field(
                        "Niveau (normal : 1 à " + ench.getMaxLevel() + ")", Material.ENCHANTED_BOOK,
                        1, MAX_LEVEL, String::valueOf, 1, 10).value(suggested)),
                v -> it -> setEnchantment(it, ench, (int) v[0]));
    }

    /** Pose l'enchantement au niveau donné (0 = le retirer). */
    private static boolean setEnchantment(ItemStack it, Enchantment ench, int level) {
        var type = enchantType(it);
        Map<Enchantment, Integer> map = enchantments(it);
        if (level <= 0) map.remove(ench);
        else map.put(ench, level);
        if (map.isEmpty()) it.resetData(type);
        else it.setData(type, ItemEnchantments.itemEnchantments(map));
        return true;
    }

    // ------------------------------------------------------------------ incassable, durabilité

    private void drawUnbreakable(ItemStack item) {
        boolean on = item.hasData(DataComponentTypes.UNBREAKABLE);
        button(UNBREAKABLE, Icons.glow(Icons.of(Material.OBSIDIAN, "<white><bold>Incassable",
                "<gray>Actuel : " + Icons.onOff(on),
                "<gray>L'item ne perd plus de durabilité.",
                "",
                "<yellow>Clic : activer / désactiver"), on), c -> edit(it -> {
            if (on) it.resetData(DataComponentTypes.UNBREAKABLE);
            else it.setData(DataComponentTypes.UNBREAKABLE);
            return true;
        }));
    }

    private void drawDurability(ItemStack item) {
        Integer max = item.getData(DataComponentTypes.MAX_DAMAGE);
        int damage = item.getDataOrDefault(DataComponentTypes.DAMAGE, 0);
        boolean custom = item.isDataOverridden(DataComponentTypes.MAX_DAMAGE);
        String now = max == null ? "<dark_gray>ne s'use pas" : "<white>" + (max - damage) + "/" + max
                + (custom ? "" : " <dark_gray>(par défaut)");
        button(MAX_DAMAGE, Icons.of(Material.ANVIL, "<white><bold>Durabilité maximale",
                "<gray>Actuelle : " + now,
                "<gray>De 1 à " + MAX_DURABILITY + ". Un item qui s'use",
                "<gray>ne peut pas s'empiler.",
                "",
                "<yellow>Clic gauche <gray>: régler",
                "<yellow>Clic droit <gray>: par défaut",
                "<yellow>Maj + clic droit <gray>: ne s'use plus du tout"), c -> {
            if (c.isShiftClick() && c.isRightClick()) {
                edit(it -> {
                    it.unsetData(DataComponentTypes.MAX_DAMAGE);
                    it.unsetData(DataComponentTypes.DAMAGE);
                    return true;
                });
            } else if (c.isRightClick()) {
                edit(it -> {
                    it.resetData(DataComponentTypes.MAX_DAMAGE);
                    return fixDamage(it);
                });
            } else if (c.isLeftClick()) {
                adjustItem("<dark_aqua><bold>Durabilité maximale", List.of(ValueMenu.field("Durabilité maximale",
                        Material.ANVIL, 1, MAX_DURABILITY, String::valueOf, 1, 10, 100).value(max == null ? 250 : max)),
                        v -> it -> {
                            it.setData(DataComponentTypes.MAX_DAMAGE, (int) v[0]);
                            return fixDamage(it);
                        });
            }
        });

        boolean damaged = max != null && damage > 0;
        button(REPAIR, Icons.of(damaged ? Material.GOLDEN_APPLE : Material.APPLE, "<white><bold>Réparer",
                damaged ? "<gray>Usure : <white>" + damage + "/" + max : "<dark_gray>L'item n'est pas abîmé.",
                "",
                damaged ? "<yellow>Clic : remettre à neuf" : ""), damaged ? c -> edit(it -> {
            it.setData(DataComponentTypes.DAMAGE, 0);
            return true;
        }) : null);
    }

    /** Avec une durabilité plus petite que l'usure actuelle, l'item serait cassé : on garde au moins 1 point. */
    private static boolean fixDamage(ItemStack it) {
        Integer max = it.getData(DataComponentTypes.MAX_DAMAGE);
        if (max == null) {
            it.unsetData(DataComponentTypes.DAMAGE);
            return true;
        }
        int damage = it.getDataOrDefault(DataComponentTypes.DAMAGE, 0);
        if (damage >= max) it.setData(DataComponentTypes.DAMAGE, max - 1);
        return true;
    }

    private void drawRepairCost(ItemStack item) {
        int cost = item.getDataOrDefault(DataComponentTypes.REPAIR_COST, 0);
        button(REPAIR_COST, Icons.of(Material.EXPERIENCE_BOTTLE, "<white><bold>Coût à l'enclume",
                "<gray>Actuel : <white>" + cost,
                "<gray>Augmente à chaque passage à l'enclume ;",
                "<gray>trop haut, l'enclume refuse (« Trop cher ! »).",
                "",
                cost > 0 ? "<yellow>Clic : remettre à zéro" : "<dark_gray>Déjà à zéro."), cost > 0 ? c -> edit(it -> {
            it.resetData(DataComponentTypes.REPAIR_COST);
            return true;
        }) : null);
    }
}
