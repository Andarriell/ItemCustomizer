package fr.andariell.itemcustomizer.action;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Signature des actions enregistrées dans les items (HMAC-SHA256 avec une clé propre au serveur).
 *
 * <p>Pourquoi : les actions sont stockées dans l'item, et un joueur en créatif peut fabriquer un item avec n'importe
 * quelles données. Sans signature, il pourrait écrire une action « commande: op MonPseudo » et la faire exécuter par
 * la console. Une action sans signature valide n'est jamais exécutée.
 */
public final class ActionSigner {

    private static final String ALGO = "HmacSHA256";
    private final SecretKeySpec key;

    ActionSigner(byte[] secret) {
        this.key = new SecretKeySpec(secret, ALGO);
    }

    /**
     * Charge la clé, ou la crée au premier démarrage. Null si le fichier existe mais est illisible : les actions sont
     * alors désactivées. On ne régénère pas la clé dans ce cas, sinon tous les items existants deviendraient muets
     * sans que personne ne comprenne pourquoi.
     */
    public static ActionSigner load(Path file, Logger log) {
        try {
            if (Files.notExists(file)) {
                byte[] secret = new byte[32];
                new SecureRandom().nextBytes(secret);
                Files.createDirectories(file.getParent());
                Files.writeString(file, Base64.getEncoder().encodeToString(secret) + "\n", StandardCharsets.UTF_8);
                log.info("Clé des actions créée : " + file.getFileName() + " (à garder secrète, voir config.yml).");
                return new ActionSigner(secret);
            }
            byte[] secret = Base64.getDecoder().decode(Files.readString(file, StandardCharsets.UTF_8).strip());
            if (secret.length < 16) throw new IllegalArgumentException("clé trop courte");
            return new ActionSigner(secret);
        } catch (IOException | IllegalArgumentException e) {
            log.log(Level.SEVERE, "Clé des actions illisible (" + file.getFileName() + ") : les pouvoirs des items "
                    + "(actions, protections, effets passifs) sont désactivés et les récompenses sont données sans "
                    + "certificat. Restaure le fichier d'origine (ou supprime-le pour en créer un nouveau : les pouvoirs "
                    + "et certificats des items existants ne seront alors plus reconnus).", e);
            return null;
        }
    }

    public String sign(String payload) {
        return Base64.getEncoder().encodeToString(mac(payload));
    }

    public boolean verify(String payload, String signature) {
        if (payload == null || signature == null) return false;
        byte[] given;
        try {
            given = Base64.getDecoder().decode(signature);
        } catch (IllegalArgumentException e) {
            return false;
        }
        return MessageDigest.isEqual(mac(payload), given); // comparaison en temps constant
    }

    private byte[] mac(String payload) {
        try {
            Mac mac = Mac.getInstance(ALGO);
            mac.init(key);
            return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 indisponible", e); // toujours présent dans Java
        }
    }
}
