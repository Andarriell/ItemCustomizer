package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.edit.EditTarget;
import fr.andariell.itemcustomizer.edit.Values;
import fr.andariell.itemcustomizer.text.Msg;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.PotionContents;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * Potions, potions jetables et persistantes, flèches à effet : couleur et effets personnalisés (en plus de la potion
 * de base, gardée telle quelle).
 */
final class PotionMenu extends EditorMenu {

    private static final int COLOR = 10, ADD = 12, CLEAR = 16, INFO = 49;
    private static final int[] LIST_SLOTS = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38};
    static final int MAX_EFFECTS = 16;
    private static final Set<Material> TYPES = Set.of(Material.POTION, Material.SPLASH_POTION,
            Material.LINGERING_POTION, Material.TIPPED_ARROW);

    PotionMenu(ItemCustomizerPlugin plugin, EditTarget target) {
        super(plugin, target, "<dark_aqua><bold>Potion");
    }

    static boolean applies(ItemStack item) {
        return TYPES.contains(item.getType());
    }

    private static PotionContents contents(ItemStack item) {
        PotionContents c = item.getData(DataComponentTypes.POTION_CONTENTS);
        return c != null ? c : PotionContents.potionContents().build();
    }

    /** Mêmes contenus, avec une autre couleur (null = celle des effets) et d'autres effets personnalisés. */
    private static PotionContents with(PotionContents cur, Color color, List<PotionEffect> effects) {
        PotionContents.Builder b = PotionContents.potionContents();
        if (cur.potion() != null) b.potion(cur.potion());
        if (cur.customName() != null) b.customName(cur.customName());
        if (color != null) b.customColor(color);
        b.addCustomEffects(effects);
        return b.build();
    }

    @Override
    protected void draw(ItemStack item) {
        PotionContents cur = contents(item);
        Color color = cur.customColor();
        List<PotionEffect> effects = cur.customEffects();

        button(COLOR, Icons.of(Material.MAGENTA_DYE, "<white><bold>Couleur",
                "<gray>Actuelle : " + (color == null ? "<dark_gray>celle des effets"
                        : "<" + Values.hex(color) + ">■ " + Values.hex(color)),
                "",
                "<yellow>Clic gauche <gray>: choisir",
                "<yellow>Clic droit <gray>: celle des effets"), c -> {
            if (c.isRightClick()) {
                change(p -> with(p, null, p.customEffects()));
            } else {
                pickColor("<dark_aqua><bold>Couleur de la potion", color, true,
                        chosen -> apply(p -> with(p, chosen, p.customEffects())));
            }
        });

        boolean full = effects.size() >= MAX_EFFECTS;
        button(ADD, Icons.of(Material.BREWING_STAND, "<white><bold>Ajouter un effet",
                "<gray>Effets : <white>" + effects.size() + "/" + MAX_EFFECTS,
                "<gray>En plus de ceux de la potion de base.",
                "",
                full ? "<red>Nombre maximal atteint." : "<yellow>Clic : choisir"), full ? null : c -> pickEffect());

        if (!effects.isEmpty() || color != null) {
            button(CLEAR, Icons.of(Material.LAVA_BUCKET, "<red><bold>Tout retirer",
                    "<gray>Couleur et effets personnalisés",
                    "<gray>(la potion de base reste).",
                    "",
                    "<yellow>Maj + clic : confirmer"), c -> {
                if (c.isShiftClick()) change(p -> with(p, null, List.of()));
            });
        }

        for (int i = 0; i < effects.size() && i < LIST_SLOTS.length; i++) {
            PotionEffect e = effects.get(i);
            int index = i;
            Component name = Pickers.effectName(e.getType()).append(Component.text(" " + (e.getAmplifier() + 1)));
            button(LIST_SLOTS[i], Icons.effect(player, e.getType(), name, List.of(
                    Msg.item("<gray>Durée : <white>" + Values.duration(e.getDuration())),
                    Component.empty(),
                    Msg.item("<yellow>Maj + clic <gray>: retirer"))), c -> {
                if (!c.isShiftClick()) return;
                change(p -> {
                    List<PotionEffect> next = new ArrayList<>(p.customEffects());
                    if (index >= next.size() || !next.get(index).equals(e)) {
                        invalid("les effets ont changé entre-temps, recommence");
                        return null;
                    }
                    next.remove(index);
                    return with(p, p.customColor(), next);
                });
            });
        }

        button(INFO, Icons.of(Material.BOOK, "<gold><bold>Potion",
                "<gray>Potion de base : <white>" + (cur.potion() == null ? "aucune" : cur.potion().getKey().getKey()),
                "<gray>Une flèche à effet applique ses effets",
                "<gray>(au huitième de leur durée, comme en jeu)."), null);
    }

    private void pickEffect() {
        Pickers.effect(player, type -> adjustEffect(type, false, spec -> addEffect(type, spec)), this::open);
    }

    private boolean addEffect(PotionEffectType type, Values.EffectSpec spec) {
        PotionEffect effect = new PotionEffect(type, spec.ticks(), spec.amplifier());
        return apply(p -> {
            if (p.customEffects().size() >= MAX_EFFECTS) {
                invalid(MAX_EFFECTS + " effets au plus");
                return null;
            }
            List<PotionEffect> next = new ArrayList<>(p.customEffects());
            next.add(effect);
            return with(p, p.customColor(), next);
        });
    }

    /** Modifie les contenus de la potion (null = refusé, message déjà envoyé). */
    private boolean apply(Function<PotionContents, PotionContents> f) {
        return plugin.editor().apply(target, it -> {
            PotionContents next = f.apply(contents(it));
            if (next == null) return false;
            it.setData(DataComponentTypes.POTION_CONTENTS, next);
            return true;
        });
    }

    private void change(Function<PotionContents, PotionContents> f) {
        apply(f);
        refresh();
    }
}
