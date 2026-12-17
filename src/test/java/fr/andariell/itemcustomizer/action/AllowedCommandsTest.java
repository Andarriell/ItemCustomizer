package fr.andariell.itemcustomizer.action;

import fr.andariell.itemcustomizer.action.ItemBehavior.Action;
import fr.andariell.itemcustomizer.action.ItemBehavior.Type;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AllowedCommandsTest {

    private final List<String> warnings = new ArrayList<>();

    private AllowedCommands list(String... lines) {
        return AllowedCommands.of(List.of(lines), log());
    }

    private Logger log() {
        Logger log = Logger.getAnonymousLogger();
        log.setUseParentHandlers(false);
        log.addHandler(new Handler() {
            @Override public void publish(LogRecord r) { warnings.add(r.getMessage()); }
            @Override public void flush() { }
            @Override public void close() { }
        });
        return log;
    }

    private static boolean allows(AllowedCommands c, String command) {
        return c.allows(new Action(Type.COMMANDE, command));
    }

    @ParameterizedTest
    @ValueSource(strings = {"give {joueur} diamond 3", "/give {joueur} diamond 3", "GIVE {joueur} minecraft:diamond",
            "  give   {joueur}  diamond", "give {joueur} diamond {cible}", "minecraft:give {joueur} diamond", "spawn"})
    void allowedNamePassesWithItsArguments(String command) {
        assertTrue(allows(list("give", "/Spawn"), command));
        assertEquals(List.of(), warnings);
    }

    @ParameterizedTest
    @ValueSource(strings = {"op {joueur}", "minecraft:op {joueur}", "OP {joueur}", "//op {joueur}", "/ op {joueur}",
            "execute as {joueur} run op {joueur}", "lp user {joueur} permission set * true", "stop", "giveall diamond",
            "autre:give {joueur} diamond", "give @a diamond", "give {joueur} @a", "give {cible_nom} diamond",
            "give {joueur} command_block[block_entity_data={id:command_block,Command:\"op Pirate\"}]",
            "give {joueur} diamond {Command:\"op Pirate\"}", "give {joueur} {cib{joueur}le}", "give {joueur} <click:run_command:/op>", ""})
    void anythingElseIsRefused(String command) {
        assertFalse(allows(list("give"), command), command);
    }

    @Test
    void completeLineAllowsOnlyThatCommand() {
        AllowedCommands c = list("lp user {joueur} parent addtemp vip 1d", "execute at {joueur} run summon lightning_bolt");
        assertEquals(List.of(), warnings);
        assertTrue(allows(c, "/lp user {joueur}  parent addtemp vip 1d"));
        assertTrue(allows(c, "execute at {joueur} run summon lightning_bolt"));
        for (String other : List.of("lp user {joueur} parent addtemp vip 1d extra", "lp user {joueur} parent addtemp admin 1d",
                "lp user {joueur} parent addtemp vip", "lp", "execute at {joueur} run op {joueur}")) {
            assertFalse(allows(c, other), other);
        }
    }

    /** Une faute de l'admin dans config.yml ne doit pas tout rouvrir : la ligne est ignorée, et c'est dit. */
    @ParameterizedTest
    @ValueSource(strings = {"", "/", "op", "/op", "OP", "minecraft:op", "deop", "op {joueur}", "execute", "minecraft:execute",
            "execute as {joueur} run op {joueur}", "execute run minecraft:op {joueur}", "lp", "luckperms:lp", "function",
            "data", "sudo", "essentials:sudo", "cmi", "cmi op {joueur}", "cmi sudo {joueur} /op {joueur}", "stop", "icustom"})
    void dangerousLinesAreIgnored(String line) {
        AllowedCommands c = list(line);
        assertEquals(List.of(), c.list());
        assertEquals(1, warnings.size());
        for (String command : List.of("op {joueur}", "execute as {joueur} run op {joueur}", "execute run minecraft:op {joueur}",
                "lp user {joueur} permission set *", "cmi op {joueur}", "cmi sudo {joueur} op", "stop")) {
            assertFalse(allows(c, command), command);
        }
    }

    @Test
    void playerCommandsAreRetired() {
        AllowedCommands c = list("spawn", "lp user {joueur} parent addtemp vip 1d");
        for (String command : List.of("spawn", "spawn {joueur}", "lp user {joueur} parent addtemp vip 1d", "op Pirate")) {
            Action a = new Action(Type.COMMANDE_JOUEUR, command);
            assertFalse(c.allows(a), command);
            assertTrue(c.problem(a).contains("n'existent plus"), c.problem(a));
        }
        assertTrue(allows(c, "spawn {joueur}"));
        assertTrue(c.allows(new Action(Type.MESSAGE, "op {joueur}")), "un message n'est pas une commande");
    }

    @Test
    void emptyListAllowsNothing() {
        assertFalse(allows(list(), "give {joueur} diamond"));
    }

    @Test
    void refusalSaysWhy() {
        AllowedCommands c = list("give");
        assertEquals("/op n'est pas permise dans un item", c.problem(new Action(Type.COMMANDE, "op {joueur}")));
        assertTrue(c.problem(new Action(Type.COMMANDE, "give @a diamond")).contains("@"));
        assertNull(c.problem(new Action(Type.COMMANDE, "give {joueur} diamond")));
        Action bad = new Action(Type.COMMANDE, "op {joueur}");
        assertEquals(List.of(bad), c.refused(List.of(
                new Action(Type.MESSAGE, "x"), new Action(Type.COMMANDE, "give {joueur} diamond"), bad)));
    }

    @Test
    void repeatedLinesCountOnceAndTooManyAreCut() {
        assertEquals(List.of("give"), list("give", "/GIVE", "minecraft:give").list());
        List<String> many = IntStream.range(0, AllowedCommands.MAX_LINES + 5).mapToObj(i -> "commande" + i).toList();
        assertEquals(AllowedCommands.MAX_LINES, AllowedCommands.of(many, log()).list().size());
        assertEquals(1, warnings.size());
    }

    /** CMI remplace /effect par le sien, qui a une autre syntaxe : celle de Minecraft doit aller à Minecraft. */
    @Test
    void effectGoesToMinecraft() {
        assertEquals("minecraft:effect give Bob speed 10", AllowedCommands.resolve("effect give {joueur} speed 10", "Bob", ""));
        assertEquals("minecraft:effect clear Bob", AllowedCommands.resolve("/effect clear {joueur}", "Bob", ""));
        assertEquals("effect Bob speed 10 1", AllowedCommands.resolve("effect {joueur} speed 10 1", "Bob", ""));
    }

    @Test
    void resolveFillsNamesButNeverAnArgument() {
        assertEquals("give Bob diamond 3", AllowedCommands.resolve("/GIVE  {joueur}   diamond 3", "Bob", ""));
        assertEquals("give .Bedrock_1 apple", AllowedCommands.resolve("give {cible} apple", "Bob", ".Bedrock_1"));
        for (String name : List.of("Bob diamond", "@a", "", "Bob[x=1]", "Bob\top")) {
            assertThrows(IllegalArgumentException.class, () -> AllowedCommands.resolve("give {joueur} diamond", name, ""), name);
        }
        // Une variable absente de la commande n'est pas vérifiée : pas de cible pour un clic droit.
        assertEquals("spawn", AllowedCommands.resolve("spawn", "Bob", ""));
    }
}
