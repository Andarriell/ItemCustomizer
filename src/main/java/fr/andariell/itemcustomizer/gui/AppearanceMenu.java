package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.edit.EditTarget;
import fr.andariell.itemcustomizer.edit.Values;
import fr.andariell.itemcustomizer.text.Msg;
import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import io.papermc.paper.datacomponent.item.DyedItemColor;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.key.Key;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Apparence de l'item : brillance, rareté, modèle (d'un autre item ou d'un pack de ressources), couleur, taille de
 * pile et infobulle. Tout passe par les composants d'item de Paper ; « par défaut » = la valeur normale de l'item.
 */
final class AppearanceMenu extends EditorMenu {

    private static final int GLINT = 19, RARITY = 20, MODEL = 21, MODEL_DATA = 22, COLOR = 23, STACK = 24,
            TOOLTIP_STYLE = 25, HIDE_ALL = 37, HIDE_START = 38;

    /** Parties de l'infobulle qu'on peut masquer une par une. */
    private record Hideable(DataComponentType type, Material icon, String name) {
    }

    private static final List<Hideable> HIDEABLE = List.of(
            new Hideable(DataComponentTypes.ENCHANTMENTS, Material.ENCHANTED_BOOK, "Enchantements"),
            new Hideable(DataComponentTypes.ATTRIBUTE_MODIFIERS, Material.IRON_SWORD, "Attributs"),
            new Hideable(DataComponentTypes.UNBREAKABLE, Material.OBSIDIAN, "Incassable"),
            new Hideable(DataComponentTypes.DYED_COLOR, Material.LEATHER_CHESTPLATE, "Couleur"),
            new Hideable(DataComponentTypes.TRIM, Material.NETHERITE_UPGRADE_SMITHING_TEMPLATE, "Garniture d'armure"),
            new Hideable(DataComponentTypes.POTION_CONTENTS, Material.POTION, "Effets de potion"),
            new Hideable(DataComponentTypes.STORED_ENCHANTMENTS, Material.BOOK, "Enchantements stockés (livre)"));

    AppearanceMenu(ItemCustomizerPlugin plugin, EditTarget target) {
        super(plugin, target, "<dark_aqua><bold>Apparence");
    }

    @Override
    protected void draw(ItemStack item) {
        drawGlint(item);
        button(RARITY, RarityMenu.icon(plugin, item), c -> RarityMenu.open(plugin, target, this::open));
        drawModel(item);
        drawModelData(item);
        drawColor(item);
        drawStack(item);
        drawTooltipStyle(item);
        drawTooltip(item);
    }

    /** « par défaut » si le composant n'a pas été changé par rapport à l'item normal. */
    private static boolean custom(ItemStack item, DataComponentType type) {
        return item.isDataOverridden(type);
    }

    private static String state(boolean custom, String value) {
        return custom ? "<white>" + value : "<dark_gray>par défaut <gray>(" + value + ")";
    }

    // ------------------------------------------------------------------ brillance

    private void drawGlint(ItemStack item) {
        var type = DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE;
        Boolean glint = custom(item, type) ? item.getData(type) : null;
        String now = glint == null ? "<dark_gray>par défaut" : glint ? "<green>forcée" : "<red>retirée";
        button(GLINT, Icons.glow(Icons.of(Material.EXPERIENCE_BOTTLE, "<white><bold>Brillance",
                "<gray>Actuelle : " + now,
                "<gray>L'effet des items enchantés, avec",
                "<gray>ou sans enchantement.",
                "",
                "<yellow>Clic : par défaut → forcée → retirée"), Boolean.TRUE.equals(glint)), c -> {
            Boolean next = glint == null ? Boolean.TRUE : glint ? Boolean.FALSE : null;
            edit(it -> {
                if (next == null) it.resetData(type);
                else it.setData(type, next);
                return true;
            });
        });
    }

    // ------------------------------------------------------------------ modèle

    private void drawModel(ItemStack item) {
        var type = DataComponentTypes.ITEM_MODEL;
        Key model = item.getData(type);
        String now = model == null ? "aucun" : model.asString();
        button(MODEL, Icons.of(Material.ITEM_FRAME, "<white><bold>Modèle",
                "<gray>Actuel : " + state(custom(item, type), now),
                "<gray>L'item prend l'apparence d'un autre",
                "<gray>(<white>diamond</white>, <white>minecraft:apple</white>) ou d'un",
                "<gray>modèle de pack (<white>monpack:epee_feu</white>).",
                "<dark_gray>Un modèle inconnu du pack affiche",
                "<dark_gray>un cube violet et noir.",
                "",
                "<yellow>Clic gauche <gray>: choisir un item",
                "<yellow>Maj + clic gauche <gray>: modèle de pack",
                "<yellow>Clic droit <gray>: par défaut"), c -> {
            if (c.isRightClick()) {
                edit(it -> {
                    it.resetData(type);
                    return true;
                });
            } else if (!c.isShiftClick()) {
                CreativeMenu.choose(plugin, player, "<dark_aqua><bold>Prendre l'apparence", chosen -> {
                    if (plugin.editor().apply(target, it -> {
                        it.setData(type, chosen.getKey());
                        return true;
                    })) open();
                }, this::open);
            } else {
                ask(Question.word("Modèle de l'item", "Modèle", model == null ? null : model.asString(),
                        "<yellow>Par exemple <white>diamond</white> ou <white>monpack:epee_feu</white>."), text -> plugin.editor().apply(target, it -> {
                            Key key = Values.key(text);
                            if (key == null) return invalid("identifiant attendu, comme minecraft:diamond");
                            it.setData(type, key);
                            return true;
                        }));
            }
        });
    }

    private void drawModelData(ItemStack item) {
        var type = DataComponentTypes.CUSTOM_MODEL_DATA;
        CustomModelData data = item.getData(type);
        String now = data == null ? "aucune" : describe(data);
        button(MODEL_DATA, Icons.of(Material.COMPARATOR, "<white><bold>Données de modèle",
                "<gray>Actuelles : <white>" + now,
                "<gray>Pour les packs qui choisissent la",
                "<gray>texture selon custom_model_data :",
                "<gray>un nombre (<white>12</white>) ou un texte (<white>rouge</white>).",
                "",
                "<yellow>Clic gauche <gray>: choisir",
                "<yellow>Clic droit <gray>: retirer"), c -> {
            if (c.isRightClick()) {
                edit(it -> {
                    it.resetData(type);
                    return true;
                });
            } else {
                ask(Question.word("Données de modèle", "Valeur", null,
                        "<yellow>Un nombre (<white>12</white>) ou un mot (<white>rouge</white>)."), text -> plugin.editor().apply(target, it -> {
                            String v = text.strip();
                            if (v.length() > 64) return invalid("64 caractères au plus");
                            Double number = Values.decimal(v, -1e6, 1e6);
                            CustomModelData.Builder b = CustomModelData.customModelData();
                            if (number != null) b.addFloat(number.floatValue());
                            else b.addString(v);
                            it.setData(type, b.build());
                            return true;
                        }));
            }
        });
    }

    private static String describe(CustomModelData d) {
        StringBuilder s = new StringBuilder();
        d.floats().forEach(f -> s.append(Values.number(f)).append(' '));
        d.strings().forEach(v -> s.append('"').append(v).append("\" "));
        d.flags().forEach(f -> s.append(f).append(' '));
        d.colors().forEach(col -> s.append(Values.hex(col)).append(' '));
        String out = s.toString().strip();
        return out.isEmpty() ? "vides" : Msg.escape(out);
    }

    // ------------------------------------------------------------------ couleur

    private void drawColor(ItemStack item) {
        var type = DataComponentTypes.DYED_COLOR;
        DyedItemColor dyed = item.getData(type);
        String now = dyed == null ? "aucune" : "<" + Values.hex(dyed.color()) + ">■ " + Values.hex(dyed.color());
        ItemStack icon = Icons.of(Material.LEATHER_CHESTPLATE, "<white><bold>Couleur",
                "<gray>Actuelle : " + (dyed == null ? "<dark_gray>aucune" : now),
                "<gray>Armures en cuir, armure de loup, et",
                "<gray>modèles de pack teintables.",
                "",
                "<yellow>Clic gauche <gray>: choisir",
                "<yellow>Clic droit <gray>: retirer");
        if (dyed != null) icon.setData(type, dyed);
        button(COLOR, icon, c -> {
            if (c.isRightClick()) {
                edit(it -> {
                    it.resetData(type);
                    return true;
                });
            } else {
                pickColor("<dark_aqua><bold>Couleur", dyed == null ? null : dyed.color(), true,
                        color -> plugin.editor().apply(target, it -> {
                            if (color == null) it.resetData(type);
                            else it.setData(type, DyedItemColor.dyedItemColor(color));
                            return true;
                        }));
            }
        });
    }

    // ------------------------------------------------------------------ taille de pile

    private void drawStack(ItemStack item) {
        var type = DataComponentTypes.MAX_STACK_SIZE;
        int max = item.getMaxStackSize();
        button(STACK, Icons.of(Material.CHEST, "<white><bold>Taille de pile",
                "<gray>Actuelle : " + state(custom(item, type), String.valueOf(max)),
                "<gray>De 1 à 99 items par case.",
                "<dark_gray>Un item qui s'use (durabilité)",
                "<dark_gray>ne peut pas s'empiler.",
                "",
                "<yellow>Clic gauche <gray>: régler",
                "<yellow>Clic droit <gray>: par défaut"), c -> {
            if (c.isRightClick()) {
                edit(it -> {
                    it.resetData(type);
                    return true; // taille de pile et durabilité revérifiées par ItemRules
                });
            } else {
                adjustItem("<dark_aqua><bold>Taille de pile", List.of(ValueMenu.field("Taille de pile", Material.CHEST,
                        1, 99, String::valueOf, 1, 16).value(max)), v -> it -> {
                    it.setData(type, (int) v[0]);
                    return true; // taille de pile et durabilité revérifiées par ItemRules
                });
            }
        });
    }

    // ------------------------------------------------------------------ infobulle

    private void drawTooltipStyle(ItemStack item) {
        var type = DataComponentTypes.TOOLTIP_STYLE;
        Key style = item.getData(type);
        button(TOOLTIP_STYLE, Icons.of(Material.PAPER, "<white><bold>Style d'infobulle",
                "<gray>Actuel : " + (style == null ? "<dark_gray>normal" : "<white>" + style.asString()),
                "<gray>Fond et cadre de l'infobulle venant",
                "<gray>d'un pack (<white>monpack:legendaire</white>).",
                "",
                "<yellow>Clic gauche <gray>: choisir",
                "<yellow>Clic droit <gray>: normal"), c -> {
            if (c.isRightClick()) {
                edit(it -> {
                    it.resetData(type);
                    return true;
                });
            } else {
                ask(Question.word("Style d'infobulle", "Style", style == null ? null : style.asString(),
                        "<yellow>Par exemple <white>monpack:legendaire</white>."), text -> plugin.editor().apply(target, it -> {
                            Key key = Values.key(text);
                            if (key == null) return invalid("identifiant attendu, comme monpack:legendaire");
                            it.setData(type, key);
                            return true;
                        }));
            }
        });
    }

    private void drawTooltip(ItemStack item) {
        var type = DataComponentTypes.TOOLTIP_DISPLAY;
        TooltipDisplay display = item.getData(type);
        boolean hideAll = display != null && display.hideTooltip();
        Set<DataComponentType> hidden = display == null ? Set.of() : display.hiddenComponents();

        button(HIDE_ALL, Icons.glow(Icons.of(Material.ENDER_EYE, "<white><bold>Masquer toute l'infobulle",
                "<gray>Actuel : " + Icons.onOff(hideAll),
                "<gray>Rien ne s'affiche au survol, pas",
                "<gray>même le nom.",
                "",
                "<yellow>Clic : activer / désactiver"), hideAll), c -> edit(it -> {
            setTooltip(it, !hideAll, hidden);
            return true;
        }));

        for (int i = 0; i < HIDEABLE.size(); i++) {
            Hideable h = HIDEABLE.get(i);
            boolean isHidden = hidden.contains(h.type());
            button(HIDE_START + i, Icons.glow(Icons.of(h.icon(), "<white>Masquer : " + h.name(),
                    "<gray>Masqué : " + Icons.onOff(isHidden),
                    "<gray>Retire cette partie de l'infobulle",
                    "<gray>(l'effet reste actif).",
                    "",
                    "<yellow>Clic : activer / désactiver"), isHidden), c -> edit(it -> {
                Set<DataComponentType> next = new HashSet<>(hidden);
                if (!next.remove(h.type())) next.add(h.type());
                setTooltip(it, hideAll, next);
                return true;
            }));
        }
    }

    private static void setTooltip(ItemStack it, boolean hideAll, Set<DataComponentType> hidden) {
        var type = DataComponentTypes.TOOLTIP_DISPLAY;
        if (!hideAll && hidden.isEmpty()) {
            it.resetData(type);
        } else {
            it.setData(type, TooltipDisplay.tooltipDisplay().hideTooltip(hideAll).hiddenComponents(hidden).build());
        }
    }
}
