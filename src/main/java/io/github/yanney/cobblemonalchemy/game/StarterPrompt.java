package io.github.yanney.cobblemonalchemy.game;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.storage.player.GeneralPlayerData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Pendant la partie, Cobblemon ne propose plus de choisir un starter : ce serait un Pokémon gratuit,
 * et son rappel reste affiché en haut à droite tant qu'on n'a pas choisi.
 */
final class StarterPrompt {
    private static final Set<UUID> HIDDEN = new HashSet<>();

    private StarterPrompt() {}

    static void hide(ServerPlayer player) {
        GeneralPlayerData data = Cobblemon.INSTANCE.getPlayerDataManager().getGenericData(player);
        if (data.getStarterSelected() || data.getStarterLocked()) return;
        data.setStarterLocked(true);
        data.sendToPlayer(player);
        HIDDEN.add(player.getUUID());
    }

    static void restore(MinecraftServer server) {
        for (UUID id : HIDDEN) {
            GeneralPlayerData data = Cobblemon.INSTANCE.getPlayerDataManager().getGenericData(id);
            data.setStarterLocked(false);
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player != null) data.sendToPlayer(player);
        }
        HIDDEN.clear();
    }
}
