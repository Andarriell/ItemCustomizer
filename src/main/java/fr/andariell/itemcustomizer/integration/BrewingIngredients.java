package fr.andariell.itemcustomizer.integration;

import fr.andariell.itemcustomizer.action.ActionSigner;
import fr.andariell.itemcustomizer.library.Certificate;
import fr.andariell.itemcustomizer.library.IngredientTag;
import fr.andariell.itemcustomizer.library.ItemLibrary;
import fr.andariell.itemcustomizer.text.ItemText;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/**
 * Items de la bibliothèque marqués « ingrédient de brassage », tels que les voit un plugin de brassage. Aucun type de
 * ce plugin ici (voir {@link Integrations}).
 * <p>
 * Créé au chargement du plugin, avant la bibliothèque : le plugin de brassage lit ses recettes à son propre démarrage,
 * qui passe avant le nôtre. Il peut aussi appeler depuis un autre thread que celui du jeu (lecture des recettes), d'où
 * les champs volatile et la copie figée des ingrédients tenue par {@link ItemLibrary#ingredient}.
 */
public final class BrewingIngredients {

    private volatile ItemLibrary library;
    private volatile ActionSigner signer;
    private volatile boolean declared;

    /** À appeler une fois la bibliothèque chargée : avant, aucun item n'est reconnu. */
    public void bind(ItemLibrary library, ActionSigner signer) {
        this.signer = signer;
        this.library = library;
    }

    /** Un plugin de brassage connaît-il nos ingrédients ? Sinon le réglage n'est pas proposé. */
    public boolean declared() {
        return declared;
    }

    void markDeclared() {
        declared = true;
    }

    /** Nom de l'ingrédient dans les fichiers de recettes, ex. itemcustomizer:larme_de_dragon. */
    public static String key(String id) {
        return ItemOrigins.OWN + ":" + id;
    }

    /**
     * Pourquoi cet item ne peut pas servir d'ingrédient (ligne MiniMessage), ou null s'il le peut : le chaudron prend
     * la fiole et le seau pour se vider ou se remplir, et reconnaît déjà les boissons à leur recette.
     */
    public static String problem(ItemStack item) {
        if (item.getType() == Material.GLASS_BOTTLE || item.getType() == Material.BUCKET) {
            return "<red>Fiole et seau vides : le chaudron s'en sert.";
        }
        return ItemOrigins.isBrew(item) ? "<red>Une boisson est déjà un ingrédient (brewery:nom)." : null;
    }

    /**
     * Identifiant de l'ingrédient que représente cet exemplaire, ou null. Le certificat compte aussi : un exemplaire
     * donné avant que son item devienne un ingrédient doit marcher. La bibliothèque a le dernier mot : un item démarqué
     * ou supprimé n'est plus un ingrédient.
     */
    public String idOf(ItemStack item) {
        ItemLibrary lib = library;
        if (lib == null || item == null || item.isEmpty()) return null;
        String id = IngredientTag.read(item, signer);
        if (id == null) {
            Certificate.Read cert = Certificate.read(item, signer);
            if (cert.status() == Certificate.Status.VALID) id = cert.certificate().id();
        }
        return id != null && lib.isIngredient(id) ? id : null;
    }

    /** Cet ingrédient existe-t-il dans la bibliothèque ? */
    public boolean exists(String id) {
        ItemLibrary lib = library;
        return lib != null && lib.isIngredient(id);
    }

    /** Un exemplaire reconnu par le chaudron, ou null si cet ingrédient n'existe pas (ou plus). */
    public ItemStack create(String id) {
        ItemLibrary lib = library;
        ItemStack item = lib == null ? null : lib.ingredient(id);
        if (item != null) IngredientTag.write(item, id, signer);
        return item;
    }

    /** Nom sans couleurs (il se fond dans les textes du plugin de brassage), ou null si l'ingrédient n'existe pas. */
    public Component displayName(String id) {
        ItemLibrary lib = library;
        ItemStack item = lib == null ? null : lib.ingredient(id);
        return item == null ? null : Component.text(ItemText.plain(item.effectiveName()));
    }
}
