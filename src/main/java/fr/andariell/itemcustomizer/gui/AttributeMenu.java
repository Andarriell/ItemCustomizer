package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.edit.EditTarget;
import fr.andariell.itemcustomizer.edit.Values;
import fr.andariell.itemcustomizer.text.Msg;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.attribute.AttributeModifier.Operation;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Attributs de l'item : dégâts, vitesse d'attaque, armure, santé max, vitesse... selon l'endroit où il est porté.
 * Minecraft remplace les attributs de base d'un item dès qu'on lui en donne : on part donc toujours de ses attributs
 * actuels (base comprise) pour qu'une épée garde ses dégâts.
 */
final class AttributeMenu extends EditorMenu {

    private static final int ADD = 10, DEFAULTS = 14, NONE = 16;
    private static final int[] LIST_SLOTS = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};
    static final double MAX_AMOUNT = 10_000;
    /** Au-delà, l'item devient lourd à enregistrer et à envoyer, sans intérêt en jeu. */
    static final int MAX_MODIFIERS = 32;

    /** Endroits où l'item doit être pour que l'attribut s'applique. */
    private record Group(EquipmentSlotGroup group, Material icon, String name) {
    }

    private static final List<Group> GROUPS = List.of(
            new Group(EquipmentSlotGroup.MAINHAND, Material.IRON_SWORD, "Main principale"),
            new Group(EquipmentSlotGroup.OFFHAND, Material.SHIELD, "Seconde main"),
            new Group(EquipmentSlotGroup.HAND, Material.STICK, "Une des deux mains"),
            new Group(EquipmentSlotGroup.HEAD, Material.IRON_HELMET, "Tête"),
            new Group(EquipmentSlotGroup.CHEST, Material.IRON_CHESTPLATE, "Torse"),
            new Group(EquipmentSlotGroup.LEGS, Material.IRON_LEGGINGS, "Jambes"),
            new Group(EquipmentSlotGroup.FEET, Material.IRON_BOOTS, "Pieds"),
            new Group(EquipmentSlotGroup.ARMOR, Material.CHAINMAIL_CHESTPLATE, "N'importe quelle pièce d'armure"),
            new Group(EquipmentSlotGroup.BODY, Material.LEATHER_HORSE_ARMOR, "Corps d'un animal (armure de cheval...)"),
            new Group(EquipmentSlotGroup.ANY, Material.NETHER_STAR, "Partout (porté ou en main)"));

    /** Icônes des attributs courants (les autres ont une feuille de papier). */
    private static final Map<String, Material> ATTRIBUTE_ICONS = Map.ofEntries(
            Map.entry("attack_damage", Material.IRON_SWORD), Map.entry("attack_speed", Material.GOLDEN_SWORD),
            Map.entry("attack_knockback", Material.PISTON), Map.entry("armor", Material.IRON_CHESTPLATE),
            Map.entry("armor_toughness", Material.DIAMOND_CHESTPLATE), Map.entry("max_health", Material.GOLDEN_APPLE),
            Map.entry("movement_speed", Material.SUGAR), Map.entry("knockback_resistance", Material.ANVIL),
            Map.entry("luck", Material.RABBIT_FOOT), Map.entry("scale", Material.SLIME_BALL),
            Map.entry("jump_strength", Material.RABBIT_HIDE), Map.entry("safe_fall_distance", Material.FEATHER),
            Map.entry("block_interaction_range", Material.SPYGLASS), Map.entry("entity_interaction_range", Material.LEAD),
            Map.entry("mining_efficiency", Material.DIAMOND_PICKAXE), Map.entry("gravity", Material.ANVIL),
            Map.entry("oxygen_bonus", Material.TURTLE_HELMET), Map.entry("burning_time", Material.BLAZE_POWDER));

    AttributeMenu(ItemCustomizerPlugin plugin, EditTarget target) {
        super(plugin, target, "<dark_aqua><bold>Attributs");
    }

    private static List<ItemAttributeModifiers.Entry> modifiers(ItemStack item) {
        ItemAttributeModifiers mods = item.getData(DataComponentTypes.ATTRIBUTE_MODIFIERS);
        return mods == null ? new ArrayList<>() : new ArrayList<>(mods.modifiers());
    }

    @Override
    protected void draw(ItemStack item) {
        List<ItemAttributeModifiers.Entry> mods = modifiers(item);
        boolean custom = item.isDataOverridden(DataComponentTypes.ATTRIBUTE_MODIFIERS);

        button(ADD, Icons.of(Material.ANVIL, "<white><bold>Ajouter un attribut",
                "<gray>Dégâts, armure, santé max, vitesse...",
                "<gray>Les attributs de base de l'item sont",
                "<gray>gardés (une épée garde ses dégâts).",
                "",
                "<yellow>Clic : choisir"), c -> pickAttribute());
        button(DEFAULTS, Icons.of(Material.BOOK, "<white><bold>Attributs par défaut",
                custom ? "<gray>Remet les attributs normaux de l'item." : "<dark_gray>L'item a déjà ses attributs normaux.",
                "",
                custom ? "<yellow>Maj + clic : confirmer" : ""), custom ? c -> {
            if (c.isShiftClick()) edit(it -> {
                it.resetData(DataComponentTypes.ATTRIBUTE_MODIFIERS);
                return true;
            });
        } : null);
        button(NONE, Icons.of(Material.BARRIER, "<white><bold>Aucun attribut",
                "<gray>Retire tous les attributs, y compris",
                "<gray>ceux de base (dégâts d'une épée...).",
                "",
                "<yellow>Maj + clic : confirmer"), c -> {
            if (c.isShiftClick()) edit(it -> {
                it.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.itemAttributes().build());
                return true;
            });
        });

        for (int i = 0; i < mods.size() && i < LIST_SLOTS.length; i++) {
            ItemAttributeModifiers.Entry e = mods.get(i);
            AttributeModifier m = e.modifier();
            int index = i;
            button(LIST_SLOTS[i], Icons.of(icon(e.attribute()), name(e.attribute()), List.of(
                    Msg.item("<gray>Valeur : <white>" + Msg.escape(format(m.getOperation(), m.getAmount()))),
                    Msg.item("<gray>Opération : <white>" + operationName(m.getOperation())),
                    Msg.item("<gray>Actif : <white>" + groupName(e.getGroup())),
                    Msg.item("<dark_gray>" + e.attribute().getKey().asString()),
                    Component.empty(),
                    Msg.item("<yellow>Clic gauche <gray>: changer la valeur"),
                    Msg.item("<yellow>Maj + clic <gray>: retirer"))), c -> {
                if (c.isShiftClick()) {
                    edit(it -> replace(it, index, e, null));
                } else if (c.isLeftClick()) {
                    askAmount(e.attribute(), e.getGroup(), m.getOperation(), m.getAmount(),
                            amount -> it -> replace(it, index, e, amount));
                }
            });
        }
    }

    // ------------------------------------------------------------------ ajout : attribut → emplacement → opération → valeur

    private void pickAttribute() {
        List<PickerMenu.Option<Attribute>> options = new ArrayList<>();
        RegistryAccess.registryAccess().getRegistry(RegistryKey.ATTRIBUTE).stream()
                .sorted(Comparator.comparing(a -> a.getKey().asString()))
                .forEach(a -> options.add(new PickerMenu.Option<>(Icons.of(icon(a), name(a), List.of(
                        Msg.item("<dark_gray>" + a.getKey().asString()),
                        Component.empty(),
                        Msg.item("<yellow>Clic : choisir"))), a)));
        new PickerMenu<>(player, "<dark_aqua><bold>Choisir un attribut", options,
                this::pickGroup, this::open).open();
    }

    private void pickGroup(Attribute attribute) {
        List<PickerMenu.Option<EquipmentSlotGroup>> options = new ArrayList<>();
        for (Group g : GROUPS) {
            options.add(new PickerMenu.Option<>(Icons.of(g.icon(), "<white>" + g.name(),
                    "<gray>L'attribut s'applique quand l'item", "<gray>est à cet endroit.", "", "<yellow>Clic : choisir"),
                    g.group()));
        }
        new PickerMenu<>(player, "<dark_aqua><bold>Où l'item doit-il être ?", options,
                group -> pickOperation(attribute, group), this::pickAttribute).open();
    }

    private void pickOperation(Attribute attribute, EquipmentSlotGroup group) {
        List<PickerMenu.Option<Operation>> options = List.of(
                new PickerMenu.Option<>(Icons.of(Material.LIME_DYE, "<white>Ajouter une valeur",
                        "<gray>Ex. <white>+5</white> dégâts, <white>+4</white> santé (2 cœurs).",
                        "", "<yellow>Clic : choisir"), Operation.ADD_NUMBER),
                new PickerMenu.Option<>(Icons.of(Material.YELLOW_DYE, "<white>Pourcentage de la base",
                        "<gray>Ex. <white>+20 %</white> de la vitesse de base.",
                        "<gray>Plusieurs bonus de ce type s'additionnent.",
                        "", "<yellow>Clic : choisir"), Operation.ADD_SCALAR),
                new PickerMenu.Option<>(Icons.of(Material.ORANGE_DYE, "<white>Multiplier le total",
                        "<gray>Ex. <white>+50 %</white> du total, appliqué en dernier.",
                        "<gray>Plusieurs bonus de ce type se multiplient.",
                        "", "<yellow>Clic : choisir"), Operation.MULTIPLY_SCALAR_1));
        new PickerMenu<>(player, "<dark_aqua><bold>Type de bonus", options,
                op -> askAmount(attribute, group, op, Double.NaN, amount -> it -> add(it, attribute, group, op, amount)),
                () -> pickGroup(attribute)).open();
    }

    /**
     * Demande la valeur (en % pour les opérations en pourcentage, plus parlant que le 0,5 que stocke Minecraft) puis
     * applique la modification construite par {@code change}.
     */
    private void askAmount(Attribute attribute, EquipmentSlotGroup group, Operation op, double current,
                           java.util.function.DoubleFunction<java.util.function.Predicate<ItemStack>> change) {
        boolean percent = op != Operation.ADD_NUMBER;
        // En millièmes de la valeur stockée : 0,01 de vitesse ou 1 % (0,01 stocké = 10 millièmes) sans arrondi.
        long start = Double.isNaN(current) ? (percent ? 100 : 1000) : Math.round(current * 1000);
        java.util.function.LongFunction<String> format = percent
                ? v -> (v > 0 ? "+" : "") + Values.number(v / 10.0) + " %"
                : v -> (v > 0 ? "+" : "") + Values.number(v / 1000.0);
        long bound = Math.round(MAX_AMOUNT * 1000);
        adjustItem("<dark_aqua><bold>" + Msg.escape(attribute.getKey().getKey()) + " <gray>(" + groupName(group).toLowerCase(Locale.ROOT) + ")",
                List.of(ValueMenu.field(percent ? "Valeur en % (négative = malus)" : "Valeur (négative = malus)",
                        icon(attribute), -bound, bound, format, 10, 100, 1000).value(start)), v -> it -> {
                    if (v[0] == 0) return invalid("une valeur de 0 n'a aucun effet");
                    // Valeur inchangée : on garde l'exacte d'origine (0,0125 ne devient pas 0,013).
                    double amount = !Double.isNaN(current) && v[0] == start ? current : v[0] / 1000.0;
                    return change.apply(amount).test(it);
                });
    }

    private boolean add(ItemStack it, Attribute attribute, EquipmentSlotGroup group, Operation op, double amount) {
        List<ItemAttributeModifiers.Entry> mods = modifiers(it);
        if (mods.size() >= MAX_MODIFIERS) return invalid(MAX_MODIFIERS + " attributs au maximum par item");
        ItemAttributeModifiers.Builder b = rebuild(mods, -1, null);
        b.addModifier(attribute, new AttributeModifier(newKey(attribute, group), amount, op, group), group);
        it.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, b.build());
        return true;
    }

    /**
     * Remplace la valeur du modificateur {@code index} (null = le retirer). {@code expected} vérifie que la liste n'a
     * pas changé entre l'affichage et la réponse dans le chat.
     */
    private boolean replace(ItemStack it, int index, ItemAttributeModifiers.Entry expected, Double amount) {
        List<ItemAttributeModifiers.Entry> mods = modifiers(it);
        if (index >= mods.size() || !mods.get(index).modifier().getKey().equals(expected.modifier().getKey())) {
            return invalid("les attributs de l'item ont changé entre-temps, recommence");
        }
        it.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, rebuild(mods, index, amount).build());
        return true;
    }

    /** Recopie la liste en sautant (amount null) ou en modifiant l'entrée {@code index}. */
    private static ItemAttributeModifiers.Builder rebuild(List<ItemAttributeModifiers.Entry> mods, int index, Double amount) {
        ItemAttributeModifiers.Builder b = ItemAttributeModifiers.itemAttributes();
        for (int i = 0; i < mods.size(); i++) {
            ItemAttributeModifiers.Entry e = mods.get(i);
            AttributeModifier m = e.modifier();
            if (i == index) {
                if (amount == null) continue;
                m = new AttributeModifier(m.getKey(), amount, m.getOperation(), e.getGroup());
            }
            if (e.display() != null) b.addModifier(e.attribute(), m, e.getGroup(), e.display());
            else b.addModifier(e.attribute(), m, e.getGroup());
        }
        return b;
    }

    /**
     * Identifiant unique du modificateur : deux modificateurs du même attribut avec le même identifiant ne se
     * cumulent pas (le second remplace le premier sur le joueur), d'où le suffixe aléatoire.
     */
    private static NamespacedKey newKey(Attribute attribute, EquipmentSlotGroup group) {
        String path = attribute.getKey().getKey().replaceAll("[^a-z0-9_.-]", "_") + "."
                + group.toString().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_") + "."
                + HexFormat.of().toHexDigits(ThreadLocalRandom.current().nextInt());
        return new NamespacedKey("itemcustomizer", path);
    }

    // ------------------------------------------------------------------ affichage

    private static Component name(Attribute a) {
        return Component.translatable(a.translationKey()).color(net.kyori.adventure.text.format.NamedTextColor.WHITE);
    }

    private static Material icon(Attribute a) {
        return ATTRIBUTE_ICONS.getOrDefault(a.getKey().getKey(), Material.PAPER);
    }

    static String format(Operation op, double amount) {
        String sign = amount >= 0 ? "+" : "";
        return op == Operation.ADD_NUMBER ? sign + Values.number(amount) : sign + Values.number(amount * 100) + " %";
    }

    private static String operationName(Operation op) {
        return switch (op) {
            case ADD_NUMBER -> "ajouter";
            case ADD_SCALAR -> "pourcentage de la base";
            case MULTIPLY_SCALAR_1 -> "multiplier le total";
        };
    }

    private static String groupName(EquipmentSlotGroup group) {
        for (Group g : GROUPS) if (g.group().equals(group)) return g.name();
        return group.toString();
    }
}
