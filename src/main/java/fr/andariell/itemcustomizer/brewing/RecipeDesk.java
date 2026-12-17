package fr.andariell.itemcustomizer.brewing;

import fr.andariell.itemcustomizer.Perms;
import fr.andariell.itemcustomizer.library.ItemLibrary;
import fr.andariell.itemcustomizer.text.Msg;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffectType;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * Éditeur de recettes, sans les menus : recette en cours de chaque joueur, écriture dans recipes.yml et rechargement
 * du plugin de brassage. Permission et contenu sont revérifiés ici, au moment d'agir. Thread du jeu uniquement.
 */
public final class RecipeDesk {

    /** Commande de TheBrewingProject pour relire ses fichiers. */
    private static final String RELOAD_COMMAND = "tbp reload";
    private static final int RELOAD_TIMEOUT_TICKS = 200;

    public enum Saved {DONE, CONFLICT, REFUSED}

    private final Plugin owner;
    private final Msg msg;
    /** Réglage « brassage » de config.yml (voir Integrations#brewingOffered). */
    private final BooleanSupplier offered;
    private final Supplier<Brewery> brewery;
    private final Supplier<RecipePapers> papers;
    private final TestRecipes tests;
    private final Path backups;
    /** Gardés après une déconnexion (une recette se règle en plusieurs minutes) ; perdus à l'arrêt du serveur. */
    private final Map<UUID, RecipeDraft> drafts = new HashMap<>();
    /** Recettes écrites ou supprimées dans le fichier, mais pas encore rechargées. */
    private final Set<String> unapplied = new HashSet<>();
    /** Supprimées du fichier, mais encore chargées : elles restent en test jusqu'au rechargement. */
    private final Set<String> deleted = new HashSet<>();
    /** Joueur qui a demandé le rechargement en cours, à prévenir du résultat. */
    private Player applying;

    public RecipeDesk(Plugin owner, Msg msg, BooleanSupplier offered, Supplier<Brewery> brewery,
                      Supplier<RecipePapers> papers, TestRecipes tests) {
        this.owner = owner;
        this.msg = msg;
        this.offered = offered;
        this.brewery = brewery;
        this.papers = papers;
        this.tests = tests;
        this.backups = owner.getDataFolder().toPath().resolve("sauvegardes-recettes");
    }

    /** Plugin de brassage, ou null (absent, arrêté, version incompatible). */
    public Brewery brewery() {
        Brewery b = brewery.get();
        return b == null || b.folder() == null ? null : b;
    }

    /** Plugin qui donne des indices de recettes aux joueurs, ou null (absent, arrêté, version incompatible). */
    public RecipePapers papers() {
        return papers.get();
    }

    /** Vrai si le joueur peut régler des recettes maintenant ; sinon, explique pourquoi. */
    public boolean allowed(Player p) {
        if (!Perms.check(p, Perms.STAFF, msg)) return false;
        if (!offered.getAsBoolean()) {
            msg.send(p, "<red>L'éditeur de recettes n'est pas proposé sur ce serveur.");
            return false;
        }
        if (brewery() == null) {
            msg.send(p, "<red>TheBrewingProject n'est pas installé (ou sa version n'est pas compatible) : <gray>pas de "
                    + "recettes à régler.");
            return false;
        }
        return true;
    }

    private RecipeBook book() throws RecipeFileException {
        Brewery b = brewery();
        if (b == null) throw new RecipeFileException("TheBrewingProject n'est plus disponible");
        return new RecipeBook(b.folder().resolve("recipes.yml"), backups);
    }

    /** Recettes du fichier, dans son ordre. */
    public Map<String, BrewRecipe> recipes() throws RecipeFileException {
        Map<String, BrewRecipe> out = new LinkedHashMap<>();
        book().read().recipes().forEach((id, data) -> out.put(id, new BrewRecipe(id, data)));
        return out;
    }

    public List<IngredientGroups.Group> groups() {
        Brewery b = brewery();
        return b == null ? List.of() : IngredientGroups.read(b.folder().resolve("ingredients.yml"));
    }

    /** Ce qui empêche d'enregistrer la recette ; vide si elle est prête. */
    public List<String> problems(BrewRecipe r) {
        Brewery b = brewery();
        if (b == null) return List.of("TheBrewingProject n'est plus disponible.");
        return r.problems(new BrewRecipe.Known(b.units(), Set.copyOf(b.barrels()), Set.copyOf(b.modifiers()),
                RecipeDesk::isEffect, b::knows));
    }

    @SuppressWarnings("deprecation") // la même recherche que TheBrewingProject : ce qui passe ici passera là-bas
    private static boolean isEffect(String type) {
        return PotionEffectType.getByName(type) != null;
    }

    // ------------------------------------------------------------------ recette en cours

    /** Recette en cours du joueur, ou null. */
    public RecipeDraft draft(Player p) {
        return drafts.get(p.getUniqueId());
    }

    /** Commence une recette : nouvelle, ou copie d'une autre. */
    public RecipeDraft start(Player p, BrewRecipe recipe) {
        return put(p, new RecipeDraft(recipe, null));
    }

    /** Ouvre une recette du fichier ; null (message envoyé) si elle n'y est plus. */
    public RecipeDraft edit(Player p, String id) {
        try {
            Map<String, Object> data = book().read().recipe(id);
            if (data != null) return put(p, new RecipeDraft(new BrewRecipe(id, data), data));
            msg.send(p, "<red>La recette <white><id></white> n'existe plus.", Msg.ph("id", id));
        } catch (RecipeFileException e) {
            unreadable(p, e);
        }
        return null;
    }

    private RecipeDraft put(Player p, RecipeDraft draft) {
        drafts.put(p.getUniqueId(), draft);
        return draft;
    }

    public void drop(Player p) {
        drafts.remove(p.getUniqueId());
    }

    /** Identifiant libre tiré d'un nom (« Vin de Noël » : vin_de_noel), ou null si le fichier ne se lit pas. */
    public String freeId(Player p, String name) {
        try {
            Set<String> taken = new HashSet<>();
            for (String id : book().read().recipes().keySet()) taken.add(id.toLowerCase(Locale.ROOT));
            String base = ItemLibrary.slug(name);
            return ItemLibrary.free(base.isEmpty() ? "boisson" : base, taken::contains);
        } catch (RecipeFileException e) {
            unreadable(p, e);
            return null;
        }
    }

    // ------------------------------------------------------------------ écriture

    /** {@code overwrite} : écraser les changements faits dans le fichier depuis l'ouverture de la recette. */
    public Saved save(Player p, RecipeDraft draft, boolean overwrite) {
        if (!allowed(p)) return Saved.REFUSED;
        BrewRecipe r = draft.recipe();
        List<String> problems = problems(r);
        if (!problems.isEmpty()) {
            msg.send(p, "<red>La recette n'est pas prête : <gray><why>", Msg.ph("why", String.join(" ", problems)));
            return Saved.REFUSED;
        }
        // Une nouvelle recette commence en test. C'est noté avant de l'écrire : même si quelqu'un recharge
        // TheBrewingProject au mauvais moment, les joueurs n'y ont jamais accès.
        boolean first = draft.isNew(), wasInTest = tests.contains(r.id());
        if (first && !tests.set(r.id(), true)) {
            msg.send(p, "<red>La recette n'est pas enregistrée : <gray>impossible de noter qu'elle est en test, elle "
                    + "aurait été ouverte aux joueurs. La raison est dans la console.");
            return Saved.REFUSED;
        }
        try {
            book().save(r.id(), r.data(), draft.saved(), overwrite);
        } catch (RecipeBook.Conflict e) {
            if (first && !wasInTest) tests.set(r.id(), false);
            return Saved.CONFLICT;
        } catch (RecipeFileException e) {
            if (first && !wasInTest) tests.set(r.id(), false);
            unreadable(p, e);
            return Saved.REFUSED;
        }
        draft.markSaved();
        unapplied.add(r.id());
        deleted.remove(r.id());
        if (first) reserve(); // elle a pu en remplacer une du même nom, ouverte et encore chargée
        owner.getLogger().info("Recette « " + r.id() + " » enregistrée dans recipes.yml par " + p.getName() + ".");
        msg.send(p, "<green>Recette <white><id></white> enregistrée dans recipes.yml" + (tests.contains(r.id())
                ? "</green><gold>, en test : les joueurs ne peuvent pas la brasser.</gold>" : ".</green>")
                + " <gray>« Appliquer » la rend active.", Msg.ph("id", r.id()));
        return Saved.DONE;
    }

    public boolean delete(Player p, String id) {
        if (!allowed(p)) return false;
        try {
            book().delete(id);
        } catch (RecipeFileException e) {
            unreadable(p, e);
            return false;
        }
        RecipeDraft d = draft(p);
        if (d != null && d.recipe().id().equals(id)) drop(p);
        unapplied.add(id);
        deleted.add(id);
        owner.getLogger().info("Recette « " + id + " » supprimée de recipes.yml par " + p.getName() + ".");
        msg.send(p, "<green>Recette <white><id></white> supprimée. <gray>L'ancien fichier est gardé dans "
                + "plugins/ItemCustomizer/sauvegardes-recettes.", Msg.ph("id", id));
        return true;
    }

    // ------------------------------------------------------------------ recettes en test

    /** Réservée au staff : les autres joueurs ne peuvent pas la brasser. */
    public boolean inTest(String id) {
        return tests.contains(id);
    }

    /** Met la recette en test, ou l'ouvre aux joueurs. Immédiat : pas besoin d'« Appliquer ». */
    public void setInTest(Player p, String id, boolean test) {
        if (!allowed(p) || tests.contains(id) == test) return;
        if (!tests.set(id, test)) {
            msg.send(p, "<red>Rien n'a changé : <gray>recettes-en-test.yml ne peut pas être écrit, la raison est dans la "
                    + "console.");
            return;
        }
        owner.getLogger().info("Recette « " + id + " » " + (test ? "mise en test" : "ouverte aux joueurs") + " par "
                + p.getName() + ".");
        if (!reserve()) {
            msg.send(p, "<red>C'est noté, mais TheBrewingProject n'a pas répondu : <gray>redémarre le serveur pour que "
                    + "ça compte.");
            return;
        }
        msg.send(p, test ? "<gold>Recette <white><id></white> en test : <gray>seul le staff peut la brasser."
                : "<green>Recette <white><id></white> ouverte : <gray>tous les joueurs peuvent la brasser.", Msg.ph("id", id));
        if (!active(id)) msg.send(p, "<gray>Sa dernière version attend encore « Appliquer ».");
        // Il garde sa propre copie des recettes, pour son livre et les papiers trouvés dans les coffres.
        RecipePapers hints = papers();
        if (hints != null ? !hints.reload() : Bukkit.getPluginManager().isPluginEnabled("BreweryRecipes")) {
            msg.send(p, "<gray>Pour les papiers et le livre de BreweryRecipes, tape aussi <white>/breweryrecipes reload</white>.");
        }
    }

    private boolean reserve() {
        Brewery b = brewery();
        return b != null && b.reserve(tests.ids(), false);
    }

    private void unreadable(Player p, RecipeFileException e) {
        msg.send(p, "<red>recipes.yml : <gray><why>.", Msg.ph("why", e.getMessage()));
        owner.getLogger().log(Level.WARNING, "recipes.yml de TheBrewingProject : " + e.getMessage());
    }

    // ------------------------------------------------------------------ rechargement

    /** Des recettes enregistrées ne sont pas encore actives. */
    public boolean unapplied() {
        return !unapplied.isEmpty();
    }

    /** Le plugin de brassage connaît-il cette recette telle qu'elle est enregistrée ? */
    public boolean active(String id) {
        Brewery b = brewery();
        return b != null && !unapplied.contains(id) && b.recipes().contains(id);
    }

    /**
     * Fait relire les recettes au plugin de brassage, par sa propre commande. Le serveur la lance à la place du
     * joueur : pouvoir régler les recettes suffit, sans lui donner en plus une permission de TheBrewingProject. La
     * commande est fixe, et ses réponses reviennent au joueur. Le résultat est annoncé par {@link #loaded}.
     */
    public void apply(Player p) {
        if (!allowed(p)) return;
        applying = p;
        owner.getLogger().info("/" + RELOAD_COMMAND + " lancé par " + p.getName() + " (« Appliquer »).");
        if (!Bukkit.dispatchCommand(Bukkit.createCommandSender(p::sendMessage), RELOAD_COMMAND)) {
            applying = null;
            msg.send(p, "<red>La commande <white>/<cmd></white> n'a pas répondu : <gray>redémarre le serveur pour "
                    + "activer les recettes.",
                    Msg.ph("cmd", RELOAD_COMMAND));
            return;
        }
        Bukkit.getScheduler().runTaskLater(owner, () -> {
            if (applying != p) return;
            applying = null;
            if (p.isOnline()) {
                msg.send(p, "<red>TheBrewingProject n'a pas confirmé le chargement des recettes : <gray>regarde la "
                        + "console.");
            }
        }, RELOAD_TIMEOUT_TICKS);
    }

    /** Recettes (re)chargées : dit au joueur qui l'a demandé lesquelles ont été refusées. */
    public void loaded() {
        unapplied.clear();
        deleted.forEach(id -> tests.set(id, false));
        deleted.clear();
        Player p = applying;
        applying = null;
        Brewery b = brewery();
        if (p == null || !p.isOnline() || b == null) return;
        Set<String> active = b.recipes();
        List<String> refused = new ArrayList<>();
        try {
            for (String id : book().read().recipes().keySet()) if (!active.contains(id)) refused.add(id);
        } catch (RecipeFileException e) {
            unreadable(p, e);
            return;
        }
        long test = active.stream().filter(tests::contains).count();
        String count = "<green>" + active.size() + " recettes actives" + (test == 0 ? "" : "</green><gold>, dont " + test
                + " en test (staff seulement)</gold><green>");
        if (refused.isEmpty()) {
            msg.send(p, count + ".");
        } else {
            msg.send(p, count + "</green><red>, refusée(s) par TheBrewingProject : "
                    + "<white><ids></white>. <gray>La raison est dans la console.", Msg.ph("ids", String.join(", ", refused)));
        }
    }
}
