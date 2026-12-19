package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.edit.EditTarget;
import fr.andariell.itemcustomizer.edit.Values;
import fr.andariell.itemcustomizer.text.Msg;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Consumable;
import io.papermc.paper.datacomponent.item.DamageResistant;
import io.papermc.paper.datacomponent.item.DeathProtection;
import io.papermc.paper.datacomponent.item.Equippable;
import io.papermc.paper.datacomponent.item.FoodProperties;
import io.papermc.paper.datacomponent.item.UseCooldown;
import io.papermc.paper.datacomponent.item.consumable.ConsumeEffect;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.keys.tags.DamageTypeTagKeys;
import io.papermc.paper.registry.tag.TagKey;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.damage.DamageType;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;

/**
 * Composants qui changent le comportement de l'item : se mange (avec des effets), se porte, protège de la mort comme
 * un totem, permet de planer, résiste au feu ou aux explosions, temps de recharge après usage.
 */
final class ComponentsMenu extends EditorMenu {

    private static final int FOOD = 10, NUTRITION = 11, DURATION = 12, ALWAYS_EAT = 13, EFFECTS = 14;
    private static final int EQUIP = 28, ASSET = 29, TOTEM = 30, GLIDER = 31, RESIST = 32, COOLDOWN = 33;
    static final float MAX_CONSUME_SECONDS = 60, MAX_COOLDOWN_SECONDS = 3600;
    static final int MAX_CONSUME_EFFECTS = 16;

    /** Emplacements proposés pour « se porte », dans l'ordre du cycle (null = ne se porte pas). */
    private static final EquipmentSlot[] EQUIP_SLOTS = {null, EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET};

    ComponentsMenu(ItemCustomizerPlugin plugin, EditTarget target) {
        super(plugin, target, "<dark_aqua><bold>Composants spéciaux");
    }

    @Override
    protected void draw(ItemStack item) {
        drawFood(item);
        drawEquippable(item);
        drawTotem(item);
        drawGlider(item);
        drawResistance(item);
        drawCooldown(item);
    }

    // ------------------------------------------------------------------ nourriture

    private void drawFood(ItemStack item) {
        FoodProperties food = item.getData(DataComponentTypes.FOOD);
        Consumable consumable = item.getData(DataComponentTypes.CONSUMABLE);
        boolean edible = food != null && consumable != null;

        button(FOOD, Icons.glow(Icons.of(Material.COOKED_BEEF, "<white><bold>Comestible",
                "<gray>Actuel : " + Icons.onOff(edible),
                "<gray>N'importe quel item se mange (clic",
                "<gray>droit maintenu) et nourrit.",
                "",
                "<yellow>Clic gauche <gray>: activer / désactiver",
                "<yellow>Clic droit <gray>: comme l'item normal"), edible), c -> edit(it -> {
            if (c.isRightClick()) {
                it.resetData(DataComponentTypes.FOOD);
                it.resetData(DataComponentTypes.CONSUMABLE);
            } else if (edible) {
                it.unsetData(DataComponentTypes.FOOD);
                it.unsetData(DataComponentTypes.CONSUMABLE);
            } else {
                if (food == null) {
                    it.setData(DataComponentTypes.FOOD, FoodProperties.food().nutrition(4).saturation(2.4f).build());
                }
                if (consumable == null) it.setData(DataComponentTypes.CONSUMABLE, Consumable.consumable().build());
            }
            return true;
        }));
        if (!edible) return; // les réglages ne s'affichent que pour un item comestible

        button(NUTRITION, Icons.of(Material.BREAD, "<white><bold>Nourriture et saturation",
                "<gray>Nourriture : <white>" + food.nutrition() + " <dark_gray>(2 = une cuisse)",
                "<gray>Saturation : <white>" + Values.number(food.saturation()),
                "<dark_gray>Steak : 8 et 12,8 ; pomme : 4 et 2,4.",
                "",
                "<yellow>Clic : régler"), c -> adjustItem("<dark_aqua><bold>Nourriture et saturation", List.of(
                        ValueMenu.field("Nourriture (2 = une cuisse)", Material.BREAD, 0, 20, String::valueOf, 1, 4)
                                .value(food.nutrition()),
                        // En dixièmes : la saturation de Minecraft a souvent une décimale (12,8 pour le steak).
                        ValueMenu.field("Saturation", Material.GOLDEN_CARROT, 0, 200, v -> Values.number(v / 10.0), 1, 10)
                                .value(Math.round(food.saturation() * 10))),
                v -> it -> {
                    FoodProperties current = it.getData(DataComponentTypes.FOOD);
                    if (current == null) return invalid("l'item n'est plus comestible");
                    it.setData(DataComponentTypes.FOOD, current.toBuilder().nutrition((int) v[0])
                            .saturation(v[1] / 10f).build());
                    return true;
                }));

        button(DURATION, Icons.of(Material.CLOCK, "<white><bold>Durée et animation",
                "<gray>Durée : <white>" + Values.number(consumable.consumeSeconds()) + " s",
                "<gray>Animation : <white>" + consumable.animation().name().toLowerCase(java.util.Locale.ROOT),
                "",
                "<yellow>Clic gauche <gray>: régler la durée",
                "<yellow>Clic droit <gray>: animation suivante"), c -> {
            if (c.isRightClick()) {
                ItemUseAnimation[] all = ItemUseAnimation.values();
                ItemUseAnimation next = all[(consumable.animation().ordinal() + 1) % all.length];
                edit(it -> updateConsumable(it, b -> b.animation(next)));
            } else {
                // En ticks (0,05 s), l'unité de Minecraft.
                adjustItem("<dark_aqua><bold>Durée pour consommer", List.of(ValueMenu.field("Durée", Material.CLOCK,
                                1, Math.round(MAX_CONSUME_SECONDS * 20), Values::ticks, 1, 20, 200)
                        .value(Math.round(consumable.consumeSeconds() * 20))),
                        v -> it -> updateConsumable(it, b -> b.consumeSeconds(v[0] / 20f)));
            }
        });

        button(ALWAYS_EAT, Icons.glow(Icons.of(Material.GOLDEN_CARROT, "<white><bold>Toujours mangeable",
                "<gray>Actuel : " + Icons.onOff(food.canAlwaysEat()),
                "<gray>Se mange même sans avoir faim.",
                "",
                "<yellow>Clic : activer / désactiver"), food.canAlwaysEat()), c -> edit(it -> {
            FoodProperties current = it.getData(DataComponentTypes.FOOD);
            if (current == null) return invalid("l'item n'est plus comestible");
            it.setData(DataComponentTypes.FOOD, current.toBuilder().canAlwaysEat(!current.canAlwaysEat()).build());
            return true;
        }));

        List<Component> effectLore = new ArrayList<>();
        List<ConsumeEffect> effects = consumable.consumeEffects();
        if (effects.isEmpty()) effectLore.add(Msg.item("<dark_gray>Aucun effet."));
        for (ConsumeEffect e : effects) effectLore.add(describe(e));
        effectLore.add(Component.empty());
        effectLore.add(Msg.item("<yellow>Clic gauche <gray>: ajouter un effet"));
        effectLore.add(Msg.item("<yellow>Maj + clic <gray>: retirer tous les effets"));
        button(EFFECTS, Icons.of(Material.POTION, Msg.item("<white><bold>Effets en mangeant"), effectLore), c -> {
            if (c.isShiftClick()) {
                edit(it -> updateConsumable(it, b -> b.effects(List.of())));
            } else if (c.isLeftClick()) {
                Pickers.effect(player, this::askEffect, this::open);
            }
        });
    }

    private void askEffect(PotionEffectType type) {
        adjustEffect(type, true, spec -> plugin.editor().apply(target, it -> {
                    Consumable current = it.getData(DataComponentTypes.CONSUMABLE);
                    if (current != null && current.consumeEffects().size() >= MAX_CONSUME_EFFECTS) {
                        return invalid(MAX_CONSUME_EFFECTS + " effets au maximum");
                    }
                    PotionEffect effect = new PotionEffect(type, spec.ticks(), spec.amplifier());
                    return updateConsumable(it, b -> b.addEffect(
                            ConsumeEffect.applyStatusEffects(List.of(effect), spec.chance())));
                }));
    }

    private boolean updateConsumable(ItemStack it, java.util.function.Consumer<Consumable.Builder> change) {
        Consumable current = it.getData(DataComponentTypes.CONSUMABLE);
        if (current == null) return invalid("l'item n'est plus comestible");
        Consumable.Builder b = current.toBuilder();
        change.accept(b);
        it.setData(DataComponentTypes.CONSUMABLE, b.build());
        return true;
    }

    private static Component describe(ConsumeEffect e) {
        if (e instanceof ConsumeEffect.ApplyStatusEffects apply) {
            Component line = Component.empty();
            for (PotionEffect p : apply.effects()) {
                line = line.append(Msg.item("<gray>• ")).append(Pickers.effectName(p.getType()))
                        .append(Msg.item(" <white>" + (p.getAmplifier() + 1) + " <gray>(" + Values.duration(p.getDuration()) + ")"));
            }
            if (apply.probability() < 1) line = line.append(Msg.item(" <dark_gray>" + Values.number(apply.probability() * 100) + " %"));
            return line;
        }
        if (e instanceof ConsumeEffect.ClearAllStatusEffects) return Msg.item("<gray>• retire tous les effets");
        return Msg.item("<gray>• autre effet <dark_gray>(" + e.getClass().getSimpleName() + ")");
    }

    // ------------------------------------------------------------------ porté

    private void drawEquippable(ItemStack item) {
        Equippable eq = item.getData(DataComponentTypes.EQUIPPABLE);
        EquipmentSlot slot = eq == null ? null : eq.slot();
        button(EQUIP, Icons.of(Material.LEATHER_HELMET, "<white><bold>Se porte",
                "<gray>Actuel : <white>" + slotName(slot),
                "<gray>Sur la tête, n'importe quel item",
                "<gray>s'affiche. Ailleurs, il faut une",
                "<gray>texture portée venant d'un pack.",
                "",
                "<yellow>Clic gauche <gray>: emplacement suivant",
                "<yellow>Clic droit <gray>: comme l'item normal"), c -> edit(it -> {
            if (c.isRightClick()) {
                it.resetData(DataComponentTypes.EQUIPPABLE);
                return true;
            }
            int i = 0;
            while (i < EQUIP_SLOTS.length && EQUIP_SLOTS[i] != slot) i++;
            EquipmentSlot next = EQUIP_SLOTS[(i + 1) % EQUIP_SLOTS.length];
            if (next == null) {
                it.unsetData(DataComponentTypes.EQUIPPABLE);
            } else {
                Equippable.Builder b = Equippable.equippable(next).swappable(true).dispensable(true).damageOnHurt(false);
                if (eq != null && eq.assetId() != null) b.assetId(eq.assetId());
                it.setData(DataComponentTypes.EQUIPPABLE, b.build());
            }
            return true;
        }));

        if (eq == null) return;
        Key asset = eq.assetId();
        button(ASSET, Icons.of(Material.ARMOR_STAND, "<white><bold>Texture portée",
                "<gray>Actuelle : " + (asset == null ? "<dark_gray>aucune" : "<white>" + asset.asString()),
                "<gray>Texture d'armure d'un pack",
                "<gray>(<white>monpack:armure_feu</white>).",
                "",
                "<yellow>Clic gauche <gray>: choisir",
                "<yellow>Clic droit <gray>: aucune"), c -> {
            if (c.isRightClick()) {
                edit(it -> updateEquippable(it, null));
            } else {
                ask(Question.word("Texture portée", "Texture", asset == null ? null : asset.asString(),
                        "<yellow>Par exemple <white>monpack:armure_feu</white>."), text -> plugin.editor().apply(target, it -> {
                            Key key = Values.key(text);
                            if (key == null) return invalid("identifiant attendu, comme monpack:armure_feu");
                            return updateEquippable(it, key);
                        }));
            }
        });
    }

    private boolean updateEquippable(ItemStack it, Key asset) {
        Equippable current = it.getData(DataComponentTypes.EQUIPPABLE);
        if (current == null) return invalid("l'item ne se porte plus");
        it.setData(DataComponentTypes.EQUIPPABLE, current.toBuilder().assetId(asset).build());
        return true;
    }

    private static String slotName(EquipmentSlot slot) {
        if (slot == null) return "non";
        return switch (slot) {
            case HEAD -> "tête";
            case CHEST -> "torse";
            case LEGS -> "jambes";
            case FEET -> "pieds";
            case HAND -> "main principale";
            case OFF_HAND -> "seconde main";
            case BODY -> "corps d'un animal";
            case SADDLE -> "selle";
        };
    }

    // ------------------------------------------------------------------ totem, planeur, résistance, recharge

    private void drawTotem(ItemStack item) {
        boolean on = item.hasData(DataComponentTypes.DEATH_PROTECTION);
        button(TOTEM, Icons.glow(Icons.of(Material.TOTEM_OF_UNDYING, "<white><bold>Protection contre la mort",
                "<gray>Actuel : " + Icons.onOff(on),
                "<gray>Tenu en main, il sauve de la mort",
                "<gray>comme un totem (avec les mêmes",
                "<gray>effets), puis disparaît.",
                "",
                "<yellow>Clic : activer / désactiver"), on), c -> edit(it -> {
            if (on) {
                it.unsetData(DataComponentTypes.DEATH_PROTECTION);
            } else {
                // Effets du totem de Minecraft : tout retirer, puis régénération II 45 s, absorption II 5 s,
                // résistance au feu 40 s.
                it.setData(DataComponentTypes.DEATH_PROTECTION, DeathProtection.deathProtection(List.of(
                        ConsumeEffect.clearAllStatusEffects(),
                        ConsumeEffect.applyStatusEffects(List.of(
                                new PotionEffect(PotionEffectType.REGENERATION, 900, 1),
                                new PotionEffect(PotionEffectType.ABSORPTION, 100, 1),
                                new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 800, 0)), 1f))));
            }
            return true;
        }));
    }

    private void drawGlider(ItemStack item) {
        boolean on = item.hasData(DataComponentTypes.GLIDER);
        button(GLIDER, Icons.glow(Icons.of(Material.ELYTRA, "<white><bold>Planeur",
                "<gray>Actuel : " + Icons.onOff(on),
                "<gray>Permet de planer comme des élytres.",
                "<dark_gray>Il doit aussi se porter sur le torse",
                "<dark_gray>(voir « Se porte »).",
                "",
                "<yellow>Clic : activer / désactiver"), on), c -> edit(it -> {
            if (on) it.unsetData(DataComponentTypes.GLIDER);
            else it.setData(DataComponentTypes.GLIDER);
            return true;
        }));
    }

    private void drawResistance(ItemStack item) {
        DamageResistant resistant = item.getData(DataComponentTypes.DAMAGE_RESISTANT);
        TagKey<DamageType> tag = resistant == null ? null
                : resistant.types() instanceof io.papermc.paper.registry.tag.Tag<DamageType> t ? t.tagKey() : null;
        String now = resistant == null ? "<dark_gray>aucune"
                : DamageTypeTagKeys.IS_FIRE.equals(tag) ? "<gold>feu et lave"
                : DamageTypeTagKeys.IS_EXPLOSION.equals(tag) ? "<red>explosions" : "<white>autre";
        button(RESIST, Icons.of(Material.NETHERITE_INGOT, "<white><bold>Indestructible au sol",
                "<gray>Actuel : " + now,
                "<gray>Jeté par terre, l'item résiste au feu",
                "<gray>et à la lave (comme la netherite) ou",
                "<gray>aux explosions.",
                "",
                "<yellow>Clic : aucune → feu → explosions"), c -> edit(it -> {
            TagKey<DamageType> next = tag == null ? DamageTypeTagKeys.IS_FIRE
                    : DamageTypeTagKeys.IS_FIRE.equals(tag) ? DamageTypeTagKeys.IS_EXPLOSION : null;
            if (next == null) {
                it.resetData(DataComponentTypes.DAMAGE_RESISTANT);
            } else {
                var registry = RegistryAccess.registryAccess().getRegistry(RegistryKey.DAMAGE_TYPE);
                it.setData(DataComponentTypes.DAMAGE_RESISTANT, DamageResistant.damageResistant(registry.getTag(next)));
            }
            return true;
        }));
    }

    private void drawCooldown(ItemStack item) {
        UseCooldown cooldown = item.getData(DataComponentTypes.USE_COOLDOWN);
        button(COOLDOWN, Icons.of(Material.CLOCK, "<white><bold>Temps de recharge",
                "<gray>Actuel : " + (cooldown == null ? "<dark_gray>aucun" : "<white>" + Values.time(cooldown.seconds())),
                "<gray>Après usage (manger, lancer...),",
                "<gray>l'item est grisé pendant ce temps.",
                "<dark_gray>Les actions au clic droit ont leur",
                "<dark_gray>propre temps de recharge.",
                "",
                "<yellow>Clic gauche <gray>: régler",
                "<yellow>Clic droit <gray>: aucun"), c -> {
            if (c.isRightClick()) {
                edit(it -> {
                    it.resetData(DataComponentTypes.USE_COOLDOWN);
                    return true;
                });
            } else {
                adjustItem("<dark_aqua><bold>Temps de recharge", List.of(ValueMenu.field("Temps de recharge",
                                Material.CLOCK, 1, Math.round(MAX_COOLDOWN_SECONDS * 20), Values::ticks, 1, 20, 1200)
                        .value(cooldown == null ? 100 : Math.round(cooldown.seconds() * 20))),
                        v -> it -> {
                            it.setData(DataComponentTypes.USE_COOLDOWN, UseCooldown.useCooldown(v[0] / 20f).build());
                            return true;
                        });
            }
        });
    }
}
