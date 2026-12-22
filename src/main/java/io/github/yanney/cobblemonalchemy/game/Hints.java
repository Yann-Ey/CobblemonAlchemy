package io.github.yanney.cobblemonalchemy.game;

import com.cobblemon.mod.common.pokemon.Pokemon;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.reflect.TypeToken;
import io.github.yanney.cobblemonalchemy.config.AlchemyConfig;
import io.github.yanney.cobblemonalchemy.network.HintPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Les indices : de temps en temps, chaque joueur voit la silhouette d'un Pokémon fabriqué par un autre.
 * À lui de le reconnaître et de le refaire pour l'annuler.
 */
public final class Hints {
    /** Espèces déjà montrées à chaque joueur, pour ne pas répéter le même indice. */
    private static final Map<UUID, Set<String>> SHOWN = new HashMap<>();

    private record Target(ServerPlayer owner, ResourceLocation species) {}

    private Hints() {}

    static JsonElement save() {
        return new Gson().toJsonTree(SHOWN);
    }

    static void load(JsonElement saved) {
        SHOWN.clear();
        SHOWN.putAll(new Gson().fromJson(saved, new TypeToken<HashMap<UUID, Set<String>>>() {}));
    }

    public static void reset() {
        SHOWN.clear();
    }

    /** Appelé une fois par seconde pendant la partie. */
    public static void tick(MinecraftServer server, long secondsLeft) {
        AlchemyConfig.GameSettings cfg = AlchemyConfig.get().game;
        if (cfg.hintMinutes <= 0 || !cfg.cancelDuplicates || secondsLeft <= 0 || secondsLeft % (cfg.hintMinutes * 60L) != 0) return;
        send(server);
    }

    /** Envoie un indice à chaque joueur ; renvoie le nombre d'indices envoyés. */
    public static int send(MinecraftServer server) {
        int sent = 0;
        for (ServerPlayer viewer : server.getPlayerList().getPlayers()) {
            if (viewer.isSpectator()) continue;
            Target target = pick(server, viewer);
            if (target == null) {
                viewer.sendSystemMessage(Component.translatable("hint.cobblemonalchemy.none").withStyle(ChatFormatting.GRAY));
                continue;
            }
            SHOWN.computeIfAbsent(viewer.getUUID(), id -> new HashSet<>()).add(target.species.toString());
            String owner = target.owner.getGameProfile().getName();
            viewer.sendSystemMessage(Component.translatable("hint.cobblemonalchemy.chat", owner).withStyle(ChatFormatting.LIGHT_PURPLE));
            if (ServerPlayNetworking.canSend(viewer, HintPayload.TYPE)) {
                ServerPlayNetworking.send(viewer, new HintPayload(target.species.toString(), owner));
            }
            sent++;
        }
        return sent;
    }

    /** Un Pokémon adverse qu'on peut encore annuler (pas sous cadenas), si possible jamais montré à ce joueur. */
    private static Target pick(MinecraftServer server, ServerPlayer viewer) {
        List<Target> fresh = new ArrayList<>(), seen = new ArrayList<>();
        Set<String> shown = SHOWN.getOrDefault(viewer.getUUID(), Set.of());
        for (ServerPlayer owner : server.getPlayerList().getPlayers()) {
            if (owner == viewer || owner.isSpectator()) continue;
            for (Pokemon p : Cancellation.madeDuringGame(owner)) {
                if (p.getUuid().equals(Cancellation.locked(owner))) continue;
                ResourceLocation species = p.getSpecies().getResourceIdentifier();
                (shown.contains(species.toString()) ? seen : fresh).add(new Target(owner, species));
            }
        }
        List<Target> from = fresh.isEmpty() ? seen : fresh;
        return from.isEmpty() ? null : from.get(GameManager.random().nextInt(from.size()));
    }
}
