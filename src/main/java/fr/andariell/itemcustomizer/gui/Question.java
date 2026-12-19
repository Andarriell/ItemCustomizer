package fr.andariell.itemcustomizer.gui;

import fr.andariell.itemcustomizer.text.ItemText;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

/**
 * Question posée dans une fenêtre (voir {@link AskDialog}).
 *
 * @param help      aide affichée au-dessus du champ (MiniMessage), un élément par paragraphe
 * @param label     nom du champ
 * @param maxLength longueur acceptée ; un texte actuel déjà plus long reste entier, pour pouvoir le raccourcir
 * @param current   texte déjà écrit dans le champ, à corriger ; null : aucun
 * @param render    pour un texte en couleur, ce qu'il donnera une fois enregistré ; null : ce texte n'a pas de couleurs
 * @param block     vrai pour un texte de plusieurs lignes
 */
record Question(String title, List<String> help, String label, int maxLength, String current,
                Function<String, Component> render, boolean block) {

    /** Un nom, une ligne de description, un message... : large, les balises d'un dégradé prennent de la place. */
    static final int TEXT = 1024;
    /** Une description entière. */
    static final int BLOCK = 8192;
    /** Un identifiant, un pseudo, une couleur. */
    static final int WORD = 100;

    /** Comment écrire une couleur soi-même. */
    static final String COLORS = "<gray>Couleurs : <white>\\<red>\\<bold>Texte</white>, "
            + "<white>\\<gradient:red:gold>Texte</white> ou <white>&c&lTexte";

    Question {
        help = List.copyOf(help);
    }

    /** Texte sans couleurs : identifiant, pseudo, code... */
    static Question word(String title, String label, String current, String... help) {
        return new Question(title, List.of(help), label, WORD, current, null, false);
    }

    /** Texte en couleur : l'aide rappelle comment les écrire, et la fenêtre peut en montrer le rendu. */
    static Question colored(String title, String label, String current, TextColor color, String... help) {
        return rendered(title, label, current, typed -> ItemText.parse(typed).colorIfAbsent(color), help);
    }

    /** Comme {@link #colored}, pour un texte dont le rendu ne dépend pas que de ce qui est écrit. */
    static Question rendered(String title, String label, String current, Function<String, Component> render, String... help) {
        List<String> all = new ArrayList<>(Arrays.asList(help));
        all.add(COLORS);
        return new Question(title, all, label, TEXT, current, render, false);
    }

    /** Texte de plusieurs lignes. Leur nombre est à vérifier en l'appliquant. */
    static Question block(String title, String label, String current, Function<String, Component> render, String... help) {
        return new Question(title, List.of(help), label, BLOCK, current, render, true);
    }

    /** Autre identifiant pour un item de la bibliothèque ; {@code proposed} est déjà écrit. */
    static Question id(String proposed) {
        return word("Enregistrer sous un autre identifiant", "Identifiant", proposed,
                "<yellow>Lettres sans accent, chiffres, _ et -, par exemple <white>epee_feu</white>.");
    }

    Question withMaxLength(int max) {
        return new Question(title, help, label, max, current, render, block);
    }
}
