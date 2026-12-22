package io.github.yanney.cobblemonalchemy.game;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.reflect.TypeToken;
import io.github.yanney.cobblemonalchemy.alchemy.Workshop;
import io.github.yanney.cobblemonalchemy.config.AlchemyConfig;
import io.github.yanney.cobblemonalchemy.network.HudPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Compteurs de la partie : éléments découverts, Pokémon fabriqués, taille de l'équipe. */
public final class GameStats {
    private static final Map<UUID, Integer> CREATED = new HashMap<>();

    private GameStats() {}

    static JsonElement save() {
        return new Gson().toJsonTree(CREATED);
    }

    static void load(JsonElement saved) {
        CREATED.clear();
        CREATED.putAll(new Gson().fromJson(saved, new TypeToken<HashMap<UUID, Integer>>() {}));
    }

    public static void reset() {
        CREATED.clear();
    }

    public static void pokemonCreated(ServerPlayer p) {
        CREATED.merge(p.getUUID(), 1, Integer::sum);
    }

    public static int created(ServerPlayer p) {
        return CREATED.getOrDefault(p.getUUID(), 0);
    }

    public static int teamSize(ServerPlayer p) {
        int n = 0;
        for (Pokemon ignored : Cobblemon.INSTANCE.getStorage().getParty(p)) n++;
        return n;
    }

    public static List<HudPayload.Row> rows(MinecraftServer server) {
        List<HudPayload.Row> rows = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!p.isSpectator()) rows.add(new HudPayload.Row(p.getGameProfile().getName(), Workshop.found(p).size(), teamSize(p)));
        }
        return rows;
    }

    public static void announce(MinecraftServer server) {
        if (!AlchemyConfig.get().game.endOfGameStats) return;
        server.getPlayerList().broadcastSystemMessage(Component.translatable("stats.cobblemonalchemy.title")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isSpectator()) continue;
            server.getPlayerList().broadcastSystemMessage(Component.translatable("stats.cobblemonalchemy.line",
                    p.getGameProfile().getName(), Workshop.found(p).size(), created(p))
                    .withStyle(ChatFormatting.YELLOW), false);
        }
    }
}
