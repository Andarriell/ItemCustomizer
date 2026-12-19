package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.ItemCustomizerPlugin;
import fr.andariell.itemcustomizer.brewing.BrewRecipe;
import fr.andariell.itemcustomizer.brewing.BrewTime;
import fr.andariell.itemcustomizer.brewing.Brewery;
import fr.andariell.itemcustomizer.brewing.Grade;
import fr.andariell.itemcustomizer.brewing.RecipeDesk;
import fr.andariell.itemcustomizer.brewing.RecipeDraft;
import fr.andariell.itemcustomizer.brewing.RecipeFileException;
import fr.andariell.itemcustomizer.text.ItemText;
import fr.andariell.itemcustomizer.text.Msg;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Recettes de TheBrewingProject, lues dans son recipes.yml à chaque affichage : créer, ouvrir, dupliquer, supprimer,
 * puis « Appliquer » pour qu'il les relise.
 */
public final class RecipeListMenu extends ButtonMenu {

    private static final int FIRST = 9, PER_PAGE = 36;
    private static final int CREATE = 2, RESUME = 4, APPLY = 6, PREV = 47, INFO = 49, NEXT = 51;
    /** Délai pour confirmer (second clic). */
    private static final long CONFIRM_MS = 5000;

    private final Runnable onBack;
    private int page;
    /** Action en attente d'un second clic : « supprimer x », « ouvrir x »... */
    private String pending;
    private long pendingAt;

    private RecipeListMenu(ItemCustomizerPlugin plugin, Player player, Runnable onBack) {
        super(plugin, player, "<dark_aqua><bold>Recettes de brassage");
        this.onBack = onBack;
    }

    /** {@code onBack} : rouvre le menu d'où l'on vient (null : pas de bouton « Retour »). */
    public static void open(ItemCustomizerPlugin plugin, Player player, Runnable onBack) {
        if (plugin.recipes().allowed(player)) new RecipeListMenu(plugin, player, onBack).open();
    }

    /** Recettes rechargées : met à jour les menus ouverts qui disent lesquelles sont actives. */
    public static void refreshOpen() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!(p.getOpenInventory().getTopInventory().getHolder(false) instanceof ButtonMenu menu)) continue;
            if (menu instanceof RecipeListMenu || menu instanceof RecipeMenu) menu.refresh();
            else if (menu instanceof RecipeHintMenu hints) hints.reroll(); // le papier affiché décrivait l'ancienne recette
        }
    }

    /** Bouton d'accès pour les menus d'accueil, ou null s'il n'y a rien à régler (pas de TheBrewingProject). */
    static ItemStack accessIcon(ItemCustomizerPlugin plugin, Player player) {
        if (plugin.recipes().brewery() == null) return null;
        List<String> lore = new ArrayList<>(List.of("<gray>Créer et modifier les boissons de", "<gray>TheBrewingProject.", ""));
        RecipeDraft draft = plugin.recipes().draft(player);
        if (draft == null || !draft.changed()) {
            lore.add("<yellow>Clic : ouvrir");
        } else {
            lore.add("<gold>En cours, pas enregistrée :");
            lore.add("<white>" + Msg.escape(draft.recipe().id()));
            lore.add("");
            lore.add("<yellow>Clic gauche <gray>: ouvrir la liste");
            lore.add("<yellow>Clic droit <gray>: revenir à cette recette");
        }
        return Icons.of(Material.BREWING_STAND, "<light_purple><bold>Recettes de brassage", lore);
    }

    /** Clic sur {@link #accessIcon} : la liste, ou directement la recette en cours avec un clic droit. */
    static void access(ItemCustomizerPlugin plugin, Player player, Runnable onBack, ClickType click) {
        if (!plugin.recipes().allowed(player)) return;
        RecipeListMenu list = new RecipeListMenu(plugin, player, onBack);
        RecipeDraft draft = plugin.recipes().draft(player);
        if (click.isRightClick() && draft != null && draft.changed()) list.edit(draft);
        else list.open();
    }

    private RecipeDesk desk() {
        return plugin.recipes();
    }

    @Override
    protected boolean available() {
        return desk().brewery() != null;
    }

    @Override
    protected void explainGone() {
        desk().allowed(player);
    }

    @Override
    protected ItemStack preview() {
        return null;
    }

    @Override
    protected Runnable onBack() {
        return onBack;
    }

    @Override
    protected void draw() {
        resumeButton();
        Map<String, BrewRecipe> recipes;
        try {
            recipes = desk().recipes();
        } catch (RecipeFileException e) {
            button(22, Icons.of(Material.BARRIER, Msg.item("<red><bold>recipes.yml ne se lit pas"), List.of(
                    Msg.item("<gray><why>", Msg.ph("why", e.getMessage())),
                    Component.empty(),
                    Msg.item("<gray>Corrige-le à la main : rien n'a été"),
                    Msg.item("<gray>modifié."),
                    Component.empty(),
                    Msg.item("<yellow>Clic : réessayer"))), c -> refresh());
            return;
        }
        Brewery brewery = desk().brewery();
        Set<String> active = brewery.recipes();
        BrewTime.Units units = brewery.units();
        List<BrewRecipe> all = List.copyOf(recipes.values());
        int pages = Math.max(1, (all.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.clamp(page, 0, pages - 1);

        button(CREATE, Icons.of(Material.WRITABLE_BOOK, "<green><bold>Nouvelle recette",
                "<gray>Tu donnes le nom de la boisson, puis",
                "<gray>tu règles ses étapes et ses effets.",
                "",
                "<yellow>Clic : écrire le nom"), c -> {
            if (confirmDiscard("nouvelle")) create();
        });
        RecipeDraft draft = desk().draft(player);
        if (draft != null && draft.changed()) {
            button(RESUME, BrewIcons.drink(draft.recipe(), Grade.EXCELLENT, List.of(
                    Msg.item("<gold><bold>Ta recette en cours, pas enregistrée"),
                    Msg.item("<gray>Gardée jusqu'à l'arrêt du serveur."),
                    Component.empty(),
                    Msg.item("<yellow>Clic : la reprendre"))), c -> edit(draft));
        }
        button(APPLY, applyIcon(desk()), c -> {
            desk().apply(player);
            refresh();
        });

        for (int i = 0; i < PER_PAGE; i++) {
            int index = page * PER_PAGE + i;
            if (index < all.size()) {
                BrewRecipe r = all.get(index);
                boolean test = desk().inTest(r.id());
                button(FIRST + i, icon(r, active.contains(r.id()), test, units), c -> click(r, test, c));
            } else {
                button(FIRST + i, null, null);
            }
        }
        if (page > 0) button(PREV, Icons.of(Material.ARROW, "<yellow>« Page précédente"), c -> turn(-1));
        if (page < pages - 1) button(NEXT, Icons.of(Material.ARROW, "<yellow>Page suivante »"), c -> turn(1));
        button(INFO, Icons.of(Material.BOOK, "<gold><bold>Recettes de brassage",
                "<gray>" + all.size() + " recette(s) — page " + (page + 1) + "/" + pages,
                "",
                "<gray>Elles sont écrites dans le recipes.yml",
                "<gray>de TheBrewingProject. Ses commentaires",
                "<gray>et les autres recettes ne bougent pas,",
                "<gray>et l'ancien fichier est gardé dans",
                "<white>ItemCustomizer/sauvegardes-recettes<gray>.",
                "",
                "<gray>Une recette enregistrée ne se brasse",
                "<gray>qu'après « Appliquer ».",
                "",
                "<gray>Une nouvelle recette est <gold>en test<gray> : le",
                "<gray>staff la brasse, les joueurs ne peuvent",
                "<gray>pas tant que tu ne l'as pas ouverte."), null);
    }

    /** Bouton « Appliquer », commun à la liste et à l'éditeur de recette. */
    static ItemStack applyIcon(RecipeDesk desk) {
        boolean todo = desk.unapplied();
        return Icons.glow(Icons.of(Material.BELL, "<gold><bold>Appliquer les recettes",
                "<gray>TheBrewingProject relit ses fichiers",
                "<gray>(<white>/tbp reload</white>) : les recettes",
                "<gray>enregistrées deviennent actives.",
                "",
                todo ? "<green>Des changements attendent." : "<dark_gray>Rien de nouveau à appliquer.",
                "<yellow>Clic : appliquer"), todo);
    }

    private void turn(int by) {
        page += by;
        refresh();
    }

    private ItemStack icon(BrewRecipe r, boolean active, boolean test, BrewTime.Units units) {
        List<Component> lore = new ArrayList<>();
        lore.add(Msg.item("<dark_gray><id>", Msg.ph("id", r.id())));
        lore.add(Msg.item(test ? "<gold>● En test : staff seulement" : "<green>● Ouverte aux joueurs"));
        if (!active) lore.add(Msg.item("<red>● Pas encore appliquée"));
        lore.add(Component.empty());
        lore.addAll(BrewIcons.steps(plugin, r, units));
        lore.add(Component.empty());
        lore.add(Msg.item(isPending("modifier " + r.id()) ? "<red><bold>Clique à nouveau : abandonne ta recette en cours"
                : "<yellow>Clic gauche <gray>: modifier"));
        lore.add(Msg.item("<yellow>Maj + clic gauche <gray>: " + (test ? "ouvrir aux joueurs" : "mettre en test")));
        lore.add(Msg.item(isPending("dupliquer " + r.id()) ? "<red><bold>Clic droit à nouveau : abandonne ta recette en cours"
                : "<yellow>Clic droit <gray>: dupliquer"));
        lore.add(Msg.item(isPending("supprimer " + r.id()) ? "<red><bold>Maj + clic droit à nouveau pour confirmer"
                : "<red>Maj + clic droit <gray>: supprimer"));
        return BrewIcons.drink(r, Grade.EXCELLENT, lore);
    }

    /** {@code test} : l'état montré au joueur, qu'un collègue a pu changer depuis. */
    private void click(BrewRecipe r, boolean test, ClickType click) {
        if (click.isShiftClick() && click.isRightClick()) {
            delete(r.id());
        } else if (click.isShiftClick()) {
            desk().setInTest(player, r.id(), !test);
            refresh();
        } else if (click.isRightClick()) {
            if (!confirmDiscard("dupliquer " + r.id())) return;
            String id = desk().freeId(player, r.id());
            if (id == null) return;
            // La copie n'arrive dans le fichier qu'avec « Enregistrer ».
            plugin.msg().send(player, "<gray>Copie de <white><from></white> : change son nom, puis enregistre-la.",
                    Msg.ph("from", r.id()));
            edit(desk().start(player, new BrewRecipe(id, r.data())));
        } else if (click.isLeftClick()) {
            if (!confirmDiscard("modifier " + r.id())) return;
            RecipeDraft draft = desk().edit(player, r.id());
            if (draft != null) edit(draft);
            else refresh();
        }
    }

    private void edit(RecipeDraft draft) {
        new RecipeMenu(plugin, player, draft, this::open).open();
    }

    private void create() {
        List<RecipeDraft> created = new ArrayList<>(1);
        ask(Question.colored("Nouvelle boisson", "Nom", null, NamedTextColor.WHITE,
                "<yellow>Le texte seul suffit : la couleur et le style se règlent ensuite dans le menu."), text -> {
            String name = ItemText.source(text);
            if (name == null || ItemText.isBlank(ItemText.parse(name))) {
                return invalid("un nom visible, sans balise de clic ni de survol");
            }
            String id = desk().freeId(player, ItemText.plain(ItemText.parse(name)));
            return id != null && created.add(desk().start(player, BrewRecipe.blank(id, name)));
        }, () -> {
            if (created.isEmpty()) open();
            else edit(created.getFirst());
        });
    }

    private void delete(String id) {
        if (confirm("supprimer " + id)) {
            desk().delete(player, id);
        } else {
            List<String> users = usedBy(id);
            if (!users.isEmpty()) {
                plugin.msg().send(player, "<gold>Attention : cette boisson est un ingrédient de <white><list></white>, "
                        + "impossible à brasser sans elle.", Msg.ph("list", String.join(", ", users)));
            }
        }
        refresh();
    }

    /** Recettes qui utilisent cette boisson comme ingrédient. */
    private List<String> usedBy(String id) {
        try {
            return desk().recipes().values().stream()
                    .filter(r -> !r.id().equals(id) && r.steps().stream().anyMatch(s -> s.amount("brewery:" + id) > 0))
                    .map(BrewRecipe::id).toList();
        } catch (RecipeFileException e) {
            return List.of(); // la suppression elle-même dira ce qui ne va pas
        }
    }

    // ------------------------------------------------------------------ confirmations

    private boolean isPending(String action) {
        return action.equals(pending) && System.currentTimeMillis() - pendingAt <= CONFIRM_MS;
    }

    /** Vrai au second clic sur la même action ; au premier, la met en attente. */
    private boolean confirm(String action) {
        boolean confirmed = isPending(action);
        pending = confirmed ? null : action;
        pendingAt = System.currentTimeMillis();
        return confirmed;
    }

    /** Vrai si rien ne serait perdu en ouvrant une autre recette, ou si le joueur l'a confirmé. */
    private boolean confirmDiscard(String action) {
        RecipeDraft draft = desk().draft(player);
        if (draft == null || !draft.changed() || confirm(action)) return true;
        plugin.msg().send(player, "<yellow>Ta recette <white><id></white> n'est pas enregistrée : clique à nouveau pour "
                + "l'abandonner, <gray>ou reprends-la avec le bouton du haut.", Msg.ph("id", draft.recipe().id()));
        refresh();
        return false;
    }
}
