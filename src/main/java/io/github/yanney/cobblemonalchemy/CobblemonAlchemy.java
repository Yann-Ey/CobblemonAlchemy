package io.github.yanney.cobblemonalchemy;

import io.github.yanney.cobblemonalchemy.alchemy.CreatedPokemon;
import io.github.yanney.cobblemonalchemy.alchemy.RecipeBook;
import io.github.yanney.cobblemonalchemy.command.AlchemyCommands;
import io.github.yanney.cobblemonalchemy.config.AlchemyConfig;
import io.github.yanney.cobblemonalchemy.game.ArenaBattles;
import io.github.yanney.cobblemonalchemy.game.ArenaStructure;
import io.github.yanney.cobblemonalchemy.game.GameManager;
import io.github.yanney.cobblemonalchemy.network.AlchemyNetworking;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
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
        RecipeBook.get();
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) -> AlchemyCommands.register(dispatcher));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            GameManager.tick(server);
            ArenaStructure.tickPaste(server);
            ArenaStructure.tickLights(server);
            ArenaBattles.tick(server);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> GameManager.onJoin(handler.player));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> GameManager.stop(server, false));
        LOGGER.info("Cobblemon Alchemy chargé");
    }
}
