package fr.andariell.itemcustomizer.action;

import fr.andariell.itemcustomizer.action.ItemBehavior.Action;
import fr.andariell.itemcustomizer.action.ItemBehavior.Type;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActionSecurityTest {

    private static Logger quiet() {
        Logger log = Logger.getAnonymousLogger();
        log.setUseParentHandlers(false);
        return log;
    }

    private static ItemBehavior sample() {
        return ItemBehavior.empty().withCooldown(2.5).withMaxUses(3).withBlockUse(false)
                .plus(new Action(Type.MESSAGE, "<gold>Salut {joueur} !"))
                .plus(new Action(Type.SON, "minecraft:entity.player.levelup 1 1.5"))
                .plus(new Action(Type.COMMANDE, "give {joueur} diamond 3"));
    }

    @Test
    void encodeDecodeRoundTrip() {
        ItemBehavior a = sample();
        assertEquals(a, ItemBehavior.decode(a.encode()));
        assertTrue(a.hasCommands());
        assertFalse(ItemBehavior.empty().hasCommands());
    }

    @Test
    void newlinesCannotInjectExtraActions() {
        Action a = new Action(Type.MESSAGE, "bonjour\naction=commande op pirate");
        ItemBehavior decoded = ItemBehavior.decode(ItemBehavior.empty().plus(a).encode());
        assertNotNull(decoded);
        assertEquals(1, decoded.actions().size());
        assertEquals(Type.MESSAGE, decoded.actions().get(0).type());
    }

    @Test
    void decodeIsTolerantButStrictOnHeader() {
        assertNull(ItemBehavior.decode("n'importe quoi"));
        assertNull(ItemBehavior.decode(null));
        assertNull(ItemBehavior.decode("itemcustomizer-actions v1\nrecharge=1\n")); // pas d'identifiant
        ItemBehavior odd = ItemBehavior.decode("itemcustomizer-actions v1\nid=abc\nrecharge=NaN-pas-un-nombre\n"
                + "utilisations=-5\ninconnu=1\naction=volerdesdiamants x\naction=message ok\n");
        assertNotNull(odd);
        assertEquals(0, odd.cooldown());
        assertEquals(0, odd.maxUses());
        assertEquals(List.of(new Action(Type.MESSAGE, "ok")), odd.actions());
    }

    @Test
    void defaultActionsAreRemovedRatherThanStored() {
        assertTrue(ItemBehavior.empty().isDefault());
        assertFalse(ItemBehavior.empty().withCooldown(1).isDefault());
    }

    @Test
    void signatureDetectsTampering(@TempDir Path dir) {
        ActionSigner signer = ActionSigner.load(dir.resolve("cle.key"), quiet());
        assertNotNull(signer);
        String payload = sample().encode();
        String sig = signer.sign(payload);
        assertTrue(signer.verify(payload, sig));
        // Un joueur en créatif remplace la commande par la sienne en gardant la signature : refusé.
        String forged = payload.replace("give {joueur} diamond 3", "op Pirate");
        assertFalse(signer.verify(forged, sig));
        assertFalse(signer.verify(payload, "pas-une-signature"));
        assertFalse(signer.verify(payload, null));
        assertFalse(signer.verify(null, sig));
    }

    /** Une signature faite par un autre serveur (autre clé) n'est pas acceptée. */
    @Test
    void otherServerKeyIsRejected(@TempDir Path dir) {
        ActionSigner a = ActionSigner.load(dir.resolve("a.key"), quiet());
        ActionSigner b = ActionSigner.load(dir.resolve("b.key"), quiet());
        String payload = sample().encode();
        assertFalse(b.verify(payload, a.sign(payload)));
    }

    @Test
    void keyIsCreatedOnceThenReused(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("cle.key");
        ActionSigner first = ActionSigner.load(file, quiet());
        String content = Files.readString(file);
        ActionSigner second = ActionSigner.load(file, quiet());
        assertEquals(content, Files.readString(file), "la clé ne doit jamais être régénérée");
        String payload = sample().encode();
        assertTrue(second.verify(payload, first.sign(payload)));
    }

    /** Clé abîmée : actions désactivées (null), et surtout pas une nouvelle clé qui rendrait tous les items muets. */
    @Test
    void corruptKeyDisablesActionsWithoutReplacingIt(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("cle.key");
        Files.writeString(file, "abîmée !!!", StandardCharsets.UTF_8);
        assertNull(ActionSigner.load(file, quiet()));
        assertEquals("abîmée !!!", Files.readString(file, StandardCharsets.UTF_8));
    }
}
