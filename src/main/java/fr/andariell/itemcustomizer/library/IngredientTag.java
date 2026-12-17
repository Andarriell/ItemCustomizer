package fr.andariell.itemcustomizer.library;

import fr.andariell.itemcustomizer.action.ActionSigner;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * Marque signée « ingrédient de brassage » : elle dit de quel item de la bibliothèque vient l'exemplaire, pour que le
 * chaudron le reconnaisse. Signée avec la clé du serveur, sinon un joueur en créatif fabriquerait l'ingrédient rare
 * d'une recette en recopiant un identifiant.
 * <p>
 * Contrairement au certificat, elle ne contient ni joueur ni date : deux exemplaires du même ingrédient ont exactement
 * les mêmes données et s'empilent, quel que soit le jour et la personne qui l'a reçu.
 */
public final class IngredientTag {

    static final NamespacedKey ID = NamespacedKey.fromString("itemcustomizer:ingredient");
    static final NamespacedKey SIGNATURE = NamespacedKey.fromString("itemcustomizer:ingredient_signature");
    /** En-tête propre à cette marque : une signature de pouvoirs ou de certificat ne peut pas servir ici. */
    private static final String HEADER = "itemcustomizer-ingredient v1";

    private IngredientTag() {
    }

    static String sign(String id, ActionSigner signer) {
        return signer.sign(HEADER + "\nid=" + id + "\n");
    }

    static boolean verify(String id, String signature, ActionSigner signer) {
        return id != null && ItemLibrary.ID.matcher(id).matches()
                && signer.verify(HEADER + "\nid=" + id + "\n", signature);
    }

    /** Pose la marque ; sans clé lisible ({@code signer} null), l'item part sans et ne sera pas reconnu. */
    public static void write(ItemStack item, String id, ActionSigner signer) {
        if (signer == null) return;
        String signature = sign(id, signer);
        item.editPersistentDataContainer(pdc -> {
            pdc.set(ID, PersistentDataType.STRING, id);
            pdc.set(SIGNATURE, PersistentDataType.STRING, signature);
        });
    }

    static void strip(ItemStack item) {
        item.editPersistentDataContainer(pdc -> {
            pdc.remove(ID);
            pdc.remove(SIGNATURE);
        });
    }

    /** Identifiant de l'ingrédient, ou null si l'item n'a pas de marque valide. */
    public static String read(ItemStack item, ActionSigner signer) {
        if (signer == null || item == null || item.isEmpty()) return null;
        var pdc = item.getPersistentDataContainer();
        if (!pdc.has(ID, PersistentDataType.STRING)) return null;
        String id = pdc.get(ID, PersistentDataType.STRING);
        return verify(id, pdc.get(SIGNATURE, PersistentDataType.STRING), signer) ? id : null;
    }
}
