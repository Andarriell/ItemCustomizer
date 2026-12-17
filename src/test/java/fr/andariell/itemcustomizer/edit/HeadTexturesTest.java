package fr.andariell.itemcustomizer.edit;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class HeadTexturesTest {

    private static final String H = "0123456789abcdef".repeat(4);

    private static String b64(String json) {
        return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void empreinteEtAdresse() {
        assertEquals(H, HeadTextures.hash(H.toUpperCase()));
        assertEquals(H, HeadTextures.hash("  http://textures.minecraft.net/texture/" + H + " "));
        assertEquals(H, HeadTextures.hash("https://textures.minecraft.net/texture/" + H));
    }

    /** Valeur telle que la donnent les sites de têtes : seuls les champs utiles sont repris. */
    @Test
    void valeurDesSitesDeTetes() {
        String json = "{\"timestamp\":1700000000000,\"profileId\":\"abc\",\"textures\":{\"CAPE\":{\"url\":"
                + "\"http://textures.minecraft.net/texture/" + "f".repeat(64) + "\"},\"SKIN\":{\"url\":"
                + "\"http://textures.minecraft.net/texture/" + H + "\",\"metadata\":{\"model\":\"slim\"}}}}";
        assertEquals(H, HeadTextures.hash(b64(json)));
        assertEquals(H, HeadTextures.hash(HeadTextures.value(H)));
    }

    @Test
    void saisiesRefusees() {
        assertNull(HeadTextures.hash(null));
        assertNull(HeadTextures.hash(""));
        assertNull(HeadTextures.hash("abc"));
        assertNull(HeadTextures.hash("https://exemple.com/texture/" + H));
        assertNull(HeadTextures.hash("https://textures.minecraft.net/texture/" + H + "/../autre"));
        assertNull(HeadTextures.hash(b64("{\"textures\":{\"SKIN\":{\"url\":\"http://exemple.com/" + H + "\"}}}")));
        assertNull(HeadTextures.hash(b64("{\"textures\":{\"CAPE\":{\"url\":\"http://textures.minecraft.net/texture/" + H + "\"}}}")));
        assertNull(HeadTextures.hash("x".repeat(5000)));
    }

    /** La valeur enregistrée est toujours reconstruite : aucun texte venu de la saisie n'y entre. */
    @Test
    void valeurReconstruite() {
        String json = new String(Base64.getDecoder().decode(HeadTextures.value(H)), StandardCharsets.UTF_8);
        assertEquals("{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + H + "\"}}}", json);
        assertEquals(HeadTextures.id(H), HeadTextures.id(H));
        assertNotEquals(HeadTextures.id(H), HeadTextures.id("f".repeat(64)));
    }
}
