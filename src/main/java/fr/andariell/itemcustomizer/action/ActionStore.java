package fr.andariell.itemcustomizer.action;

import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/** Lecture et écriture du comportement signé (ItemBehavior) dans les données de l'item (PersistentDataContainer). */
public final class ActionStore {

    static final NamespacedKey PAYLOAD = NamespacedKey.fromString("itemcustomizer:actions");
    static final NamespacedKey SIGNATURE = NamespacedKey.fromString("itemcustomizer:actions_signature");
    /** Utilisations restantes : non signées, elles changent à chaque usage (le maximum, lui, est signé). */
    static final NamespacedKey USES_LEFT = NamespacedKey.fromString("itemcustomizer:utilisations");

    public enum Status { NONE, VALID, INVALID }

    /** Comportement lu dans un item : {@code behavior} n'est renseigné que si la signature est valide. */
    public record Read(Status status, ItemBehavior behavior) {
    }

    /** Lectures déjà vérifiées, par texte signé : les effets passifs relisent les inventaires chaque seconde. */
    private static final int CACHE_SIZE = 512;

    private static final Read NONE = new Read(Status.NONE, null);
    private static final Read INVALID = new Read(Status.INVALID, null);

    private final ActionSigner signer;
    /** Thread principal uniquement (événements, tâches) ; ordre d'accès pour retirer la lecture la plus ancienne. */
    private final Map<String, Read> cache = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Read> eldest) {
            return size() > CACHE_SIZE;
        }
    };

    /** {@code signer} null : clé illisible, aucune action n'est reconnue ni modifiable. */
    public ActionStore(ActionSigner signer) {
        this.signer = signer;
    }

    public boolean available() {
        return signer != null;
    }

    public Read read(ItemStack item) {
        if (item == null || item.getType().isAir()) return NONE;
        var pdc = item.getPersistentDataContainer();
        if (!pdc.has(PAYLOAD)) return NONE;
        String payload = pdc.get(PAYLOAD, PersistentDataType.STRING);
        String signature = pdc.get(SIGNATURE, PersistentDataType.STRING);
        if (payload == null) return INVALID; // clé présente mais d'un autre type : données fabriquées
        if (signer == null) return INVALID;
        // Le résultat ne dépend que du texte et de sa signature : on le garde (signature vérifiée une seule fois).
        // Longueur en tête : deux couples (texte, signature) différents ne peuvent pas donner la même clé.
        String cacheKey = payload.length() + ":" + payload + signature;
        Read cached = cache.get(cacheKey);
        if (cached != null) return cached;
        Read read;
        if (!signer.verify(payload, signature)) {
            read = INVALID;
        } else {
            ItemBehavior behavior = ItemBehavior.decode(payload);
            read = behavior == null ? INVALID : new Read(Status.VALID, behavior);
        }
        cache.put(cacheKey, read);
        return read;
    }

    /** Comportement valide de l'item, ou null (aucun, ou signature invalide). */
    public ItemBehavior behavior(ItemStack item) {
        Read read = read(item);
        return read.status() == Status.VALID ? read.behavior() : null;
    }

    /**
     * Un item aux pouvoirs non reconnus demandait-il de bloquer son usage normal au clic droit ? On respecte cette
     * demande sans signature : refuser un clic ne donne aucun pouvoir, et sans cela une récompense venue d'un serveur
     * à la clé différente serait mangée, lancée ou détruite pour rien.
     */
    boolean asksToBlockUse(ItemStack item) {
        String payload = item.getPersistentDataContainer().get(PAYLOAD, PersistentDataType.STRING);
        ItemBehavior asked = payload == null ? null : ItemBehavior.decode(payload);
        return asked != null && blocksUse(asked);
    }

    /**
     * L'usage normal (poser, manger, lancer) n'est bloqué que si l'item a des actions au clic droit : une nourriture
     * qui n'a qu'une protection ou un effet passif doit rester mangeable.
     */
    static boolean blocksUse(ItemBehavior b) {
        return b.blockUse() && !b.actions(ItemBehavior.Trigger.CLIC_DROIT).isEmpty();
    }

    /** Écrit (et signe) le comportement ; null ou réglages par défaut = tout retirer. Remet les utilisations à neuf. */
    public void write(ItemStack item, ItemBehavior actions) {
        if (signer == null) throw new IllegalStateException("clé des actions illisible : actions désactivées");
        item.editPersistentDataContainer(pdc -> {
            pdc.remove(USES_LEFT);
            if (actions == null || actions.isDefault()) {
                pdc.remove(PAYLOAD);
                pdc.remove(SIGNATURE);
                return;
            }
            String payload = actions.encode();
            pdc.set(PAYLOAD, PersistentDataType.STRING, payload);
            pdc.set(SIGNATURE, PersistentDataType.STRING, signer.sign(payload));
        });
    }

    /**
     * Retire les pouvoirs d'une copie affichée dans un menu : sinon le texte signé part vers le client, et un client
     * modifié en créatif pourrait en refaire un vrai item.
     */
    public static void strip(ItemStack shown) {
        shown.editPersistentDataContainer(pdc -> {
            pdc.remove(PAYLOAD);
            pdc.remove(SIGNATURE);
            pdc.remove(USES_LEFT);
        });
    }

    public static int usesLeft(ItemStack item, ItemBehavior actions) {
        Integer left = item.getPersistentDataContainer().get(USES_LEFT, PersistentDataType.INTEGER);
        return left == null || left < 1 || left > actions.maxUses() ? actions.maxUses() : left;
    }

    static void setUsesLeft(PersistentDataContainer pdc, int left) {
        pdc.set(USES_LEFT, PersistentDataType.INTEGER, left);
    }
}
