package io.github.yanney.cobblemonalchemy;

import io.github.yanney.cobblemonalchemy.config.AlchemyConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les réglages par défaut suivent la conception (docs/conception.md). */
class AlchemyConfigTest {
    private final AlchemyConfig config = new AlchemyConfig();

    @Test
    void oneHourThenLevelFiftyArena() {
        assertEquals(60, config.game.defaultMinutes);
        assertEquals(50, config.game.arenaLevel);
        assertFalse(config.game.offerStarter, "toute l'équipe se fabrique dans l'atelier");
    }

    @Test
    void strongerPokemonCostMore() {
        var w = config.workshop;
        assertTrue(w.costCommon < w.costRare && w.costRare < w.costLegendary);
        assertTrue(config.game.startLevels >= w.costCommon, "il faut pouvoir fabriquer un premier Pokémon tout de suite");
        assertTrue(config.game.startLevels < w.costLegendary, "pas de légendaire dès le lancement");
    }
}
