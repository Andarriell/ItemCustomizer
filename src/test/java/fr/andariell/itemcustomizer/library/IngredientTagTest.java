package fr.andariell.itemcustomizer.library;

import fr.andariell.itemcustomizer.action.ActionSigner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IngredientTagTest {

    private static ActionSigner signer(Path dir, String name) {
        Logger log = Logger.getAnonymousLogger();
        log.setUseParentHandlers(false);
        return ActionSigner.load(dir.resolve(name), log);
    }

    /** Même ingrédient, même signature : c'est ce qui permet aux exemplaires de s'empiler. */
    @Test
    void sameIngredientSameSignature(@TempDir Path dir) {
        ActionSigner signer = signer(dir, "a.key");
        assertEquals(IngredientTag.sign("larme_dragon", signer), IngredientTag.sign("larme_dragon", signer));
        assertTrue(IngredientTag.verify("larme_dragon", IngredientTag.sign("larme_dragon", signer), signer));
    }

    /** Un identifiant recopié avec la signature d'un autre item, d'un autre serveur ou d'un certificat est refusé. */
    @Test
    void forgedTagsAreRefused(@TempDir Path dir) {
        ActionSigner signer = signer(dir, "a.key");
        assertFalse(IngredientTag.verify("larme_dragon", IngredientTag.sign("sucre", signer), signer));
        assertFalse(IngredientTag.verify("larme_dragon", IngredientTag.sign("larme_dragon", signer(dir, "b.key")), signer));
        assertFalse(IngredientTag.verify("larme_dragon",
                signer.sign(new Certificate("larme_dragon", "Steve", "2026-12-12", 0).encode()), signer));
        assertFalse(IngredientTag.verify("larme_dragon", null, signer));
        assertFalse(IngredientTag.verify("larme\nid=autre", "AAAA", signer));
        assertFalse(IngredientTag.verify(null, "AAAA", signer));
    }
}
