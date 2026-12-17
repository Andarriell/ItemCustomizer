package fr.andariell.itemcustomizer.edit;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Textures de têtes : accepte ce que proposent les sites de têtes (empreinte, adresse textures.minecraft.net ou valeur
 * base64) mais n'en garde que l'empreinte de la texture, et reconstruit une valeur propre.
 * <p>
 * Pourquoi : la valeur base64 est un JSON lu par le client de chaque joueur qui voit la tête. Une valeur copiée d'un
 * site peut pointer ailleurs que vers les serveurs de Mojang (le client refuse, mais la tête reste cassée) ou porter
 * des champs inutiles et lourds. En ne gardant que l'empreinte, on ne stocke jamais un texte arbitraire.
 */
public final class HeadTextures {

    private static final String HASH = "[0-9a-fA-F]{32,64}";
    private static final Pattern RAW_HASH = Pattern.compile(HASH);
    private static final Pattern URL = Pattern.compile("https?://textures\\.minecraft\\.net/texture/(" + HASH + ")");
    /** Valeur base64 : au-delà de cette taille, ce n'est pas une texture de tête. */
    private static final int MAX_INPUT = 4096;

    private HeadTextures() {
    }

    /** Empreinte de la texture (hexadécimal, minuscules), ou null si la saisie n'est pas reconnue. */
    public static String hash(String input) {
        if (input == null) return null;
        String s = input.strip();
        if (s.isEmpty() || s.length() > MAX_INPUT) return null;
        if (RAW_HASH.matcher(s).matches()) return s.toLowerCase(Locale.ROOT);
        Matcher url = URL.matcher(s);
        if (url.matches()) return url.group(1).toLowerCase(Locale.ROOT);
        String json;
        try {
            json = new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return null;
        }
        // Seule l'adresse de la texture SKIN compte : la première adresse textures.minecraft.net après « SKIN ».
        int skin = json.indexOf("\"SKIN\"");
        if (skin < 0) return null;
        Matcher m = URL.matcher(json);
        return m.find(skin) ? m.group(1).toLowerCase(Locale.ROOT) : null;
    }

    /** Valeur « textures » propre, construite à partir de l'empreinte seule. */
    public static String value(String hash) {
        String json = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + hash + "\"}}}";
        return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    /** Identifiant stable dérivé de la texture : deux têtes identiques s'empilent. */
    public static UUID id(String hash) {
        return UUID.nameUUIDFromBytes(("itemcustomizer-tete:" + hash).getBytes(StandardCharsets.UTF_8));
    }
}
