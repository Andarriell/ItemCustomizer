package fr.andariell.itemcustomizer;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.InvalidDescriptionException;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Vérifie les fichiers embarqués dans le jar tels que le serveur les lira (après remplacement de ${version}). Un YAML
 * invalide ne se voit qu'au démarrage du serveur, où le plugin est alors ignoré : ce test le fait échouer dès la
 * compilation.
 */
class PluginResourcesTest {

    private static String resource(String name) throws IOException {
        try (InputStream in = PluginResourcesTest.class.getResourceAsStream("/" + name)) {
            assertNotNull(in, name + " absent des ressources");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void pluginYmlLoadsLikePaper() throws Exception {
        PluginDescriptionFile pdf;
        try (InputStream in = PluginResourcesTest.class.getResourceAsStream("/plugin.yml")) {
            assertNotNull(in, "plugin.yml absent des ressources");
            pdf = new PluginDescriptionFile(in);
        } catch (InvalidDescriptionException e) {
            throw new AssertionError("plugin.yml refusé par Paper : " + e.getCause(), e);
        }

        assertEquals("ItemCustomizer", pdf.getName());
        assertFalse(pdf.getVersion().contains("${"), "version non remplacée par le build : " + pdf.getVersion());
        Class<?> main = Class.forName(pdf.getMain(), false, getClass().getClassLoader());
        assertTrue(JavaPlugin.class.isAssignableFrom(main), pdf.getMain() + " n'hérite pas de JavaPlugin");
        assertEquals(Set.of("itemcustomizer", "ic"), pdf.getCommands().keySet());
        // /ic doit rester une commande à part : en alias, CMI couperait aussi la complétion de /icustom.
        assertEquals(List.of("icustom"), pdf.getCommands().get("itemcustomizer").get("aliases"));
        // Sans permission, la commande s'ouvrirait à tout le monde.
        pdf.getCommands().forEach((name, c) -> assertEquals(Perms.ANIMATEUR, c.get("permission"), name));

        // Celles du code et celles de plugin.yml : les mêmes. Une permission non déclarée n'aurait pas son défaut, une
        // permission déclarée pour rien ferait croire qu'elle protège quelque chose.
        Set<String> inCode = new HashSet<>();
        for (Field f : Perms.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) && f.getType() == String.class) inCode.add((String) f.get(null));
        }
        Map<String, Permission> declared = pdf.getPermissions().stream()
                .collect(Collectors.toMap(Permission::getName, Function.identity()));
        assertEquals(inCode, declared.keySet());
        // Tout est réservé à l'équipe, sauf profiter des items reçus.
        for (Permission p : declared.values()) {
            assertEquals(p.getName().equals(Perms.UTILISER) ? PermissionDefault.TRUE : PermissionDefault.OP, p.getDefault(),
                    p.getName());
        }
        // Chaque niveau comprend le précédent, jamais l'inverse : un animateur n'a pas l'accès console du staff.
        assertEquals(Map.of(Perms.STAFF, true), declared.get(Perms.ADMIN).getChildren());
        assertEquals(Map.of(Perms.ANIMATEUR, true), declared.get(Perms.STAFF).getChildren());
        assertEquals(Map.of(Perms.UTILISER, true), declared.get(Perms.ANIMATEUR).getChildren());
        assertEquals(Map.of(), declared.get(Perms.UTILISER).getChildren());
    }

    /** L'éditeur de recettes est réservé au serveur d'origine : la version partagée ne l'allume pas, et n'en parle pas. */
    @Test
    void brewingIsOffByDefault() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        try (InputStream in = PluginResourcesTest.class.getResourceAsStream("/config.yml")) {
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            assertFalse(text.contains(Settings.BREWING), "réglage annoncé dans le config.yml livré");
            yaml.loadFromString(text);
        }
        Logger log = Logger.getAnonymousLogger();
        log.setUseParentHandlers(false);
        assertFalse(Settings.load(yaml, log).brewing());
        yaml.set(Settings.BREWING, true);
        assertTrue(Settings.load(yaml, log).brewing());
        yaml.set(Settings.BREWING, "oui");
        assertFalse(Settings.load(yaml, log).brewing(), "une valeur illisible laisse éteint");
    }

    /** Le config.yml par défaut doit être du YAML valide et se lire sans aucun avertissement de borne. */
    @Test
    void defaultConfigIsValidAndInBounds() throws Exception {
        YamlConfiguration cfg = new YamlConfiguration();
        try {
            cfg.loadFromString(resource("config.yml"));
        } catch (InvalidConfigurationException e) {
            throw new AssertionError("config.yml invalide : " + e.getMessage(), e);
        }
        List<String> warnings = new ArrayList<>();
        Settings s = Settings.load(cfg, collecting(warnings));
        assertEquals(List.of(), warnings);
        assertEquals(12000, s.weightMax());
        assertFalse(s.prefix().isBlank());
    }

    @Test
    void outOfBoundsValuesAreClampedWithWarning() {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("limites.poids-max", 5);
        cfg.set("saisie.delai", 0);
        List<String> warnings = new ArrayList<>();
        Settings s = Settings.load(cfg, collecting(warnings));
        assertEquals(1000, s.weightMax());
        assertEquals(10, s.inputSeconds());
        assertEquals(2, warnings.size(), warnings.toString());
    }

    /** Un format de date invalide ne casse pas les dons : celui par défaut est utilisé, avec un avertissement. */
    @Test
    void invalidDateFormatFallsBack() {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("dons.format-date", "dd/MM/yyyy'");
        List<String> warnings = new ArrayList<>();
        Settings s = Settings.load(cfg, collecting(warnings));
        assertEquals("04/12/2026", s.dateFormat().format(java.time.LocalDate.of(2026, 12, 4)));
        assertEquals(1, warnings.size(), warnings.toString());
    }

    /** origines.ignorer : espaces de noms remis en minuscules, entrées invalides écartées avec un avertissement. */
    @Test
    void ignoredOriginsAreValidated() {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("origines.ignorer", List.of(" AntiDupe ", "verrous", "pas valide", "../x"));
        List<String> warnings = new ArrayList<>();
        Settings s = Settings.load(cfg, collecting(warnings));
        assertEquals(java.util.Set.of("antidupe", "verrous"), s.ignoredOrigins());
        assertEquals(2, warnings.size(), warnings.toString());
    }

    private static Logger collecting(List<String> sink) {
        Logger log = Logger.getAnonymousLogger();
        log.setUseParentHandlers(false);
        log.addHandler(new Handler() {
            @Override
            public void publish(LogRecord r) {
                if (r.getLevel().intValue() >= Level.WARNING.intValue()) sink.add(r.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
        return log;
    }
}
