package io.github.yanney.cobblemonalchemy;

import io.github.yanney.cobblemonalchemy.alchemy.RecipeBook;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le livre de recettes est cohérent : tout est atteignable, et les légendaires demandent d'explorer. */
class RecipeBookTest {
    private static final Set<String> LEGENDARY = Set.of("ozone", "glacier", "tonnerre", "phenix", "arc_en_ciel", "abysses", "clone", "gene");
    private final RecipeBook book = RecipeBook.get();

    @Test
    void fiveStartingElements() {
        assertEquals(Set.of("eau", "feu", "terre", "vent", "pokeball"), book.startingElements());
    }

    @Test
    void orderDoesNotMatter() {
        assertEquals("vapeur", book.combine("eau", "feu"));
        assertEquals("vapeur", book.combine("feu", "eau"));
        assertNull(book.combine("eau", "pokeball"));
    }

    @Test
    void volcanoGivesMagmar() {
        assertEquals("volcan", book.combine("terre", "lave"));
        assertEquals("magmar", book.element("volcan").pokemon);
    }

    @Test
    void everythingIsReachable() {
        Set<String> from = new HashSet<>(book.startingElements());
        for (String id : book.ids()) if (book.element(id).scanOnly) from.add(id);
        Set<String> missing = new HashSet<>(book.ids());
        missing.removeAll(book.reachableFrom(from));
        assertTrue(missing.isEmpty(), "éléments impossibles à obtenir : " + missing);
    }

    @Test
    void legendariesNeedAScannedElement() {
        Set<String> withoutScan = book.reachableFrom(book.startingElements());
        for (String id : LEGENDARY) assertFalse(withoutScan.contains(id), id + " s'obtient sans explorer");
        for (String id : book.ids()) {
            if (book.element(id).scanOnly) assertFalse(withoutScan.contains(id), id + " ne doit s'obtenir que par scan");
        }
    }

    @Test
    void everyElementMakesADifferentPokemon() {
        Set<String> seen = new HashSet<>();
        for (String id : book.ids()) {
            if (id.equals(RecipeBook.POKE_BALL)) continue;
            String pokemon = book.element(id).pokemon;
            assertNotNull(pokemon, id + " ne donne aucun Pokémon");
            assertTrue(seen.add(pokemon), pokemon + " sort de deux éléments");
        }
    }
}
