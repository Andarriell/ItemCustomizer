package fr.andariell.itemcustomizer.brewing;

import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.SequenceNode;
import org.yaml.snakeyaml.representer.Representer;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Texte de recipes.yml. Modifier une recette ne remplace que ses lignes : les commentaires du fichier (toute la
 * documentation de TheBrewingProject) et les autres recettes restent à l'octet près. Le réécrire en entier les
 * perdrait, et il appartient à un autre plugin.
 * <p>
 * Chaque modification est relue avant d'être rendue : si le résultat n'est pas exactement l'ancien contenu plus le
 * changement demandé, elle est refusée. Sans accès au serveur ni au disque : voir RecipeBook.
 */
public final class RecipeFile {

    private static final String SECTION = "recipes";

    /** Lignes d'une recette, incluses. */
    private record Block(int first, int last) {
    }

    /** Coupées à chaque « \n » : une ligne d'un fichier Windows garde son « \r », pour être réécrite à l'identique. */
    private final List<String> lines;
    /** Fin des lignes ajoutées : « \r » dans un fichier Windows, rien sinon. */
    private final String cr;
    /** Tout le fichier, pour vérifier qu'une modification ne touche à rien d'autre. */
    private final Map<String, Object> root;
    private final Map<String, Object> recipes;
    private final Map<String, Block> blocks;
    /** Ligne de « recipes: », -1 si elle n'existe pas. */
    private final int sectionLine;
    private final int indent;
    /** « recipes » sous une forme qu'on ne sait pas découper en lignes ({a: ..., b: ...}). */
    private final boolean inline;

    private RecipeFile(List<String> lines, String cr, Map<String, Object> root, Map<String, Object> recipes,
                       Map<String, Block> blocks, int sectionLine, int indent, boolean inline) {
        this.lines = lines;
        this.cr = cr;
        this.root = root;
        this.recipes = recipes;
        this.blocks = blocks;
        this.sectionLine = sectionLine;
        this.indent = indent;
        this.inline = inline;
    }

    private static Yaml yaml() {
        LoaderOptions loader = new LoaderOptions();
        loader.setAllowDuplicateKeys(false); // sinon la première des deux recettes disparaîtrait sans un mot
        DumperOptions dumper = new DumperOptions();
        dumper.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        dumper.setIndent(2);
        dumper.setIndicatorIndent(2);
        dumper.setIndentWithIndicator(true);
        dumper.setSplitLines(false);
        dumper.setAllowUnicode(true);
        dumper.setLineBreak(DumperOptions.LineBreak.UNIX);
        // SafeConstructor : uniquement des textes, nombres, listes et tables, jamais une classe nommée par le fichier.
        return new Yaml(new SafeConstructor(loader), new Representer(dumper), dumper, loader);
    }

    public static RecipeFile parse(String text) throws RecipeFileException {
        if (text.startsWith("﻿")) text = text.substring(1);
        String cr = text.contains("\r\n") ? "\r" : "";
        try {
            Object loaded = yaml().load(text);
            if (loaded != null && !(loaded instanceof Map)) throw new RecipeFileException("ce n'est pas un fichier de recettes");
            Map<String, Object> root = strings((Map<?, ?>) loaded);
            List<String> lines = Arrays.asList(text.split("\n", -1));
            Object section = root.get(SECTION);
            if (section != null && !(section instanceof Map)) {
                throw new RecipeFileException("« recipes » n'est pas une liste de recettes");
            }

            Map<String, Block> blocks = new LinkedHashMap<>();
            int sectionLine = -1, indent = 2;
            boolean inline = false;
            if (yaml().compose(new StringReader(text)) instanceof MappingNode top) {
                for (NodeTuple t : top.getValue()) {
                    if (!(t.getKeyNode() instanceof ScalarNode key) || !key.getValue().equals(SECTION)) continue;
                    sectionLine = key.getStartMark().getLine();
                    inline = top.getFlowStyle() == DumperOptions.FlowStyle.FLOW || key.getStartMark().getColumn() != 0;
                    if (!(t.getValueNode() instanceof MappingNode map) || map.getValue().isEmpty()) {
                        // Section vide (« recipes: » ou « recipes: {} ») : sa ligne sera réécrite.
                        inline |= t.getValueNode().getEndMark().getLine() != sectionLine;
                        continue;
                    }
                    inline |= map.getFlowStyle() == DumperOptions.FlowStyle.FLOW;
                    indent = map.getValue().getFirst().getKeyNode().getStartMark().getColumn();
                    for (NodeTuple recipe : map.getValue()) {
                        if (recipe.getKeyNode() instanceof ScalarNode id) {
                            int first = id.getStartMark().getLine(), last = lastLine(recipe.getValueNode());
                            while (last > first && lines.get(last).isBlank()) last--;
                            blocks.put(id.getValue(), new Block(first, last));
                        }
                    }
                }
            }
            return new RecipeFile(lines, cr, root, strings((Map<?, ?>) section), blocks, sectionLine, indent, inline);
        } catch (MarkedYAMLException e) {
            int line = e.getProblemMark() == null ? -1 : e.getProblemMark().getLine() + 1;
            throw new RecipeFileException("fichier YAML invalide" + (line > 0 ? " vers la ligne " + line : "") + " : "
                    + e.getProblem(), e);
        } catch (YAMLException e) {
            throw new RecipeFileException("fichier YAML invalide : " + e.getMessage(), e);
        }
    }

    /**
     * Dernière ligne du contenu. La fin d'un bloc, pour le lecteur YAML, est le début de la suite : elle engloberait
     * les commentaires placés avant la recette suivante. On descend donc jusqu'à la dernière valeur.
     */
    private static int lastLine(Node node) {
        if (node instanceof MappingNode m && m.getFlowStyle() != DumperOptions.FlowStyle.FLOW && !m.getValue().isEmpty()) {
            return lastLine(m.getValue().getLast().getValueNode());
        }
        if (node instanceof SequenceNode s && s.getFlowStyle() != DumperOptions.FlowStyle.FLOW && !s.getValue().isEmpty()) {
            return lastLine(s.getValue().getLast());
        }
        int line = node.getEndMark().getLine();
        // Texte en bloc (| ou >) : sa fin est le début de la ligne suivante.
        boolean textBlock = node instanceof ScalarNode s && (s.getScalarStyle() == DumperOptions.ScalarStyle.LITERAL
                || s.getScalarStyle() == DumperOptions.ScalarStyle.FOLDED);
        return textBlock && line > node.getStartMark().getLine() ? line - 1 : line;
    }

    /** Copie dont les clés sont des textes, comme les lit TheBrewingProject (une recette nommée 75 existe). */
    private static Map<String, Object> strings(Map<?, ?> map) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (map != null) map.forEach((k, v) -> out.put(String.valueOf(k), strings(v)));
        return out;
    }

    private static Object strings(Object value) {
        if (value instanceof Map<?, ?> m) return strings(m);
        if (value instanceof List<?> l) {
            List<Object> out = new ArrayList<>(l.size());
            for (Object o : l) out.add(strings(o));
            return out;
        }
        return value;
    }

    /** Copie modifiable et indépendante d'une recette. */
    static Map<String, Object> copy(Map<?, ?> recipe) {
        return strings(recipe);
    }

    /** Recettes dans l'ordre du fichier. Une recette mal formée (sans contenu) vaut une table vide. */
    public Map<String, Map<String, Object>> recipes() {
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        recipes.forEach((id, r) -> out.put(id, r instanceof Map<?, ?> m ? copy(m) : new LinkedHashMap<>()));
        return out;
    }

    /** Contenu d'une recette, ou null si elle n'existe pas. */
    public Map<String, Object> recipe(String id) {
        return recipes().get(id);
    }

    public String text() {
        return String.join("\n", lines);
    }

    /** Le fichier avec cette recette à la place de celle du même nom, ou ajoutée après la dernière. */
    public RecipeFile with(String id, Map<String, Object> recipe) throws RecipeFileException {
        checkEditable();
        List<String> out = new ArrayList<>(lines);
        Block old = blocks.get(id);
        List<String> block = dump(id, recipe);
        if (old != null) {
            out.subList(old.first(), old.last() + 1).clear();
            out.addAll(old.first(), block);
        } else if (blocks.isEmpty()) {
            if (sectionLine >= 0) {
                out.set(sectionLine, SECTION + ":" + cr);
                out.addAll(sectionLine + 1, block);
            } else {
                endLastLine(out);
                out.removeLast();
                out.add(SECTION + ":" + cr);
                out.addAll(block);
                out.add("");
            }
        } else {
            int end = blocks.values().stream().mapToInt(Block::last).max().orElseThrow() + 1;
            if (end == out.size()) endLastLine(out);
            out.addAll(end, block);
        }
        Map<String, Object> expected = new LinkedHashMap<>(recipes);
        expected.put(id, recipe);
        return checked(out, expected);
    }

    /** Le fichier sans cette recette. */
    public RecipeFile without(String id) throws RecipeFileException {
        checkEditable();
        Block old = blocks.get(id);
        if (old == null) throw new RecipeFileException("la recette « " + id + " » n'existe plus");
        List<String> out = new ArrayList<>(lines);
        out.subList(old.first(), old.last() + 1).clear();
        // « recipes: » sans rien dessous empêcherait TheBrewingProject de démarrer.
        if (blocks.size() == 1) out.set(sectionLine, SECTION + ": {}" + cr);
        Map<String, Object> expected = new LinkedHashMap<>(recipes);
        expected.remove(id);
        return checked(out, expected);
    }

    private void checkEditable() throws RecipeFileException {
        if (inline) {
            throw new RecipeFileException("les recettes y sont écrites sur une seule ligne ({...}) : mets-les en "
                    + "forme habituelle, une clé par ligne");
        }
    }

    /** Termine la dernière ligne d'un fichier qui finit sans saut de ligne, avant d'ajouter quelque chose après. */
    private void endLastLine(List<String> out) {
        if (out.getLast().isEmpty()) return;
        out.set(out.size() - 1, out.getLast() + cr);
        out.add("");
    }

    private List<String> dump(String id, Map<String, Object> recipe) {
        String margin = " ".repeat(indent);
        List<String> out = new ArrayList<>();
        for (String line : yaml().dump(Collections.singletonMap(id, recipe)).stripTrailing().split("\n", -1)) {
            out.add((line.isEmpty() ? line : margin + line) + cr);
        }
        return out;
    }

    /** Relit le résultat : seules les recettes attendues doivent avoir changé, et dans le même ordre. */
    private RecipeFile checked(List<String> changed, Map<String, Object> expected) throws RecipeFileException {
        RecipeFile after;
        try {
            after = parse(String.join("\n", changed));
        } catch (RecipeFileException e) {
            throw new RecipeFileException("modification abandonnée, le résultat serait illisible (" + e.getMessage() + ")", e);
        }
        Map<String, Object> before = new LinkedHashMap<>(root), now = new LinkedHashMap<>(after.root);
        before.remove(SECTION);
        now.remove(SECTION);
        if (!before.equals(now) || !after.recipes.equals(expected)
                || !List.copyOf(after.recipes.keySet()).equals(List.copyOf(expected.keySet()))) {
            throw new RecipeFileException("modification abandonnée : elle aurait changé autre chose dans le fichier "
                    + "(mise en forme inhabituelle). Modifie cette recette à la main");
        }
        return after;
    }
}
