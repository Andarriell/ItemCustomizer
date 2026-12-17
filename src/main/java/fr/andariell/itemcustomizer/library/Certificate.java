package fr.andariell.itemcustomizer.library;

import fr.andariell.itemcustomizer.action.ActionSigner;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * Certificat d'une récompense donnée depuis la bibliothèque : quel item, à qui, quand, quel exemplaire. Signé avec la
 * clé du serveur, comme les pouvoirs des items : /ic info dit si une récompense est authentique ou fabriquée (créatif,
 * éditeur NBT). L'en-tête diffère de celui des pouvoirs : une signature de l'un ne peut pas servir pour l'autre.
 *
 * @param number numéro d'exemplaire, 0 si l'item n'est pas numéroté (pas de {numero} dans son texte)
 */
public record Certificate(String id, String player, String date, int number) {

    static final NamespacedKey PAYLOAD = NamespacedKey.fromString("itemcustomizer:certificat");
    static final NamespacedKey SIGNATURE = NamespacedKey.fromString("itemcustomizer:certificat_signature");
    private static final String HEADER = "itemcustomizer-certificat v1";
    private static final int MAX_FIELD = 64;

    public enum Status { NONE, VALID, INVALID }

    public record Read(Status status, Certificate certificate) {
    }

    String encode() {
        return HEADER + "\nid=" + id + "\njoueur=" + player + "\ndate=" + date + "\nnumero=" + number + "\n";
    }

    /** Relit un certificat ; null s'il n'est pas reconnu (champs manquants ou démesurés). */
    static Certificate decode(String raw) {
        if (raw == null) return null;
        String[] lines = raw.split("\n");
        if (lines.length == 0 || !lines[0].equals(HEADER)) return null;
        String id = null, player = null, date = null;
        int number = 0;
        for (int i = 1; i < lines.length; i++) {
            int eq = lines[i].indexOf('=');
            if (eq < 0) continue;
            String key = lines[i].substring(0, eq), value = lines[i].substring(eq + 1);
            if (value.length() > MAX_FIELD) return null;
            switch (key) {
                case "id" -> id = ItemLibrary.ID.matcher(value).matches() ? value : null;
                case "joueur" -> player = value;
                case "date" -> date = value;
                case "numero" -> {
                    try {
                        number = Math.max(0, Integer.parseInt(value));
                    } catch (NumberFormatException e) {
                        return null;
                    }
                }
                default -> {
                }
            }
        }
        return id == null || player == null || date == null ? null : new Certificate(id, player, date, number);
    }

    /** Pose le certificat signé sur l'item ; sans clé lisible ({@code signer} null), l'item part sans certificat. */
    static void write(ItemStack item, Certificate c, ActionSigner signer) {
        if (signer == null) return;
        String payload = c.encode();
        String signature = signer.sign(payload);
        item.editPersistentDataContainer(pdc -> {
            pdc.set(PAYLOAD, PersistentDataType.STRING, payload);
            pdc.set(SIGNATURE, PersistentDataType.STRING, signature);
        });
    }

    static void strip(ItemStack item) {
        item.editPersistentDataContainer(pdc -> {
            pdc.remove(PAYLOAD);
            pdc.remove(SIGNATURE);
        });
    }

    public static Read read(ItemStack item, ActionSigner signer) {
        if (item == null || item.isEmpty()) return new Read(Status.NONE, null);
        var pdc = item.getPersistentDataContainer();
        if (!pdc.has(PAYLOAD)) return new Read(Status.NONE, null);
        String payload = pdc.get(PAYLOAD, PersistentDataType.STRING);
        if (signer == null || payload == null || !signer.verify(payload, pdc.get(SIGNATURE, PersistentDataType.STRING))) {
            return new Read(Status.INVALID, null);
        }
        Certificate c = decode(payload);
        return c == null ? new Read(Status.INVALID, null) : new Read(Status.VALID, c);
    }
}
