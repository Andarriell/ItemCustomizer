package fr.andariell.itemcustomizer.brewing;

import java.util.Map;

/** Recette qu'un joueur est en train de régler : rien n'est écrit dans le fichier avant « Enregistrer ». */
public final class RecipeDraft {

    private final BrewRecipe recipe;
    /** Contenu dans le fichier à l'ouverture ou au dernier enregistrement ; null si elle n'y est pas. */
    private Map<String, Object> saved;

    RecipeDraft(BrewRecipe recipe, Map<String, Object> saved) {
        this.recipe = recipe;
        this.saved = saved;
    }

    public BrewRecipe recipe() {
        return recipe;
    }

    Map<String, Object> saved() {
        return saved;
    }

    void markSaved() {
        saved = recipe.data();
    }

    /** Jamais enregistrée. */
    public boolean isNew() {
        return saved == null;
    }

    /** A-t-elle des changements à enregistrer ? (l'ouvrir sans rien changer n'en fait pas) */
    public boolean changed() {
        return saved == null || !new BrewRecipe(recipe.id(), saved).data().equals(recipe.data());
    }
}
