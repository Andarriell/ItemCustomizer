package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.brewing.Amount;
import fr.andariell.itemcustomizer.brewing.BrewColor;
import fr.andariell.itemcustomizer.brewing.BrewRecipe;
import fr.andariell.itemcustomizer.brewing.BrewStep;
import fr.andariell.itemcustomizer.brewing.BrewTime;
import fr.andariell.itemcustomizer.brewing.Grade;
import fr.andariell.itemcustomizer.brewing.Graded;
import fr.andariell.itemcustomizer.brewing.Quality;
import fr.andariell.itemcustomizer.brewing.RecipeDesk;
import fr.andariell.itemcustomizer.brewing.RecipeDraft;
import fr.andariell.itemcustomizer.edit.Values;
import fr.andariell.itemcustomizer.text.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/**
 * Une recette : ce que donne la boisson (nom, couleur, effets, ivresse, messages) et ses étapes. Le bouton « Qualité »
 * choisit pour quelles boissons valent les textes et couleurs réglés : toutes, ou seulement les ratées, les bonnes ou
 * les excellentes.
 */
final class RecipeMenu extends RecipeEditMenu {

    private static final int GRADE = 2, STATUS = 6, NAME = 10, COLOR = 11, LORE = 12, GLINT = 13, EFFECTS = 14,
            DRUNK = 15, DIFFICULTY = 16, MESSAGE = 19, TITLE = 20, ACTION_BAR = 21, BREW_INFO = 22, KEPT = 25,
            STEPS = 27, INGREDIENTS = 36, HINTS = 46, DROP = 47, ACCESS = 48, SAVE = 49, APPLY = 50, TAKE = 51;
    /** Caractères visibles d'un message au buveur. */

    /** Qualité réglée ; null = toutes. */
    private Grade grade;

    RecipeMenu(ItemCustomizerPlugin plugin, Player player, RecipeDraft draft, Runnable back) {
        super(plugin, player, draft, "<dark_aqua><bold>Recette : " + Msg.escape(draft.recipe().id()), back);
    }

    /** Qualité montrée par l'aperçu et les boutons. */
    private Grade shown() {
        return grade == null ? Grade.EXCELLENT : grade;
    }

    @Override
    protected ItemStack preview() {
        return BrewIcons.preview(recipe, shown());
    }

    @Override
    protected void draw() {
        List<String> problems = desk().problems(recipe);
        drawGrade();
        drawStatus(problems);
        drawResult();
        drawMessages();
        drawSteps();
        drawActions(problems);
        resumeButton();
    }

    private static List<Grade> choices() {
        List<Grade> all = new ArrayList<>();
        all.add(null);
        all.addAll(List.of(Grade.values()));
        return all;
    }

    private void drawGrade() {
        List<String> lore = new ArrayList<>(List.of(
                "<gray>Nom, couleur, brillance et messages se",
                "<gray>règlent pour toutes les boissons, ou",
                "<gray>pour une seule qualité :",
                ""));
        for (Grade g : choices()) lore.add((g == grade ? "<white>▶ " : "<dark_gray>   ") + Grade.show(g));
        lore.addAll(List.of("", "<yellow>Clic gauche <gray>: qualité suivante", "<yellow>Clic droit <gray>: précédente"));
        button(GRADE, Icons.of(Material.EXPERIENCE_BOTTLE, "<gold><bold>Qualité réglée : " + Grade.show(grade), lore), c -> {
            List<Grade> order = choices();
            grade = order.get(Math.floorMod(order.indexOf(grade) + (c.isRightClick() ? -1 : 1), order.size()));
            refresh();
        });
    }

    private void drawStatus(List<String> problems) {
        List<Component> lore = new ArrayList<>();
        if (problems.isEmpty()) lore.add(Msg.item("<gray>TheBrewingProject pourra la charger."));
        for (String p : problems) lore.add(Msg.item("<red>• <gray><p>", Msg.ph("p", p)));
        for (String w : warnings()) lore.add(Msg.item("<gold>• <gray><w>", Msg.ph("w", w)));
        button(STATUS, Icons.of(problems.isEmpty() ? Material.LIME_DYE : Material.REDSTONE, Msg.item(problems.isEmpty()
                ? "<green><bold>Recette prête" : "<red><bold>À compléter avant d'enregistrer"), lore), null);
    }

    /** Ce qui n'empêche pas d'enregistrer, mais rendrait la boisson impossible à brasser. */
    private List<String> warnings() {
        List<String> out = new ArrayList<>();
        for (BrewStep s : recipe.steps()) {
            for (Amount a : s.ingredients()) {
                String id = a.id();
                if (id.startsWith("itemcustomizer:") && !plugin.integrations().ingredients()
                        .exists(id.substring("itemcustomizer:".length()))) {
                    out.add(id + " n'est pas (ou plus) un ingrédient de la bibliothèque.");
                } else if (id.equalsIgnoreCase("brewery:" + recipe.id())) {
                    out.add("La boisson est un ingrédient d'elle-même.");
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ ce que donne la boisson

    private String value(String path) {
        Quality<String> q = recipe.text(path);
        return q == null ? null : q.get(shown());
    }

    /** Écrit le texte pour la qualité réglée ; les autres gardent le leur (vide si elles n'en avaient pas). */
    private void set(String path, String text) {
        Quality<String> old = recipe.text(path);
        if (old == null) old = Quality.same(path.equals(BrewRecipe.NAME) ? text : ""); // jamais de boisson sans nom
        Quality<String> next = old.with(grade, text);
        recipe.text(path, next.uniform() && next.bad().isBlank() ? null : next);
    }

    private String gradeNote() {
        return "<dark_gray>Pour : " + Grade.show(grade);
    }

    private void drawResult() {
        button(NAME, Icons.of(Material.NAME_TAG, Msg.item("<white><bold>Nom de la boisson"), List.of(
                shown("<gray>Actuel : ", value(BrewRecipe.NAME)),
                Msg.item(gradeNote()),
                Component.empty(),
                Msg.item("<yellow>Clic gauche <gray>: écrire le nom"),
                Msg.item("<yellow>Clic droit <gray>: style (couleur, dégradé, gras...)"))), c -> {
            if (c.isRightClick()) {
                style("Style du nom", true, () -> value(BrewRecipe.NAME), t -> set(BrewRecipe.NAME, t));
            } else if (c.isLeftClick()) {
                ask(Question.colored("Nom de la boisson", "Nom", value(BrewRecipe.NAME), NamedTextColor.WHITE), raw -> {
                    String text = text(raw);
                    if (text != null) set(BrewRecipe.NAME, text);
                    return text != null;
                });
            }
        });

        Color color = BrewIcons.color(recipe, shown());
        button(COLOR, ColorMenu.swatch(color, "<white><bold>Couleur du liquide", List.of(
                "<" + Values.hex(color) + ">■ <white>" + Values.hex(color),
                gradeNote(),
                "",
                "<yellow>Clic : choisir dans la palette")), c -> pickColor("<dark_aqua><bold>Couleur de la boisson", color, false,
                chosen -> {
                    Quality<String> old = recipe.text(BrewRecipe.COLOR);
                    String hex = BrewColor.write(chosen.asRGB());
                    recipe.text(BrewRecipe.COLOR, (old == null ? Quality.same(hex) : old).with(grade, hex));
                    return true;
                }));

        button(LORE, Icons.of(Material.WRITABLE_BOOK, "<white><bold>Description",
                "<gray>" + recipe.lines(BrewRecipe.LORE).size() + " ligne(s) sous le nom.", "", "<yellow>Clic : ouvrir"),
                c -> new RecipeLoreMenu(plugin, player, draft, this::open).open());

        toggle(GLINT, Material.GLOWSTONE_DUST, "Brillance", BrewRecipe.GLINT, false, "<gray>Reflet des items enchantés.");

        List<Graded> effects = recipe.lines(BrewRecipe.EFFECTS);
        List<Component> effectLore = new ArrayList<>(List.of(Msg.item("<gray>" + effects.size() + " effet(s) en buvant.")));
        effects.stream().limit(8).forEach(g -> effectLore.add(Msg.item("<dark_gray>• ").append(BrewIcons.effect(g.text()))
                .append(g.grade() == null ? Component.empty() : Msg.item(" <dark_gray>— " + Grade.show(g.grade())))));
        effectLore.add(Component.empty());
        effectLore.add(Msg.item("<yellow>Clic : ouvrir"));
        button(EFFECTS, Icons.of(Material.BREWING_STAND, Msg.item("<white><bold>Effets de potion"), effectLore),
                c -> new RecipeEffectsMenu(plugin, player, draft, this::open).open());

        List<String> drunk = new ArrayList<>(List.of("<gray>Ce que la boisson ajoute (ou retire)", "<gray>à celui qui la boit, sur 100."));
        for (String m : recipe.modifiers()) {
            drunk.add("<dark_gray>• <white>" + Msg.escape(BrewIcons.modifier(m).name()) + " <gray>"
                    + triple(recipe.numbers("modifiers." + m)));
        }
        drunk.addAll(List.of("", "<yellow>Clic : régler"));
        button(DRUNK, Icons.of(Material.HONEY_BOTTLE, "<white><bold>Ivresse", drunk), c -> pickModifier());

        button(DIFFICULTY, Icons.of(Material.IRON_PICKAXE, "<white><bold>Difficulté",
                "<gray>Actuelle : <white>" + Values.number(recipe.difficulty()),
                "<gray>À 1, la qualité suit la précision du",
                "<gray>brassage. Plus haut, la moindre erreur",
                "<gray>coûte plus cher ; plus bas, moins.",
                "",
                "<yellow>Clic : régler"), c -> adjust("<dark_aqua><bold>Difficulté", List.of(hundredths("Difficulté",
                Material.IRON_PICKAXE, 10, Math.round(BrewRecipe.MAX_DIFFICULTY * 100), 10, 100, 500)
                .value(Math.round(recipe.difficulty() * 100))), v -> {
            recipe.difficulty(v[0] / 100.0);
            return true;
        }));
    }

    private static ValueMenu.Field hundredths(String label, Material icon, long min, long max, long... steps) {
        return ValueMenu.field(label, icon, min, max, v -> Values.number(v / 100.0), steps);
    }

    /** « 3 / 6 / 10 » (ratée, bonne, excellente), ou une seule valeur. */
    private static String triple(Quality<Double> q) {
        if (q == null) return "<red>illisible";
        if (q.uniform()) return Values.number(q.bad());
        return "<red>" + Values.number(q.bad()) + " <dark_gray>/ <yellow>" + Values.number(q.good()) + " <dark_gray>/ <green>"
                + Values.number(q.excellent());
    }

    /** {@code fallback} : valeur quand la recette n'en dit rien. */
    private void toggle(int slot, Material icon, String label, String path, boolean fallback, String... help) {
        Quality<Boolean> now = recipe.flags(path, fallback);
        boolean on = now.get(shown());
        List<String> lore = new ArrayList<>(List.of(help));
        lore.addAll(List.of("<gray>Actuel : " + Icons.onOff(on), gradeNote(), "",
                "<yellow>Clic : " + (on ? "désactiver" : "activer")));
        button(slot, Icons.of(icon, "<white><bold>" + label, lore), c -> {
            recipe.flags(path, now.with(grade, !on), fallback);
            refresh();
        });
    }

    private void pickModifier() {
        List<PickerMenu.Option<String>> options = new ArrayList<>();
        for (String m : desk().brewery().modifiers()) {
            BrewIcons.Label label = BrewIcons.modifier(m);
            boolean set = recipe.modifiers().contains(m);
            options.add(new PickerMenu.Option<>(Icons.glow(Icons.of(label.icon(), "<white><bold>" + Msg.escape(label.name()),
                    "<dark_gray>" + Msg.escape(m),
                    set ? "<gray>Actuel : " + triple(recipe.numbers("modifiers." + m)) : "<gray>Pas changé par la boisson.",
                    "",
                    "<yellow>Clic : régler"), set), m));
        }
        new PickerMenu<>(player, "<dark_aqua><bold>Ivresse", options, this::adjustModifier, this::open).open();
    }

    /** Zéro pour les trois qualités retire l'effet de la recette. */
    private void adjustModifier(String name) {
        Quality<Double> now = recipe.numbers("modifiers." + name);
        long max = Math.round(BrewRecipe.MAX_MODIFIER * 100);
        List<ValueMenu.Field> fields = new ArrayList<>();
        for (Grade g : Grade.values()) {
            fields.add(hundredths(g.label, BrewIcons.modifier(name).icon(), -max, max, 50, 100, 1000)
                    .value(now == null ? 0 : Math.round(now.get(g) * 100)));
        }
        adjust("<dark_aqua><bold>" + Msg.escape(BrewIcons.modifier(name).name()), fields, null, null, v -> {
            Quality<Double> next = new Quality<>(v[0] / 100.0, v[1] / 100.0, v[2] / 100.0);
            recipe.numbers("modifiers." + name, next.equals(Quality.same(0.0)) ? null : next);
            return true;
        }, this::pickModifier);
    }

    // ------------------------------------------------------------------ messages

    private void drawMessages() {
        message(MESSAGE, Material.PAPER, "Message dans le chat", "messages.message");
        message(TITLE, Material.OAK_SIGN, "Grand titre", "messages.title");
        message(ACTION_BAR, Material.FEATHER, "Texte au-dessus de la barre", "messages.action-bar");
        toggle(BREW_INFO, Material.SPYGLASS, "Détails du brassage", BrewRecipe.BREW_INFO, true,
                "<gray>Étapes et qualité ajoutées par", "<gray>TheBrewingProject à la description.");
        List<String> kept = recipe.kept();
        if (!kept.isEmpty()) {
            List<String> lore = new ArrayList<>(List.of("<gray>Réglés à la main dans recipes.yml, ils", "<gray>sont gardés tels quels :"));
            for (String k : kept) lore.add("<white>• " + Msg.escape(k));
            button(KEPT, Icons.of(Material.ITEM_FRAME, "<white><bold>Autres réglages", lore), null);
        }
    }

    private void message(int slot, Material icon, String label, String path) {
        List<Component> lore = new ArrayList<>(List.of(
                shown("<gray>Montré à celui qui boit : ", value(path)), Msg.item(gradeNote())));
        Quality<String> all = recipe.text(path);
        if (slot == MESSAGE && all != null && (all.bad().isBlank() || all.good().isBlank() || all.excellent().isBlank())) {
            lore.add(Msg.item("<gold>Les qualités sans texte verront une"));
            lore.add(Msg.item("<gold>ligne vide dans le chat."));
        }
        lore.addAll(List.of(Component.empty(),
                Msg.item("<yellow>Clic gauche <gray>: écrire"),
                Msg.item("<yellow>Maj + clic <gray>: retirer")));
        button(slot, Icons.of(icon, Msg.item("<white><bold>" + label), lore), c -> {
            if (c.isShiftClick()) {
                if (recipe.has(path)) set(path, "");
                refresh();
            } else if (c.isLeftClick()) {
                ask(Question.colored(label, "Texte montré à celui qui boit", value(path), NamedTextColor.WHITE,
                        "<white><aqua>\\<player_name></aqua> est remplacé par son pseudo."), raw -> {
                    String text = text(raw);
                    if (text != null) set(path, text);
                    return text != null;
                });
            }
        });
    }

    // ------------------------------------------------------------------ étapes

    private void drawSteps() {
        BrewTime.Units units = desk().brewery().units();
        List<BrewStep> steps = recipe.steps();
        for (int i = 0; i < BrewRecipe.MAX_STEPS; i++) {
            int index = i;
            if (i < steps.size()) {
                button(STEPS + i, stepIcon(steps.get(i), i, units), c -> stepClick(index, c));
            } else if (i == steps.size()) {
                button(STEPS + i, Icons.of(Material.LIME_STAINED_GLASS_PANE, "<green><bold>+ Ajouter une étape",
                        "<gray>Cuire, mélanger, distiller ou vieillir.", "", "<yellow>Clic : ajouter"), c -> {
                    recipe.addStep(index == 0 ? BrewStep.Kind.COOK : BrewStep.Kind.DISTILL);
                    step(index);
                });
            } else {
                button(STEPS + i, null, null);
            }
            if (i < steps.size() && inCauldron(steps.get(i))) {
                button(INGREDIENTS + i, ingredientsIcon(steps.get(i), i), c -> step(index));
            }
        }
    }

    private static boolean inCauldron(BrewStep s) {
        return s.kind() != null && s.kind().cauldron();
    }

    /** Case placée sous chaque étape au chaudron : sans elle, rien ne dit que les ingrédients sont dans l'étape. */
    private ItemStack ingredientsIcon(BrewStep s, int index) {
        List<Component> lore = new ArrayList<>();
        for (Amount a : s.ingredients()) {
            lore.add(Msg.item("<gray>• " + a.amount() + " <i>", Msg.ph("i", BrewIcons.ingredientName(plugin, a.key()))));
        }
        boolean none = lore.isEmpty();
        if (none) lore.add(Msg.item("<gold>Aucun ingrédient pour l'instant."));
        lore.add(Component.empty());
        lore.add(Msg.item("<yellow>Clic : ajouter, changer les quantités"));
        lore.add(Msg.item("<gray>ou clique un item de ton inventaire,"));
        lore.add(Msg.item("<gray>en bas (il n'est pas pris)."));
        return Icons.glow(Icons.of(Material.CHEST, Msg.item("<green><bold>+ Ingrédients de l'étape " + (index + 1)), lore), none);
    }

    /** Item cliqué dans l'inventaire : ajouté à l'étape au chaudron, qui s'ouvre pour le montrer. */
    @Override
    public void onOwnItemClick(ItemStack item, ClickType click) {
        if (!available()) {
            refresh();
            return;
        }
        if (!click.isLeftClick() && !click.isRightClick()) return;
        List<BrewStep> steps = recipe.steps();
        List<Integer> cauldrons = IntStream.range(0, steps.size()).filter(i -> inCauldron(steps.get(i))).boxed().toList();
        if (cauldrons.size() == 1) {
            RecipeStepMenu step = new RecipeStepMenu(plugin, player, draft, cauldrons.getFirst(), this::open);
            step.open();
            step.onOwnItemClick(item, click);
        } else {
            plugin.msg().send(player, cauldrons.isEmpty()
                    ? "<gray>Aucune étape au chaudron : ajoute « Cuire » ou « Mélanger » pour y mettre des ingrédients."
                    : "<gray>Plusieurs étapes ont des ingrédients : ouvre d'abord la case « Ingrédients » de la bonne étape.");
        }
    }

    private ItemStack stepIcon(BrewStep s, int index, BrewTime.Units units) {
        List<Component> lore = new ArrayList<>();
        lore.add(Component.empty());
        lore.add(Msg.item("<yellow>Clic gauche <gray>: régler" + (inCauldron(s) ? " (durée, ingrédients...)" : "")));
        if (index > 0) lore.add(Msg.item("<yellow>Clic droit <gray>: avancer d'un rang"));
        lore.add(Msg.item("<yellow>Maj + clic <gray>: supprimer"));
        return Icons.numbered(Icons.of(BrewIcons.kind(s.kind()), Msg.item("<gold><bold>" + (index + 1) + ".</bold> "
                + BrewIcons.summary(s, units)), lore), index + 1);
    }

    private void stepClick(int index, ClickType click) {
        if (click.isShiftClick()) {
            recipe.removeStep(index);
            refresh();
        } else if (click.isRightClick()) {
            recipe.moveUp(index);
            refresh();
        } else if (click.isLeftClick()) {
            step(index);
        }
    }

    private void step(int index) {
        new RecipeStepMenu(plugin, player, draft, index, this::open).open();
    }

    // ------------------------------------------------------------------ enregistrer

    private void drawActions(List<String> problems) {
        boolean changed = draft.changed();
        button(DROP, Icons.of(Material.LAVA_BUCKET, "<red><bold>" + (draft.isNew() ? "Abandonner la recette" : "Annuler les changements"),
                draft.isNew() ? "<gray>Elle n'est pas encore enregistrée." : "<gray>La recette du fichier ne bouge pas.",
                "",
                "<yellow>Maj + clic <gray>: confirmer"), c -> {
            if (!c.isShiftClick()) return;
            desk().drop(player);
            onBack().run();
        });
        List<String> save = new ArrayList<>(List.of("<gray>Écrit la recette dans le recipes.yml", "<gray>de TheBrewingProject.", ""));
        if (!changed) save.add("<dark_gray>Rien de nouveau à enregistrer.");
        else save.add(problems.isEmpty() ? "<yellow>Clic : enregistrer" : "<red>À compléter d'abord (voir en haut).");
        button(SAVE, Icons.glow(Icons.of(problems.isEmpty() ? Material.EMERALD_BLOCK : Material.GRAY_CONCRETE,
                "<green><bold>Enregistrer", save), changed && problems.isEmpty()), c -> {
            if (!draft.changed()) return;
            if (desk().save(player, draft, c.isShiftClick()) == RecipeDesk.Saved.CONFLICT) {
                plugin.msg().send(player, "<gold>Cette recette a changé dans recipes.yml depuis que tu l'as ouverte. "
                        + "<yellow>Maj + clic <gray>sur « Enregistrer » garde ta version ; « Annuler les changements » "
                        + "garde celle du fichier.");
            }
            refresh();
        });
        button(APPLY, RecipeListMenu.applyIcon(desk()), c -> {
            if (draft.changed()) {
                plugin.msg().send(player, "<gold>Cette recette a des changements pas encore enregistrés : ils ne seront "
                        + "pas appliqués.");
            }
            desk().apply(player);
            refresh();
        });
        drawTake();
        drawAccess();
        if (desk().papers() != null) drawHints();
    }

    /** Papiers de BreweryRecipes : ils n'ont de sens que pour une recette que les joueurs peuvent brasser. */
    private void drawHints() {
        String before = beforeTaking();
        boolean test = desk().inTest(recipe.id());
        if (before != null || test || !desk().papers().knows(recipe.id())) {
            button(HINTS, Icons.of(Material.GRAY_DYE, "<dark_gray><bold>Indices pour les joueurs", before != null
                    ? List.of("<gray>Pas encore possible :", "<gold>" + before)
                    : test ? List.of("<gray>La recette est en test : ouvre-la d'abord",
                    "<gray>aux joueurs. En attendant, les papiers déjà",
                    "<gray>donnés ne marchent pas.")
                    : List.of("<gray>BreweryRecipes ne connaît pas cette",
                    "<gray>recette : <white>/breweryrecipes reload</white>.")), null);
            return;
        }
        button(HINTS, Icons.of(Material.FILLED_MAP, "<gold><bold>Indices pour les joueurs",
                "<gray>Un papier avec un bout de la recette, plus",
                "<gray>ou moins abîmé, à donner ou à cacher.",
                "",
                "<yellow>Clic : ouvrir"), c -> new RecipeHintMenu(plugin, player, draft, this::open).open());
    }

    /** En test (staff seulement) ou ouverte aux joueurs. */
    private void drawAccess() {
        if (draft.isNew()) {
            button(ACCESS, Icons.of(Material.IRON_DOOR, "<gold><bold>En test dès l'enregistrement",
                    "<gray>Le staff pourra la brasser et la goûter,",
                    "<gray>mais pas les joueurs. Tu l'ouvriras ici",
                    "<gray>quand elle sera prête."), null);
            return;
        }
        boolean test = desk().inTest(recipe.id());
        button(ACCESS, test
                ? Icons.of(Material.IRON_DOOR, "<gold><bold>En test : staff seulement",
                "<gray>Les joueurs ne peuvent pas la brasser.",
                "<gray>Pour la modifier : « Enregistrer » puis",
                "<gray>« Appliquer », autant de fois qu'il faut.",
                "",
                "<yellow>Clic : l'ouvrir aux joueurs")
                : Icons.of(Material.OAK_DOOR, "<green><bold>Ouverte aux joueurs",
                "<gray>Tout le monde peut la brasser.",
                "",
                "<yellow>Clic : la mettre en test (staff seulement)"), c -> {
            desk().setInTest(player, recipe.id(), !test);
            refresh();
        });
    }

    /** Ce qu'il reste à faire avant de pouvoir prendre la boisson, ou null si elle est prête. */
    private String beforeTaking() {
        if (draft.changed()) return "clique d'abord sur « Enregistrer », puis « Appliquer ».";
        return desk().active(recipe.id()) ? null : "clique d'abord sur « Appliquer ».";
    }

    /** La vraie boisson, faite par TheBrewingProject : il ne connaît que les recettes enregistrées et appliquées. */
    private void drawTake() {
        String before = beforeTaking();
        button(TAKE, before != null
                ? Icons.of(Material.GRAY_DYE, "<dark_gray><bold>Prendre la boisson",
                "<gray>Pas encore possible :", "<gold>" + before)
                : Icons.of(Material.CHEST, "<green><bold>Prendre la boisson",
                "<gray>Une vraie bouteille, sans la brasser,",
                "<gray>pour voir et goûter le résultat.",
                "",
                "<gray>Qualité : " + Grade.show(shown()) + " <dark_gray>(bouton du haut)",
                "",
                "<yellow>Clic : en prendre 1"), c -> take());
    }

    private void take() {
        if (!plugin.editor().allowed(player)) return;
        String before = beforeTaking(); // revérifié : les recettes ont pu être rechargées depuis l'affichage
        ItemStack drink = before != null ? null : desk().brewery().drink(recipe.id(), shown());
        if (before != null) {
            plugin.msg().send(player, "<gold>Pour prendre la boisson, " + before);
        } else if (drink == null || drink.isEmpty()) {
            plugin.msg().send(player, "<red>TheBrewingProject n'a pas pu fabriquer cette boisson : <gray>regarde la console.");
        } else {
            plugin.library().receive(player, drink, 1);
        }
        refresh();
    }
}
