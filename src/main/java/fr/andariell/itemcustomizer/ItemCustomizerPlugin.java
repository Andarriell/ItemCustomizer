package fr.andariell.itemcustomizer;

import fr.andariell.itemcustomizer.action.ActionEditor;
import fr.andariell.itemcustomizer.action.ActionListener;
import fr.andariell.itemcustomizer.action.ActionRunner;
import fr.andariell.itemcustomizer.action.ActionSigner;
import fr.andariell.itemcustomizer.action.ActionStore;
import fr.andariell.itemcustomizer.action.PassiveEffects;
import fr.andariell.itemcustomizer.action.ProtectionListener;
import fr.andariell.itemcustomizer.brewing.RecipeDesk;
import fr.andariell.itemcustomizer.brewing.TestRecipes;
import fr.andariell.itemcustomizer.edit.Drafts;
import fr.andariell.itemcustomizer.edit.ItemEditor;
import fr.andariell.itemcustomizer.edit.Rarities;
import fr.andariell.itemcustomizer.edit.TextEditor;
import fr.andariell.itemcustomizer.gui.ChatInput;
import fr.andariell.itemcustomizer.gui.ItemCatalog;
import fr.andariell.itemcustomizer.gui.Menu;
import fr.andariell.itemcustomizer.gui.MenuListener;
import fr.andariell.itemcustomizer.gui.RecipeListMenu;
import fr.andariell.itemcustomizer.integration.BrewingIngredients;
import fr.andariell.itemcustomizer.integration.Integrations;
import fr.andariell.itemcustomizer.integration.ItemOrigins;
import fr.andariell.itemcustomizer.library.ItemLibrary;
import fr.andariell.itemcustomizer.library.LibraryActions;
import fr.andariell.itemcustomizer.library.Souvenirs;
import fr.andariell.itemcustomizer.pack.ServerPack;
import fr.andariell.itemcustomizer.text.Msg;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public final class ItemCustomizerPlugin extends JavaPlugin {

    /** Relu par le thread du chat (délai de saisie) : volatile pour qu'il voie la valeur après un /ic reload. */
    private volatile Settings settings;
    private Msg msg;
    private ItemEditor editor;
    private TextEditor texts;
    private ChatInput chat;
    private ItemLibrary library;
    private LibraryActions libraryActions;
    private ActionEditor actions;
    private Drafts drafts;
    private PassiveEffects passives;
    /** Plugin d'origine des items (bibliothèque par catégorie, éditeur, /ic info). */
    private ItemOrigins origins;
    /** Catalogues des plugins d'items custom installés (TheBrewingProject...). */
    private Integrations integrations;
    /** Éditeur des recettes de TheBrewingProject. */
    private RecipeDesk recipes;
    /** Recettes que seul le staff peut brasser. */
    private TestRecipes testRecipes;
    /** Items de la bibliothèque utilisables dans les recettes de brassage. */
    private final BrewingIngredients ingredients = new BrewingIngredients();
    /** Items proposés par « Créer un objet » (creation.yml). */
    private volatile ItemCatalog catalog;
    /** Pack de ressources : décor des menus et cadres d'infobulle, pour ceux qui l'ont chargé. */
    private ServerPack pack;
    /** Charte de rareté (raretes.yml). */
    private volatile List<Rarities.Tier> rarities = List.of();

    @Override
    public void onLoad() {
        Integrations.declareIngredients(ingredients, getLogger());
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadSettings();
        msg = new Msg(() -> settings.prefix(), () -> CommandName.current(this));
        editor = new ItemEditor(msg, getLogger());
        texts = new TextEditor(() -> settings, msg, editor);
        chat = new ChatInput(this, msg, () -> settings.inputSeconds());
        library = new ItemLibrary(new File(getDataFolder(), "bibliotheque.yml"), getLogger());
        library.load();
        // Clé secrète qui signe les pouvoirs des items et les certificats des récompenses (voir ActionSigner) : null
        // si illisible, pouvoirs désactivés et récompenses données sans certificat.
        ActionSigner signer = ActionSigner.load(getDataFolder().toPath().resolve("cle-actions.key"), getLogger());
        ActionStore actionStore = new ActionStore(signer);
        libraryActions = new LibraryActions(library, msg, signer, actionStore, () -> settings.dateFormat());
        actions = new ActionEditor(editor, actionStore, () -> settings.commands(), msg, getLogger());

        drafts = new Drafts();
        origins = new ItemOrigins(() -> settings.ignoredOrigins());
        ingredients.bind(library, signer);
        testRecipes = new TestRecipes(getDataFolder().toPath().resolve("recettes-en-test.yml"), getLogger());
        testRecipes.load();
        integrations = new Integrations(this, actionStore, ingredients, testRecipes::ids,
                () -> settings.brewing());
        recipes = new RecipeDesk(this, msg, integrations::brewingOffered, integrations::brewery, integrations::papers,
                testRecipes);
        integrations.onRecipesLoaded(() -> {
            recipes.loaded();
            RecipeListMenu.refreshOpen();
        });
        integrations.setup();
        loadCatalog();
        loadRarities();

        getServer().getPluginManager().registerEvents(chat, this);
        getServer().getPluginManager().registerEvents(drafts, this);
        getServer().getPluginManager().registerEvents(new MenuListener(this), this);
        pack = new ServerPack(this, () -> settings.pack());
        getServer().getPluginManager().registerEvents(pack, this);
        pack.refresh();
        getServer().getPluginManager().registerEvents(new ActionListener(actionStore,
                new ActionRunner(() -> settings.commands(), getLogger()), () -> settings.commands(), msg, getLogger()), this);
        getServer().getPluginManager().registerEvents(new ProtectionListener(actionStore), this);
        getServer().getPluginManager().registerEvents(new Souvenirs(actionStore, signer, () -> settings.dateFormat()),
                this);
        passives = new PassiveEffects(actionStore);
        getServer().getPluginManager().registerEvents(passives, this);
        getServer().getScheduler().runTaskTimer(this, passives::tick, 1, 1);
        IcCommand cmd = new IcCommand(this);
        for (String name : List.of("itemcustomizer", "ic")) {
            PluginCommand pc = getCommand(name);
            if (pc == null) continue;
            pc.setExecutor(cmd);
            pc.setTabCompleter(cmd);
        }
        getServer().getScheduler().runTask(this, () -> StartupBanner.print(this));
    }

    /**
     * Ferme nos menus avant l'arrêt (ou un rechargement de plugin) : nos listeners sont déjà retirés à ce stade, et
     * un menu resté ouvert sans eux laisserait prendre la copie de l'item affichée en aperçu.
     */
    @Override
    public void onDisable() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu) p.closeInventory();
        }
        if (pack != null) pack.close();
        if (passives != null) passives.clear();
        if (library != null) library.shutdown(); // termine l'écriture en cours de bibliotheque.yml
    }

    public void reload() {
        reloadConfig();
        loadSettings();
        library.load();
        testRecipes.load();
        loadCatalog();
        loadRarities();
        integrations.setup();
        pack.refresh();
        getLogger().info("Rechargé. " + StartupBanner.summary(this));
    }

    /** raretes.yml : écrit une fois, puis remplacé seulement si c'est la charte d'une ancienne version, intacte. */
    private void loadRarities() {
        File file = new File(getDataFolder(), "raretes.yml");
        if (!file.exists()) {
            saveResource("raretes.yml", false);
        } else if (Rarities.isOldDefault(file)) {
            saveResource("raretes.yml", true);
            getLogger().info("raretes.yml n'avait jamais été modifié : remplacé par la charte de cette version.");
        }
        rarities = Rarities.load(file, getLogger());
    }

    /** creation.yml : écrit avec la liste d'origine s'il n'existe pas (jamais écrasé), puis lu. */
    private void loadCatalog() {
        File file = new File(getDataFolder(), "creation.yml");
        if (!file.exists()) saveResource("creation.yml", false);
        catalog = ItemCatalog.load(file, getLogger());
    }

    private void loadSettings() {
        addMissingDefaults();
        settings = Settings.load(getConfig(), getLogger());
    }

    /**
     * Après une mise à jour du plugin, ajoute à la fin du config.yml du serveur les clés nouvelles, avec leur mode
     * d'emploi, sans toucher aux valeurs (ni aux commentaires) déjà présentes.
     */
    private void addMissingDefaults() {
        String text = readYaml(new File(getDataFolder(), "config.yml"));
        if (text == null) {
            getLogger().severe("config.yml ne se lit pas : réglages d'origine utilisés, et fichier laissé tel quel. "
                    + "Corrige-le, puis /itemcustomizer reload.");
            return; // Bukkit le voit vide : le compléter écraserait tout ce que le serveur y a réglé
        }
        FileConfiguration c = getConfig();
        Configuration defaults = c.getDefaults();
        if (defaults == null) return;
        List<String> added = copyMissing(defaults, c, text);
        if (added.isEmpty()) return;
        saveConfig();
        getLogger().info("Nouvelles options ajoutées à config.yml : " + String.join(", ", added) + ".");
    }

    /**
     * Copie une à une, et non par copyDefaults : Bukkit perdrait les commentaires des clés de premier niveau.
     *
     * @param text le fichier tel qu'il est écrit : Bukkit croit absente une clé laissée vide. Une liste vidée à la main
     *             doit le rester, sinon l'admin qui retire toutes les commandes permises les verrait revenir.
     */
    static List<String> copyMissing(Configuration defaults, FileConfiguration c, String text) {
        List<String> added = new ArrayList<>();
        for (String key : defaults.getKeys(true)) {
            if (c.contains(key, true)) continue;
            if (defaults.isConfigurationSection(key)) {
                c.createSection(key);
            } else if (defaults.isList(key) && isWritten(text, key)) {
                c.set(key, List.of());
            } else {
                c.set(key, defaults.get(key));
                added.add(key);
            }
            List<String> comments = new ArrayList<>(defaults.getComments(key));
            // null = ligne vide, pour détacher l'option de la précédente.
            if (!key.contains(".") && !comments.isEmpty() && comments.getFirst() != null) comments.addFirst(null);
            c.setComments(key, comments);
        }
        return added;
    }

    /** La clé de premier niveau est-elle dans le fichier, même sans valeur ? En commentaire, elle n'y est pas. */
    private static boolean isWritten(String text, String key) {
        return Pattern.compile("^[\"']?" + Pattern.quote(key) + "[\"']?\\s*:", Pattern.MULTILINE).matcher(text).find();
    }

    /** Contenu du fichier ; null s'il manque ou si ce n'est pas du YAML valide. */
    private static String readYaml(File yaml) {
        try {
            String text = new String(Files.readAllBytes(yaml.toPath()), StandardCharsets.UTF_8);
            new YamlConfiguration().loadFromString(text);
            return text;
        } catch (IOException | InvalidConfigurationException e) {
            return null;
        }
    }

    public Settings settings() { return settings; }
    public Msg msg() { return msg; }
    public ItemEditor editor() { return editor; }
    public TextEditor texts() { return texts; }
    public ChatInput chat() { return chat; }
    public LibraryActions library() { return libraryActions; }
    public ActionEditor actions() { return actions; }
    public Drafts drafts() { return drafts; }
    public ItemOrigins origins() { return origins; }
    public Integrations integrations() { return integrations; }
    public RecipeDesk recipes() { return recipes; }
    public ServerPack pack() { return pack; }

    public ItemCatalog catalog() { return catalog; }
    public List<Rarities.Tier> rarities() { return rarities; }
}
