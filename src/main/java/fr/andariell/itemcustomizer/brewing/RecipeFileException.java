package fr.andariell.itemcustomizer.brewing;

/** Fichier de recettes illisible ou modification refusée ; le message est en français et s'affiche tel quel au staff. */
public final class RecipeFileException extends Exception {

    public RecipeFileException(String message) {
        super(message);
    }

    public RecipeFileException(String message, Throwable cause) {
        super(message, cause);
    }
}
