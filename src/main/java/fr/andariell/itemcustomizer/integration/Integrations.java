package fr.andariell.itemcustomizer.integration;

import fr.andariell.itemcustomizer.action.ActionStore;
import fr.andariell.itemcustomizer.brewing.BrewTime;
import fr.andariell.itemcustomizer.brewing.Brewery;
import fr.andariell.itemcustomizer.brewing.Grade;
import fr.andariell.itemcustomizer.brewing.RecipePapers;
import fr.andariell.itemcustomizer.integration.brewery.BreweryRecipesPapers;
import fr.andariell.itemcustomizer.integration.brewery.TheBrewingProjectGuard;
import fr.andariell.itemcustomizer.integration.brewery.TheBrewingProjectIngredients;
import fr.andariell.itemcustomizer.integration.brewery.TheBrewingProjectRecipes;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Connecteurs vers les plugins d'items custom installés (softdepend dans plugin.yml). Chaque connecteur est la seule
 * classe à nommer les types de son plugin, et n'est créé que dans une méthode qui ne sert qu'à ça : sans le plugin,
 * elle n'est jamais chargée et ItemCustomizer démarre normalement. Une API qui a changé (autre version du plugin) ne
 * fait pas planter les menus : l'erreur est écrite une fois en console et le catalogue se présente vide.
 */
public final class Integrations {

    private final Plugin owner;
    private final Logger log;
    private final ActionStore store;
    private final BrewingIngredients ingredients;
    /** Identifiants des recettes réservées aux testeurs ; lu depuis n'importe quel thread. */
    private final Supplier<Set<String>> inTest;
    /** Éditeur de recettes, ingrédients et indices proposés à l'équipe ? Voir {@link #brewingOffered}. */
    private final BooleanSupplier offered;
    private final List<ItemProvider> providers = new ArrayList<>();
    /** Écouteurs des connecteurs, retirés avant d'être recréés (/ic reload). */
    private final List<Listener> listeners = new ArrayList<>();
    /** Plugin de brassage dont l'éditeur de recettes modifie le fichier ; null s'il n'y en a pas. */
    private volatile Brewery brewery;
    /** Son connecteur, gardé d'un /ic reload à l'autre : il détient les recettes en test, retirées du registre. */
    private Brewery connector;
    /** Plugin qui donne des indices de recettes aux joueurs ; null s'il n'y en a pas. */
    private RecipePapers papers;
    /** À prévenir (sur le thread du jeu) quand les recettes de brassage viennent d'être (re)chargées. */
    private Runnable onRecipes = () -> {
    };
    /** Dernier avertissement donné sur les ingrédients absents : pas répété à chaque rechargement des recettes. */
    private Map<String, List<String>> reportedMissing = Map.of();

    public Integrations(Plugin owner, ActionStore store, BrewingIngredients ingredients, Supplier<Set<String>> inTest,
                        BooleanSupplier offered) {
        this.owner = owner;
        this.log = owner.getLogger();
        this.store = store;
        this.ingredients = ingredients;
        this.inTest = inTest;
        this.offered = offered;
    }

    /**
     * Le réglage « brassage » de config.yml. Éteint, il ne retire que ce qui se voit (menus, commandes, indices) : les
     * recettes en test restent fermées aux joueurs et les ingrédients de la bibliothèque restent reconnus. Sinon, l'oublier
     * ouvrirait ces recettes à tous, et un seul ingrédient inconnu empêche TheBrewingProject de charger les suivantes.
     */
    public boolean brewingOffered() {
        return offered.getAsBoolean();
    }

    /**
     * Déclare les items de la bibliothèque au plugin de brassage, s'il y en a un. À appeler dans onLoad : il lit ses
     * recettes à son démarrage, avant le nôtre (voir TheBrewingProjectIngredients).
     */
    public static void declareIngredients(BrewingIngredients ingredients, Logger log) {
        if (Bukkit.getPluginManager().getPlugin("TheBrewingProject") == null) return;
        try {
            registerIngredients(ingredients);
            ingredients.markDeclared();
        } catch (RuntimeException | LinkageError e) {
            log.log(Level.WARNING, "Les items de la bibliothèque ne pourront pas servir d'ingrédients dans "
                    + "TheBrewingProject : sa version n'est pas compatible, ou ItemCustomizer a été rechargé à chaud "
                    + "(dans ce cas, redémarre le serveur). Le reste du plugin fonctionne.", e);
        }
    }

    private static void registerIngredients(BrewingIngredients ingredients) {
        TheBrewingProjectIngredients.register(ingredients);
    }

    /** Détecte les plugins installés ; au démarrage et à /ic reload. */
    public void setup() {
        listeners.forEach(HandlerList::unregisterAll);
        listeners.clear();
        providers.clear();
        brewery = null;
        papers = null;
        if (hook("TheBrewingProject", () -> {
                    if (connector == null) connector = brewingProjectRecipes();
                    return brewingProject(connector);
                },
                () -> brewingProjectGuard(store, ingredients, this::testing, this::recipesLoaded))) {
            brewery = new GuardedBrewery(connector, log);
            // Au démarrage, les recettes ont pu être chargées avant que l'écouteur soit en place : premier tick, donc
            // avant l'arrivée du premier joueur.
            // BreweryRecipes garde une copie des recettes : à rafraîchir aussi si l'une d'elles est en test.
            if (brewingOffered() || !inTest.get().isEmpty()) papers = hookPapers();
            if (owner.isEnabled()) {
                Bukkit.getScheduler().runTask(owner, () -> {
                    reserve(false);
                    refreshPapers();
                });
            }
        }
        reportedMissing = Map.of();
        checkIngredients();
    }

    /** {@code action} : appelée sur le thread du jeu à chaque (re)chargement des recettes de brassage. */
    public void onRecipesLoaded(Runnable action) {
        onRecipes = action;
    }

    /** Plugin de brassage dont l'équipe peut régler les recettes, ou null (absent, ou réglage éteint). */
    public Brewery brewery() {
        return brewingOffered() ? brewery : null;
    }

    /** Plugin d'indices proposé à l'équipe, ou null (absent, ou réglage éteint). */
    public RecipePapers papers() {
        return brewingOffered() ? papers : null;
    }

    /** Le catalogue de ce plugin est-il branché ? */
    public boolean connected(String plugin) {
        return providers.stream().anyMatch(p -> p.plugin().equals(plugin));
    }

    private RecipePapers hookPapers() {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("BreweryRecipes");
        if (plugin == null || !plugin.isEnabled()) return null;
        try {
            return new GuardedPapers(breweryRecipes(plugin), log);
        } catch (RuntimeException | LinkageError e) {
            log.log(Level.WARNING, "BreweryRecipes est installé mais sa version n'est pas compatible avec cette version "
                    + "d'ItemCustomizer : pas de case « Indices », et /breweryrecipes reload reste à taper quand une "
                    + "recette change (le reste du plugin fonctionne).", e);
            return null;
        }
    }

    /**
     * Fait relire les recettes à BreweryRecipes, qui en garde une copie : sans cela, son livre et ses papiers
     * ignoreraient une recette tout juste ouverte, et montreraient encore une recette mise en test.
     */
    private void refreshPapers() {
        if (papers != null) papers.reload();
    }

    /** Recettes (re)chargées, depuis n'importe quel thread : la suite se fait au prochain tick. */
    private void recipesLoaded() {
        reserve(true); // tout de suite, sur ce thread : les recettes en test ne doivent jamais être ouvertes
        if (owner.isEnabled()) {
            Bukkit.getScheduler().runTask(owner, () -> {
                refreshPapers();
                onRecipes.run();
            });
        }
        checkIngredients();
    }

    private void reserve(boolean reloaded) {
        Brewery b = brewery;
        Set<String> ids = inTest.get();
        if (b == null || b.reserve(ids, reloaded) || ids.isEmpty()) return;
        log.severe("Les recettes en test n'ont pas pu être réservées au staff, LES JOUEURS PEUVENT LES BRASSER : "
                + String.join(", ", ids));
    }

    /** Un testeur commence ou finit une action sur un chaudron, un alambic ou un tonneau. */
    private void testing(boolean on) {
        Brewery b = brewery;
        if (b != null) b.testing(on);
    }

    private void checkIngredients() {
        if (owner.isEnabled()) Bukkit.getScheduler().runTask(owner, this::reportMissingIngredients);
    }

    /**
     * Signale les recettes irréalisables parce qu'elles citent un item absent de la bibliothèque ou qui n'est pas
     * marqué « ingrédient » : elles restent chargées (voir TheBrewingProjectIngredients#isIngredient), sans ce message
     * personne ne comprendrait pourquoi le chaudron refuse l'item.
     */
    private void reportMissingIngredients() {
        Map<String, List<String>> missing = new TreeMap<>();
        for (ItemProvider p : available()) {
            p.libraryIngredients().forEach((id, recipes) -> {
                if (!ingredients.exists(id)) missing.put(id, recipes);
            });
        }
        if (missing.equals(reportedMissing)) return;
        reportedMissing = missing;
        missing.forEach((id, recipes) -> log.warning("Ingrédient « " + BrewingIngredients.key(id) + " » introuvable : "
                + "recette(s) irréalisable(s) : " + String.join(", ", recipes) + ". Enregistre cet item dans la "
                + "bibliothèque et marque-le « Ingrédient de brassage », ou corrige la recette."));
    }

    /** Ingrédients de brassage tirés de la bibliothèque. */
    public BrewingIngredients ingredients() {
        return ingredients;
    }

    /** Noms des recettes qui utilisent cet item de la bibliothèque ; vide si aucune. */
    public List<String> recipesUsing(String id) {
        for (ItemProvider p : available()) {
            List<String> recipes = p.libraryIngredients().get(id);
            if (recipes != null) return recipes;
        }
        return List.of();
    }

    /** Seuls endroits qui nomment les classes du connecteur : elles ne sont chargées que si on passe ici. */
    private static ItemProvider brewingProject(Brewery connector) {
        return ((TheBrewingProjectRecipes) connector).items();
    }

    private static Listener brewingProjectGuard(ActionStore store, BrewingIngredients ingredients,
                                                Consumer<Boolean> testing, Runnable onRecipes) {
        return new TheBrewingProjectGuard(store, ingredients, testing, onRecipes);
    }

    private static Brewery brewingProjectRecipes() {
        return new TheBrewingProjectRecipes();
    }

    private static RecipePapers breweryRecipes(Plugin plugin) {
        return new BreweryRecipesPapers(plugin);
    }

    private boolean hook(String plugin, Supplier<ItemProvider> provider, Supplier<Listener> listener) {
        if (!Bukkit.getPluginManager().isPluginEnabled(plugin)) return false;
        try {
            ItemProvider p = provider.get();
            Listener l = listener.get();
            Bukkit.getPluginManager().registerEvents(l, owner);
            listeners.add(l);
            providers.add(new Guarded(p, log));
            return true;
        } catch (RuntimeException | LinkageError e) {
            log.log(Level.WARNING, plugin + " est installé mais sa version n'est pas compatible avec cette version "
                    + "d'ItemCustomizer : intégration désactivée (le reste du plugin fonctionne).", e);
            return false;
        }
    }

    /** Catalogues utilisables maintenant. */
    public List<ItemProvider> available() {
        return providers.stream().filter(ItemProvider::available).toList();
    }

    /** À savoir avant de personnaliser l'item (voir {@link ItemProvider#editNotes}) ; vide si aucun connecteur ne le connaît. */
    public List<String> editNotes(ItemStack item) {
        if (item == null || item.isEmpty()) return List.of();
        for (ItemProvider p : available()) {
            if (!p.describe(item).isEmpty()) return p.editNotes();
        }
        return List.of();
    }

    /** Ce que le plugin d'origine sait de l'item (voir {@link ItemProvider#describe}) ; vide s'il n'en sait rien. */
    public List<Component> describe(ItemStack item) {
        if (item == null || item.isEmpty()) return List.of();
        for (ItemProvider p : available()) {
            List<Component> lines = p.describe(item);
            if (!lines.isEmpty()) return lines;
        }
        return List.of();
    }

    /** Enveloppe d'un connecteur (voir {@link Guard}). */
    private static final class Guarded implements ItemProvider {

        private final ItemProvider p;
        private final Guard guard;

        Guarded(ItemProvider p, Logger log) {
            this.p = p;
            this.guard = new Guard(p.plugin(), "son catalogue est ignoré", log);
        }

        private <T> T call(Supplier<T> action, T fallback) {
            return guard.call(action, fallback);
        }

        @Override
        public String plugin() {
            return p.plugin();
        }

        @Override
        public String title() {
            return p.title();
        }

        @Override
        public Material icon() {
            return p.icon();
        }

        @Override
        public boolean available() {
            return call(p::available, false);
        }

        @Override
        public List<String> ids() {
            return call(p::ids, List.of());
        }

        @Override
        public List<Variant> variants() {
            return call(p::variants, List.of());
        }

        @Override
        public List<Component> describe(ItemStack item) {
            return call(() -> p.describe(item), List.of());
        }

        @Override
        public boolean sealable() {
            return call(p::sealable, false);
        }

        @Override
        public ItemStack create(String id, String variant, String seal) {
            return call(() -> p.create(id, variant, seal), null);
        }

        @Override
        public Map<String, List<String>> libraryIngredients() {
            return call(p::libraryIngredients, Map.of());
        }

        @Override
        public List<String> editNotes() {
            return call(p::editNotes, List.of());
        }

        @Override
        public String variantTitle() {
            return call(p::variantTitle, "Version");
        }

        @Override
        public ItemStack create(String id, String variant) {
            return call(() -> p.create(id, variant), null);
        }
    }

    /** Enveloppe du plugin d'indices (voir {@link Guard}). */
    private static final class GuardedPapers implements RecipePapers {

        private final RecipePapers p;
        private final Guard guard;

        GuardedPapers(RecipePapers p, Logger log) {
            this.p = p;
            this.guard = new Guard("BreweryRecipes", "les indices de recettes sont limités", log);
        }

        @Override
        public boolean knows(String recipe) {
            return guard.call(() -> p.knows(recipe), false);
        }

        @Override
        public ItemStack readable(String recipe, Damage damage, int percent) {
            return guard.call(() -> p.readable(recipe, damage, percent), null);
        }

        @Override
        public ItemStack sealed(String recipe, Damage damage) {
            return guard.call(() -> p.sealed(recipe, damage), null);
        }

        @Override
        public ItemStack book() {
            return guard.call(p::book, null);
        }

        @Override
        public boolean redeemOnRightClick() {
            return guard.call(p::redeemOnRightClick, false);
        }

        @Override
        public boolean reload() {
            return guard.call(p::reload, false);
        }
    }

    /** Enveloppe du plugin de brassage (voir {@link Guard}). */
    private static final class GuardedBrewery implements Brewery {

        private final Brewery b;
        private final Guard guard;

        GuardedBrewery(Brewery b, Logger log) {
            this.b = b;
            this.guard = new Guard("TheBrewingProject", "l'éditeur de recettes est limité", log);
        }

        @Override
        public Path folder() {
            return guard.call(b::folder, null);
        }

        @Override
        public BrewTime.Units units() {
            return guard.call(b::units, BrewTime.Units.DEFAULT);
        }

        @Override
        public List<String> barrels() {
            return guard.call(b::barrels, List.of());
        }

        @Override
        public List<String> modifiers() {
            return guard.call(b::modifiers, List.of());
        }

        @Override
        public Set<String> recipes() {
            return guard.call(b::recipes, Set.of());
        }

        @Override
        public boolean reserve(Set<String> ids, boolean reloaded) {
            return guard.call(() -> b.reserve(ids, reloaded), false);
        }

        @Override
        public void testing(boolean on) {
            guard.call(() -> {
                b.testing(on);
                return null;
            }, null);
        }

        @Override
        public String ingredient(ItemStack item) {
            return guard.call(() -> b.ingredient(item), null);
        }

        @Override
        public boolean knows(String ingredient) {
            return guard.call(() -> b.knows(ingredient), false);
        }

        @Override
        public ItemStack drink(String recipe, Grade quality) {
            return guard.call(() -> b.drink(recipe, quality), null);
        }

        @Override
        public ItemStack icon(String ingredient) {
            return guard.call(() -> b.icon(ingredient), null);
        }
    }
}
