package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.brewing.Amount;
import fr.andariell.itemcustomizer.brewing.BrewRecipe;
import fr.andariell.itemcustomizer.brewing.BrewStep;
import fr.andariell.itemcustomizer.brewing.BrewTime;
import fr.andariell.itemcustomizer.brewing.Grade;
import fr.andariell.itemcustomizer.brewing.IngredientGroups;
import fr.andariell.itemcustomizer.brewing.RecipeDraft;
import fr.andariell.itemcustomizer.brewing.RecipeFileException;
import fr.andariell.itemcustomizer.edit.Values;
import fr.andariell.itemcustomizer.integration.BrewingIngredients;
import fr.andariell.itemcustomizer.library.ItemLibrary;
import fr.andariell.itemcustomizer.pack.MenuButton;
import fr.andariell.itemcustomizer.text.ItemText;
import fr.andariell.itemcustomizer.text.Msg;
import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Une étape : cuire, mélanger, distiller ou vieillir, sa durée et ses ingrédients. Un ingrédient s'ajoute depuis une
 * liste, ou en cliquant l'item dans son propre inventaire (il n'est pas pris).
 */
final class RecipeStepMenu extends RecipeEditMenu {

    private static final int KINDS = 10, TIME = 15, PLACE = 16, SOURCES = 19, INGREDIENTS = 27, SHOWN = 18, INFO = 49;

    /** Ingrédients qu'on met le plus souvent dans une boisson ; les autres se trouvent par la recherche. */
    private static final List<Material> COMMON = List.of(Material.WHEAT, Material.SUGAR, Material.SUGAR_CANE,
            Material.APPLE, Material.SWEET_BERRIES, Material.GLOW_BERRIES, Material.HONEY_BOTTLE, Material.HONEYCOMB,
            Material.COCOA_BEANS, Material.MILK_BUCKET, Material.EGG, Material.CARROT, Material.POTATO,
            Material.POISONOUS_POTATO, Material.BEETROOT, Material.BEETROOT_SEEDS, Material.WHEAT_SEEDS,
            Material.MELON_SLICE, Material.PUMPKIN, Material.PUMPKIN_SEEDS, Material.CACTUS, Material.BAMBOO,
            Material.KELP, Material.DRIED_KELP, Material.VINE, Material.SHORT_GRASS, Material.FERN,
            Material.SPRUCE_LEAVES, Material.OAK_LEAVES, Material.CHERRY_LEAVES, Material.DANDELION, Material.POPPY,
            Material.BLUE_ORCHID, Material.ALLIUM, Material.AZURE_BLUET, Material.OXEYE_DAISY, Material.CORNFLOWER,
            Material.LILY_OF_THE_VALLEY, Material.SUNFLOWER, Material.LILAC, Material.ROSE_BUSH, Material.PEONY,
            Material.TORCHFLOWER, Material.PITCHER_PLANT, Material.WITHER_ROSE, Material.BROWN_MUSHROOM,
            Material.RED_MUSHROOM, Material.CRIMSON_FUNGUS, Material.WARPED_FUNGUS, Material.NETHER_WART,
            Material.CHORUS_FRUIT, Material.POPPED_CHORUS_FRUIT, Material.GOLDEN_APPLE, Material.GOLDEN_CARROT,
            Material.GLISTERING_MELON_SLICE, Material.BLAZE_POWDER, Material.GUNPOWDER, Material.REDSTONE,
            Material.GLOWSTONE_DUST, Material.GHAST_TEAR, Material.MAGMA_CREAM, Material.SLIME_BALL,
            Material.SPIDER_EYE, Material.FERMENTED_SPIDER_EYE, Material.ROTTEN_FLESH, Material.BONE_MEAL,
            Material.INK_SAC, Material.GLOW_INK_SAC, Material.ICE, Material.SNOWBALL, Material.AMETHYST_SHARD,
            Material.ENDER_PEARL, Material.GOLD_NUGGET, Material.DIAMOND, Material.EMERALD, Material.CHARCOAL);

    private final int index;

    RecipeStepMenu(ItemCustomizerPlugin plugin, Player player, RecipeDraft draft, int index, Runnable back) {
        super(plugin, player, draft, "<dark_aqua><bold>Étape " + (index + 1), back);
        this.index = index;
    }

    /** Relue à chaque fois : changer son type remplace son contenu. */
    private BrewStep step() {
        return recipe.steps().get(index);
    }

    @Override
    protected boolean available() {
        return super.available() && index < recipe.steps().size();
    }

    @Override
    protected void draw() {
        resumeButton();
        BrewStep step = step();
        BrewStep.Kind kind = step.kind();
        for (BrewStep.Kind k : BrewStep.Kind.values()) drawKind(k, kind, !step.ingredients().isEmpty());
        if (kind == null) return;
        BrewTime.Units units = desk().brewery().units();
        switch (kind) {
            case COOK, MIX -> {
                drawTime(step, kind, units);
                drawPlace("Contenu du chaudron", BrewIcons.cauldron(step.cauldron()), this::pickCauldron);
                drawSources();
                drawIngredients(step);
            }
            case DISTILL -> button(TIME, Icons.of(Material.REPEATER, "<white><bold>Passages dans l'alambic",
                    "<gray>Actuel : <white>" + step.runs(), "", "<yellow>Clic : régler"),
                    c -> adjust("<dark_aqua><bold>Passages dans l'alambic", List.of(ValueMenu.field("Passages",
                            Material.REPEATER, 1, BrewStep.MAX_RUNS, String::valueOf, 1, 10).value(step().runs())), v -> {
                        step().runs((int) v[0]);
                        return true;
                    }));
            case AGE -> {
                drawTime(step, kind, units);
                drawPlace("Bois du tonneau", BrewIcons.barrel(step.barrel()), this::pickBarrel);
            }
        }
        button(INFO, infoIcon(kind), null);
    }

    private static ItemStack infoIcon(BrewStep.Kind kind) {
        return Icons.of(Material.BOOK, "<gold><bold>" + kind.label, switch (kind) {
            case COOK -> List.of("<gray>Dans un chaudron posé sur une source", "<gray>de chaleur (feu de camp, lave...).");
            case MIX -> List.of("<gray>Dans un chaudron froid : aucune source", "<gray>de chaleur dessous.");
            case DISTILL -> List.of("<gray>Dans un alambic de TheBrewingProject.");
            case AGE -> List.of("<gray>Dans un tonneau de TheBrewingProject.", "<gray>Un autre bois que celui demandé",
                    "<gray>baisse la qualité.");
        });
    }

    private void drawKind(BrewStep.Kind k, BrewStep.Kind current, boolean hasIngredients) {
        boolean on = k == current;
        // Passer à une étape sans ingrédients les ferait perdre : à confirmer.
        boolean loses = !on && hasIngredients && !k.cauldron();
        button(KINDS + k.ordinal(), Icons.glow(Icons.of(BrewIcons.kind(k), "<white><bold>" + k.label,
                loses ? "<gold>Retire les ingrédients de l'étape." : "",
                on ? "<green>Type de cette étape" : loses ? "<yellow>Maj + clic <gray>: choisir" : "<yellow>Clic : choisir"), on), c -> {
            if (on || loses && !c.isShiftClick()) return;
            recipe.changeStep(index, k);
            refresh();
        });
    }

    private void drawTime(BrewStep step, BrewStep.Kind kind, BrewTime.Units units) {
        boolean age = kind == BrewStep.Kind.AGE;
        long unit = age ? units.agingYear() : units.cookingMinute();
        Double time = step.time(units);
        String label = age ? "Vieillissement" : "Durée";
        button(TIME, Icons.of(Material.CLOCK, "<white><bold>" + label,
                "<gray>Actuelle : " + (time == null ? "<red>illisible" : "<white>" + time(time, age, unit)), "",
                "<yellow>Clic : régler"), c -> adjust("<dark_aqua><bold>" + label, List.of(ValueMenu.field(label, Material.CLOCK,
                age ? 100 : 50, BrewStep.MAX_TIME * 100L, v -> Values.number(v / 100.0) + (age ? " an(s)" : " min"),
                50, 100, 1000).value(time == null ? 100 : Math.round(time * 100))), v -> Icons.of(Material.CLOCK,
                "<white><bold>" + label, "<white>" + time(v[0] / 100.0, age, unit)), null, v -> {
            step().time(v[0] / 100.0);
            return true;
        }));
    }

    /** « 8 min » ou « 2 ans », avec le temps réel quand ce n'est pas le même (réglages de TheBrewingProject). */
    private static String time(double value, boolean age, long unit) {
        String shown = Values.number(BrewIcons.round(value)) + (age ? value < 2 ? " an" : " ans" : " min");
        return !age && unit == BrewTime.Units.DEFAULT.cookingMinute() ? shown
                : shown + " <dark_gray>(" + Values.ticks(Math.round(value * unit)) + " en temps réel)";
    }

    private void drawPlace(String label, BrewIcons.Label now, Runnable open) {
        button(PLACE, Icons.of(now.icon(), "<white><bold>" + label,
                "<gray>Actuel : <white>" + Msg.escape(now.name()), "", "<yellow>Clic : choisir"), c -> open.run());
    }

    private void pickCauldron() {
        List<PickerMenu.Option<String>> options = new ArrayList<>();
        options.add(choice(BrewIcons.cauldron(null), "any"));
        for (String type : BrewRecipe.CAULDRONS) options.add(choice(BrewIcons.cauldron(type), type));
        pick("Contenu du chaudron", options, type -> step().cauldron(type.equals("any") ? null : type));
    }

    private void pickBarrel() {
        pick("Bois du tonneau", desk().brewery().barrels().stream().map(b -> choice(BrewIcons.barrel(b), b)).toList(),
                type -> step().barrel(type));
    }

    private static PickerMenu.Option<String> choice(BrewIcons.Label l, String value) {
        return new PickerMenu.Option<>(Icons.of(l.icon(), "<white>" + Msg.escape(l.name()), "", "<yellow>Clic : choisir"), value);
    }

    /** Choix dans une liste, appliqué à cette étape si elle est toujours en cours d'édition, puis retour ici. */
    private void pick(String title, List<PickerMenu.Option<String>> options, Consumer<String> apply) {
        new PickerMenu<>(player, "<dark_aqua><bold>" + title, options, value -> {
            if (available()) apply.accept(value);
            open();
        }, this::open).open();
    }

    // ------------------------------------------------------------------ ingrédients

    private void drawIngredients(BrewStep step) {
        List<Amount> all = step.ingredients();
        for (int i = 0; i < SHOWN; i++) {
            if (i >= all.size()) {
                button(INGREDIENTS + i, i == 0 ? Icons.of(Material.LIME_STAINED_GLASS_PANE,
                        "<green><bold>Les ingrédients se mettent ici",
                        "<gray>Clique un item de ton inventaire, en bas,",
                        "<gray>ou un bouton « + » juste au-dessus.") : null, null);
                continue;
            }
            Amount a = all.get(i);
            String key = a.key();
            button(INGREDIENTS + i, Icons.numbered(BrewIcons.ingredient(plugin, key, List.of(
                    Msg.item("<gray>Quantité : <white>" + a.amount()),
                    Msg.item("<dark_gray><key>", Msg.ph("key", key)),
                    Component.empty(),
                    Msg.item("<yellow>Clic gauche <gray>: +1   <yellow>Clic droit <gray>: −1"),
                    Msg.item("<yellow>Maj + clic gauche <gray>: régler la quantité"),
                    Msg.item("<yellow>Maj + clic droit <gray>: retirer"))), a.amount()), c -> ingredientClick(key, c));
        }
    }

    private void ingredientClick(String key, ClickType click) {
        BrewStep step = step();
        int now = step.amount(key);
        if (click.isShiftClick() && click.isRightClick()) {
            step.amount(key, 0);
        } else if (click.isShiftClick()) {
            adjust("<dark_aqua><bold>Quantité", List.of(ValueMenu.field("Quantité", Material.CHEST, 1, Amount.MAX,
                    String::valueOf, 1, 10, 64).value(now)), v -> BrewIcons.ingredient(plugin, key, List.of()), null, v -> {
                step().amount(key, (int) v[0]);
                return true;
            });
            return;
        } else if (click.isRightClick()) {
            if (now > 1) step.amount(key, now - 1);
        } else if (click.isLeftClick()) {
            step.amount(key, now + 1);
        }
        refresh();
    }

    private void drawSources() {
        source(0, Material.BOOKSHELF, "Bibliothèque", this::pickLibrary, "Tes items : cristaux, larmes,", "herbes magiques...");
        source(1, Material.WHEAT, "Ingrédients courants", this::pickCommon, "Fruits, céréales, fleurs...");
        source(2, Material.COMPASS, "Rechercher", this::search, "N'importe quel item de Minecraft,", "par son nom anglais.");
        source(3, Material.POTION, "Boissons", this::pickDrink, "Une boisson déjà brassée (cocktail).");
        source(4, Material.BUNDLE, "Groupes", this::pickGroup, "« N'importe quel œuf » : les groupes", "de ingredients.yml.");
        source(5, Material.NAME_TAG, "Autre identifiant", this::askKey, "Item d'un autre plugin, par exemple",
                "<white>itemsadder:monpack:baie</white>.");
        button(SOURCES + 6, Icons.of(Material.CHEST, "<green><bold>+ Depuis ton inventaire",
                "<gray>Clique un item dans ton inventaire,", "<gray>en bas : il est ajouté à la recette",
                "<gray>(il n'est pas pris)."), null);
    }

    private void source(int i, Material icon, String name, Runnable open, String... help) {
        List<String> lore = new ArrayList<>();
        for (String line : help) lore.add("<gray>" + line);
        lore.addAll(List.of("", "<yellow>Clic : ouvrir"));
        button(SOURCES + i, Icons.of(icon, "<green><bold>+ " + name, lore), c -> open.run());
    }

    private void addOne(String key) {
        BrewStep step = step();
        int now = step.amount(key);
        if (now == 0 && step.ingredients().size() >= SHOWN) {
            plugin.msg().send(player, "<red>" + SHOWN + " ingrédients différents au maximum par étape.");
            return;
        }
        step.amount(key, now + 1);
    }

    private PickerMenu.Option<String> ingredientOption(String key) {
        return new PickerMenu.Option<>(BrewIcons.ingredient(plugin, key, List.of(Msg.item("<dark_gray><key>", Msg.ph("key", key)),
                Component.empty(), Msg.item("<yellow>Clic : ajouter"))), key);
    }

    private void pickCommon() {
        pick("Ingrédients courants", COMMON.stream().map(m -> ingredientOption(m.getKey().value())).toList(), this::addOne);
    }

    private void search() {
        List<PickerMenu.Option<String>> found = new ArrayList<>();
        ask("<yellow>Écris une partie du nom anglais de l'item <gray>(ex. <white>berries</white>, <white>nether wart</white>)"
                + "<yellow>.", null, raw -> {
            String query = ItemCatalog.normalize(raw);
            if (query == null) {
                invalid("une recherche en lettres sans accent, chiffres et espaces, en anglais");
                return;
            }
            String[] words = query.split(" ");
            Arrays.stream(Material.values())
                    .filter(m -> !m.isLegacy() && m.isItem() && !m.isAir())
                    .map(m -> m.getKey().value())
                    .filter(k -> Arrays.stream(words).allMatch(k::contains))
                    .sorted().map(this::ingredientOption).forEach(found::add);
            if (found.isEmpty()) plugin.msg().send(player, "<red>Aucun item ne contient <white><q></white>.", Msg.ph("q", query));
        }, () -> {
            if (found.isEmpty()) open();
            else pick("Résultats", found, this::addOne);
        });
    }

    private void pickDrink() {
        List<PickerMenu.Option<String>> options = new ArrayList<>();
        try {
            for (BrewRecipe r : desk().recipes().values()) {
                if (r.id().equals(recipe.id())) continue;
                options.add(new PickerMenu.Option<>(BrewIcons.drink(r, Grade.EXCELLENT, List.of(
                        Msg.item("<dark_gray><id>", Msg.ph("id", r.id())), Component.empty(),
                        Msg.item("<yellow>Clic : ajouter"))), "brewery:" + r.id()));
            }
        } catch (RecipeFileException e) {
            plugin.msg().send(player, "<red>recipes.yml : <gray><why>.", Msg.ph("why", e.getMessage()));
            return;
        }
        pick("Boissons", options, this::addOne);
    }

    private void pickGroup() {
        List<PickerMenu.Option<String>> options = new ArrayList<>();
        for (IngredientGroups.Group g : desk().groups()) {
            List<Component> lore = new ArrayList<>(List.of(Msg.item("<dark_gray><key>", Msg.ph("key", g.key()))));
            g.materials().stream().limit(10).forEach(m -> lore.add(Msg.item("<gray>• <m>",
                    Msg.ph("m", BrewIcons.ingredientName(plugin, m)))));
            if (g.materials().size() > 10) lore.add(Msg.item("<dark_gray>... et " + (g.materials().size() - 10) + " autre(s)"));
            lore.addAll(List.of(Component.empty(), Msg.item("<yellow>Clic : ajouter")));
            options.add(new PickerMenu.Option<>(Icons.of(Material.BUNDLE, ItemText.parse(g.name()), lore), g.key()));
        }
        if (options.isEmpty()) {
            plugin.msg().send(player, "<gray>Aucun groupe dans ingredients.yml.");
            return;
        }
        pick("Groupes d'ingrédients", options, this::addOne);
    }

    private void askKey() {
        ask("<yellow>Écris l'identifiant de l'ingrédient, <gray>ex. <white>itemsadder:monpack:baie</white> ou "
                + "<white>minecraft:apple</white>.", null, raw -> {
            String key = raw.strip();
            // Une barre oblique serait lue comme une quantité, et aucun identifiant ne contient d'espace.
            if (key.length() > 100 || !key.matches("#?[A-Za-z0-9_.:-]+") || !desk().brewery().knows(key)) {
                invalid("TheBrewingProject ne connaît pas cet ingrédient");
                return;
            }
            addOne(key.regionMatches(true, 0, "mythic:", 0, 7) ? key : key.toLowerCase(Locale.ROOT));
        });
    }

    private void pickLibrary() {
        List<PickerMenu.Option<String>> options = new ArrayList<>();
        for (ItemLibrary.Entry e : plugin.library().library().entries().values()) {
            String problem = BrewingIngredients.problem(e.item());
            List<Component> lore = new ArrayList<>(List.of(Msg.item("<dark_gray><id>", Msg.ph("id", e.id())), Component.empty()));
            if (problem != null) {
                lore.add(Msg.item(problem));
            } else {
                lore.add(Msg.item(e.ingredient() ? "<green>Ingrédient de brassage"
                        : "<gold>Pas encore un ingrédient : il le devient."));
                lore.add(Msg.item("<yellow>Clic : ajouter"));
            }
            ItemStack icon = MenuButton.mark(e.copy(1));
            icon.resetData(DataComponentTypes.TOOLTIP_DISPLAY); // une infobulle masquée cacherait les instructions
            icon.editMeta(meta -> meta.lore(lore));
            options.add(new PickerMenu.Option<>(icon, e.id()));
        }
        if (options.isEmpty()) {
            plugin.msg().send(player, "<gray>La bibliothèque est vide : <white>" + plugin.msg().command()
                    + " sauver \\<id></white> y enregistre l'item en main.");
            return;
        }
        pick("Bibliothèque", options, this::addLibrary);
    }

    /** Ajoute un item de la bibliothèque, en le marquant « ingrédient » si besoin (sinon le chaudron le refuserait). */
    private void addLibrary(String id) {
        ItemLibrary.Entry e = plugin.library().library().get(id);
        if (e == null) return;
        String problem = BrewingIngredients.problem(e.item());
        if (problem != null) {
            plugin.msg().send(player, problem);
            return;
        }
        if (!e.ingredient()) {
            if (!plugin.library().setIngredient(player, id, true)) return;
            plugin.msg().send(player, "<green><white><id></white> est maintenant un ingrédient de brassage.", Msg.ph("id", id));
        }
        addOne(BrewingIngredients.key(id));
    }

    /** Item cliqué dans l'inventaire du joueur : ajouté à l'étape, sans y toucher. */
    @Override
    public void onOwnItemClick(ItemStack item, ClickType click) {
        if (!available()) {
            refresh();
            return;
        }
        BrewStep.Kind kind = step().kind();
        if (kind == null || !kind.cauldron() || !click.isLeftClick() && !click.isRightClick()) return;
        String key = desk().brewery().ingredient(item);
        if (key == null) {
            plugin.msg().send(player, "<red>TheBrewingProject ne reconnaît pas cet item.");
            return;
        }
        String libraryId = item.getPersistentDataContainer().get(ItemLibrary.ID_TAG, PersistentDataType.STRING);
        boolean plain = key.indexOf(':') < 0; // l'item de base : le chaudron ne lui voit rien de particulier
        if (plain && libraryId != null && plugin.library().library().get(libraryId) != null) {
            addLibrary(libraryId);
        } else {
            addOne(key);
            if (plain && item.hasItemMeta() && item.getItemMeta().hasCustomName()) {
                plugin.msg().send(player, "<gold>Cet item a un nom, mais le chaudron n'y verra que <white><i></white> : "
                        + "n'importe lequel ira. <gray>Pour exiger celui-ci, enregistre-le d'abord dans la bibliothèque.",
                        Msg.ph("i", BrewIcons.ingredientName(plugin, key)));
            }
        }
        refresh();
    }
}
