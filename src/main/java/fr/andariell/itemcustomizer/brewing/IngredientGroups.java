package fr.andariell.itemcustomizer.brewing;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Groupes d'ingrédients de ingredients.yml (« n'importe quel œuf »), en lecture seule. L'API du plugin de brassage ne
 * donne pas leur liste.
 */
public final class IngredientGroups {

    /** @param key nom à écrire dans une recette, ex. #brewery:egg */
    public record Group(String key, String name, List<String> materials) {
    }

    private IngredientGroups() {
    }

    /** Vide si le fichier n'existe pas ou ne se lit pas : les groupes ne sont qu'un raccourci. */
    public static List<Group> read(Path file) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file.toFile());
        } catch (IOException | InvalidConfigurationException e) {
            return List.of();
        }
        List<Group> out = new ArrayList<>();
        for (Map<?, ?> m : yaml.getMapList("ingredient-groups")) {
            if (m.get("key") == null) continue;
            String key = m.get("key").toString().toLowerCase(Locale.ROOT);
            List<String> materials = new ArrayList<>();
            if (m.get("materials") instanceof List<?> l) {
                for (Object o : l) materials.add(String.valueOf(o).replaceFirst("^\\+{1,3}", ""));
            }
            Object name = m.get("display-name");
            out.add(new Group("#brewery:" + key, name instanceof String s ? s : key, List.copyOf(materials)));
        }
        return out;
    }
}
