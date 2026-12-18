package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.action.ActionStore;
import fr.andariell.itemcustomizer.action.ItemBehavior;
import fr.andariell.itemcustomizer.action.ItemBehavior.Passive;
import fr.andariell.itemcustomizer.action.ItemBehavior.Slot;
import fr.andariell.itemcustomizer.edit.EditTarget;
import fr.andariell.itemcustomizer.edit.Values;
import fr.andariell.itemcustomizer.text.Msg;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Effets passifs : un effet de potion tant que l'item est porté ou tenu (vitesse avec des bottes, vision nocturne
 * avec une relique dans l'inventaire...). Enregistrés dans le comportement signé, appliqués par PassiveEffects.
 */
final class PassivesMenu extends EditorMenu {

    private static final int ADD = 10, CLEAR = 16, STATUS = 49;
    private static final int[] LIST_SLOTS = {19, 20, 21, 22, 23, 24, 25, 28};

    PassivesMenu(ItemCustomizerPlugin plugin, EditTarget target) {
        super(plugin, target, "<dark_aqua><bold>Effets passifs");
    }

    private static Material slotIcon(Slot s) {
        return switch (s) {
            case MAIN -> Material.IRON_SWORD;
            case SECONDAIRE -> Material.SHIELD;
            case MAINS -> Material.STICK;
            case TETE -> Material.IRON_HELMET;
            case TORSE -> Material.IRON_CHESTPLATE;
            case JAMBES -> Material.IRON_LEGGINGS;
            case PIEDS -> Material.IRON_BOOTS;
            case ARMURE -> Material.ARMOR_STAND;
            case INVENTAIRE -> Material.CHEST;
        };
    }

    @Override
    protected void draw(ItemStack item) {
        ActionStore store = plugin.actions().store();
        ActionStore.Read read = store.read(item);
        ItemStack problem = Icons.behaviorProblem(store.available(), read.status());
        ItemBehavior b = read.status() == ActionStore.Status.VALID ? read.behavior() : ItemBehavior.empty();

        boolean full = b.passives().size() >= ItemBehavior.MAX_PASSIVES;
        button(ADD, Icons.of(Material.BREWING_STAND, "<white><bold>Ajouter un effet",
                "<gray>Effets : <white>" + b.passives().size() + "/" + ItemBehavior.MAX_PASSIVES,
                "<gray>Choisis l'effet, puis où l'item doit",
                "<gray>être (en main, porté, inventaire),",
                "<gray>puis le niveau.",
                "",
                full ? "<red>Nombre maximal atteint." : "<yellow>Clic : choisir"), full ? null : c -> pickEffect());
        if (!b.passives().isEmpty()) {
            button(CLEAR, Icons.of(Material.LAVA_BUCKET, "<red><bold>Tout retirer", "", "<yellow>Maj + clic : confirmer"),
                    c -> {
                        if (c.isShiftClick()) change(cur -> List.of());
                    });
        }

        List<Passive> list = b.passives();
        for (int i = 0; i < list.size() && i < LIST_SLOTS.length; i++) {
            Passive passive = list.get(i);
            int index = i;
            PotionEffectType type = RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT)
                    .get(Key.key(passive.effect()));
            Component name = type != null ? Pickers.effectName(type)
                    : Msg.item("<red><e> (inconnu)", Msg.ph("e", passive.effect()));
            ItemStack icon = Icons.of(slotIcon(passive.slot()), name.append(Component.text(" " + (passive.amplifier() + 1))),
                    List.of(Msg.item("<gray>" + passive.slot().label),
                            Component.empty(),
                            Msg.item("<yellow>Maj + clic <gray>: retirer")));
            button(LIST_SLOTS[i], type != null ? Icons.effect(player, type.key(), icon) : icon, c -> {
                if (!c.isShiftClick()) return;
                change(cur -> {
                    if (index >= cur.size() || !cur.get(index).equals(passive)) {
                        invalid("les effets de l'item ont changé entre-temps, recommence");
                        return null;
                    }
                    List<Passive> next = new ArrayList<>(cur);
                    next.remove(index);
                    return next;
                });
            });
        }

        button(STATUS, problem != null ? problem : Icons.of(Material.BOOK, "<gold><bold>Effets passifs",
                "<gray>Actifs tant que l'item est à sa place,",
                "<gray>renouvelés chaque seconde, retirés",
                "<gray>quand il la quitte (une potion bue",
                "<gray>par le joueur n'est pas touchée).",
                "<gray>Signés par le serveur, comme les actions."), null);
    }

    private void pickEffect() {
        Pickers.effect(player, this::pickSlot, this::open);
    }

    private void pickSlot(PotionEffectType type) {
        List<PickerMenu.Option<Slot>> options = new ArrayList<>();
        for (Slot s : Slot.values()) {
            options.add(new PickerMenu.Option<>(Icons.of(slotIcon(s), "<white>" + s.label, "", "<yellow>Clic : choisir"), s));
        }
        new PickerMenu<>(player, "<dark_aqua><bold>Où doit être l'item ?", options,
                slot -> adjust("<dark_aqua><bold>Niveau de l'effet", List.of(ValueMenu.field("Niveau", Material.POTION,
                        1, Values.MAX_EFFECT_LEVEL, String::valueOf, 1, 10).value(1)), v -> {
                    Passive passive = new Passive(slot, type.getKey().asString(), (int) v[0] - 1);
                    return plugin.actions().change(target, b -> {
                        List<Passive> next = new ArrayList<>(b.passives());
                        next.add(passive);
                        return b.withPassives(next);
                    });
                }), this::pickEffect).open();
    }

    private void change(Function<List<Passive>, List<Passive>> f) {
        plugin.actions().change(target, b -> {
            List<Passive> next = f.apply(b.passives());
            return next == null ? null : b.withPassives(next);
        });
        refresh();
    }
}
