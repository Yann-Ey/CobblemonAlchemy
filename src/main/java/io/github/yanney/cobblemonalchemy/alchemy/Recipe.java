package io.github.yanney.cobblemonalchemy.alchemy;

import com.cobblemon.mod.common.pokemon.Pokemon;

import java.util.List;

/**
 * Comment un Pokémon a été fabriqué, noté sur le Pokémon lui-même pour être montré au Panthéon : l'élément mis dans la
 * Poké Ball, puis chaque élément ajouté ou {@link #TWIN}. Vide pour un Pokémon qui ne vient pas de l'atelier.
 */
public final class Recipe {
    /** Fusion avec un Pokémon de la même espèce. */
    public static final String TWIN = "x2";
    private static final String KEY = "cobblemonalchemy_recipe";

    private Recipe() {}

    static void add(Pokemon pokemon, String step) {
        String before = pokemon.getPersistentData().getString(KEY);
        pokemon.getPersistentData().putString(KEY, before.isEmpty() ? step : before + "," + step);
    }

    public static List<String> of(Pokemon pokemon) {
        String steps = pokemon.getPersistentData().getString(KEY);
        return steps.isEmpty() ? List.of() : List.of(steps.split(","));
    }
}
