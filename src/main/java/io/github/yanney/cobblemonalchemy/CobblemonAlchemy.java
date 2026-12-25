package io.github.yanney.cobblemonalchemy;

import io.github.yanney.cobblemonalchemy.alchemy.CreatedPokemon;
import io.github.yanney.cobblemonalchemy.alchemy.RecipeBook;
import io.github.yanney.cobblemonalchemy.command.AlchemyCommands;
import io.github.yanney.cobblemonalchemy.config.AlchemyConfig;
import io.github.yanney.cobblemonalchemy.game.ArenaBattles;
import io.github.yanney.cobblemonalchemy.game.ArenaStructure;
import io.github.yanney.cobblemonalchemy.game.GameManager;
import io.github.yanney.cobblemonalchemy.game.StealJoker;
import io.github.yanney.cobblemonalchemy.game.TeamChoice;
import io.github.yanney.cobblemonalchemy.network.AlchemyNetworking;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Cobblemon Alchemy : on combine des éléments dans un atelier portable (façon Infinite Craft) pour fabriquer
 * son équipe de Pokémon, pendant une partie chronométrée, puis combat final dans l'arène.
 */
public class CobblemonAlchemy implements ModInitializer {
    public static final String MOD_ID = "cobblemonalchemy";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        AlchemyConfig.load();
        AlchemyNetworking.register();
        ArenaBattles.register();
        CreatedPokemon.register();
        StealJoker.register();
        RecipeBook.get();
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) -> AlchemyCommands.register(dispatcher));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            GameManager.tick(server);
            ArenaStructure.tickPaste(server);
            ArenaStructure.tickLights(server);
            TeamChoice.tick(server);
            ArenaBattles.tick(server);
        });
        ArenaStructure.register();
        ServerLifecycleEvents.SERVER_STARTED.register(GameManager::restore);
        ServerLifecycleEvents.SERVER_STOPPING.register(GameManager::shutdown);
        PlayerSaves.register();
        LOGGER.info("Cobblemon Alchemy chargé");
    }
}
