package io.github.yanney.cobblemonalchemy.game;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.storage.PokemonStore;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.Species;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import io.github.yanney.cobblemonalchemy.alchemy.FrenchNames;
import io.github.yanney.cobblemonalchemy.alchemy.Workshop;
import io.github.yanney.cobblemonalchemy.config.AlchemyConfig;
import io.github.yanney.cobblemonalchemy.network.CancelPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * L'annulation : une espèce que deux joueurs possèdent disparaît de toutes les équipes, et plus personne ne peut la refaire
 * de la partie. Seule l'espèce exacte compte (Magmar n'annule pas Maganon).
 * Chaque joueur a un cadenas, à poser une seule fois, qui protège un Pokémon.
 *
 * <p>Les Pokémon que les joueurs avaient avant la partie ne sont jamais touchés.
 */
public final class Cancellation {
    private static final Set<ResourceLocation> BURNED = new HashSet<>();
    private static final Map<UUID, UUID> LOCKS = new HashMap<>();
    /** Pokémon que chaque joueur avait déjà en entrant dans la partie. */
    private static final Map<UUID, Set<UUID>> OWNED_BEFORE = new HashMap<>();

    private record Owned(ServerPlayer player, PokemonStore<?> store, Pokemon pokemon) {}

    private Cancellation() {}

    static JsonObject save() {
        Gson gson = new Gson();
        JsonObject o = new JsonObject();
        o.add("burned", gson.toJsonTree(BURNED.stream().map(ResourceLocation::toString).toList()));
        o.add("locks", gson.toJsonTree(LOCKS));
        o.add("ownedBefore", gson.toJsonTree(OWNED_BEFORE));
        return o;
    }

    static void load(JsonObject saved) {
        reset();
        Gson gson = new Gson();
        for (JsonElement id : saved.getAsJsonArray("burned")) BURNED.add(ResourceLocation.parse(id.getAsString()));
        LOCKS.putAll(gson.fromJson(saved.get("locks"), new TypeToken<HashMap<UUID, UUID>>() {}));
        OWNED_BEFORE.putAll(gson.fromJson(saved.get("ownedBefore"), new TypeToken<HashMap<UUID, Set<UUID>>>() {}));
    }

    public static void reset() {
        BURNED.clear();
        LOCKS.clear();
        OWNED_BEFORE.clear();
    }

    /** Début de partie : note ce que chacun possède déjà. */
    public static void begin(MinecraftServer server) {
        reset();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) ownedBefore(p);
    }

    /** Un joueur arrivé en cours de partie est noté la première fois qu'on le voit. */
    private static Set<UUID> ownedBefore(ServerPlayer player) {
        return OWNED_BEFORE.computeIfAbsent(player.getUUID(), id -> {
            Set<UUID> set = new HashSet<>();
            for (PokemonStore<?> store : stores(player)) for (Pokemon p : store) set.add(p.getUuid());
            return set;
        });
    }

    private static List<PokemonStore<?>> stores(ServerPlayer player) {
        var storage = Cobblemon.INSTANCE.getStorage();
        return List.of(storage.getParty(player), storage.getPC(player));
    }

    /** Les Pokémon obtenus pendant la partie, équipe et PC, avec l'endroit où ils sont rangés. */
    private static List<Owned> owned(ServerPlayer player) {
        Set<UUID> before = ownedBefore(player);
        List<Owned> list = new ArrayList<>();
        for (PokemonStore<?> store : stores(player)) {
            for (Pokemon p : store) if (!before.contains(p.getUuid())) list.add(new Owned(player, store, p));
        }
        return list;
    }

    public static List<Pokemon> madeDuringGame(ServerPlayer player) {
        return owned(player).stream().map(Owned::pokemon).toList();
    }

    public static boolean isBurned(Species species) {
        return BURNED.contains(species.getResourceIdentifier());
    }

    /** Pokémon protégé par ce joueur, ou null si son cadenas est encore libre. */
    public static UUID locked(ServerPlayer player) {
        return LOCKS.get(player.getUUID());
    }

    /** Pose le cadenas ; false s'il est déjà posé ou coupé dans les réglages. */
    public static boolean lock(ServerPlayer player, Pokemon pokemon) {
        AlchemyConfig.GameSettings cfg = AlchemyConfig.get().game;
        return cfg.cancelDuplicates && cfg.padlock && LOCKS.putIfAbsent(player.getUUID(), pokemon.getUuid()) == null;
    }

    /**
     * Cherche les espèces en double et les annule.
     *
     * @param last dernier contrôle, avant le combat final : on n'attend plus la fin des combats en cours
     */
    public static void check(MinecraftServer server, boolean last) {
        if (!AlchemyConfig.get().game.cancelDuplicates) return;
        Map<ResourceLocation, List<Owned>> bySpecies = new LinkedHashMap<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isSpectator()) continue;
            for (Owned o : owned(player)) {
                bySpecies.computeIfAbsent(o.pokemon.getSpecies().getResourceIdentifier(), k -> new ArrayList<>()).add(o);
            }
        }
        bySpecies.forEach((species, all) -> {
            long holders = all.stream().map(o -> o.player.getUUID()).distinct().count();
            if (holders < 2 && !BURNED.contains(species)) return;
            // Un Pokémon en plein combat ne peut pas être retiré : toute l'espèce attend la fin du combat.
            if (!last && all.stream().anyMatch(o -> BattleRegistry.INSTANCE.getBattleByParticipatingPlayer(o.player) != null)) return;
            cancel(server, species, all);
        });
    }

    private static void cancel(MinecraftServer server, ResourceLocation species, List<Owned> all) {
        List<ServerPlayer> losers = new ArrayList<>(), keepers = new ArrayList<>();
        for (Owned o : all) {
            if (o.pokemon.getUuid().equals(LOCKS.get(o.player.getUUID()))) {
                keepers.add(o.player);
                continue;
            }
            if (o.pokemon.getEntity() != null) o.pokemon.recall();
            ItemStack item = o.pokemon.removeHeldItem();
            if (!item.isEmpty()) o.player.getInventory().placeItemBackInInventory(item);
            o.store.remove(o.pokemon);
            if (!losers.contains(o.player)) losers.add(o.player);
        }
        BURNED.add(species);
        if (losers.isEmpty()) return;
        String name = FrenchNames.of(all.getFirst().pokemon.getSpecies().getName());
        server.getPlayerList().broadcastSystemMessage(Component.translatable("cancel.cobblemonalchemy.lost", name, names(losers))
                .withStyle(ChatFormatting.RED), false);
        if (!keepers.isEmpty()) {
            server.getPlayerList().broadcastSystemMessage(Component.translatable("cancel.cobblemonalchemy.kept", names(keepers))
                    .withStyle(ChatFormatting.YELLOW), false);
        }
        CancelPayload payload = new CancelPayload(species.toString(), losers.stream().map(p -> p.getGameProfile().getName()).toList());
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (ServerPlayNetworking.canSend(p, CancelPayload.TYPE)) ServerPlayNetworking.send(p, payload);
        }
        for (ServerPlayer p : losers) Workshop.refresh(p);
    }

    private static String names(List<ServerPlayer> players) {
        return String.join(", ", players.stream().map(p -> p.getGameProfile().getName()).toList());
    }
}
