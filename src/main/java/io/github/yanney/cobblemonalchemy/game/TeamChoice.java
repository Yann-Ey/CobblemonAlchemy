package io.github.yanney.cobblemonalchemy.game;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.storage.party.PlayerPartyStore;
import com.cobblemon.mod.common.api.storage.pc.PCStore;
import com.cobblemon.mod.common.pokemon.Pokemon;
import io.github.yanney.cobblemonalchemy.CobblemonAlchemy;
import io.github.yanney.cobblemonalchemy.alchemy.CreatedPokemon;
import io.github.yanney.cobblemonalchemy.alchemy.FrenchNames;
import io.github.yanney.cobblemonalchemy.config.AlchemyConfig;
import io.github.yanney.cobblemonalchemy.network.ChoiceActionPayload;
import io.github.yanney.cobblemonalchemy.network.ChoicePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Avant le combat final : chaque joueur qui a plus de six Pokémon choisit les siens, dans l'ordre d'entrée au combat.
 * Le combat commence quand tout le monde a validé, ou à la fin du temps ; l'équipe est alors complétée d'office.
 */
public final class TeamChoice {
    /** L'enseigne « Arène » se lit avant que l'écran de choix ne la couvre. */
    private static final int DELAY_TICKS = 60;

    private static final class Pick {
        final List<Pokemon> from;
        List<UUID> team = List.of();
        boolean ready;

        Pick(List<Pokemon> from) {
            this.from = from;
        }
    }

    private static final Map<UUID, Pick> PICKS = new HashMap<>();
    private static int delay, ticksLeft;

    private TeamChoice() {}

    static boolean open() {
        return !PICKS.isEmpty();
    }

    public static void reset() {
        PICKS.clear();
    }

    /**
     * Les Pokémon entre lesquels chaque joueur pourra choisir : son équipe, puis ceux de la partie restés au PC.
     * À appeler avant la fin de la partie, qui oublie lesquels ont été obtenus pendant.
     */
    static Map<UUID, List<Pokemon>> candidates(MinecraftServer server) {
        Map<UUID, List<Pokemon>> all = new HashMap<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isSpectator()) continue;
            Set<Pokemon> list = new LinkedHashSet<>();
            for (Pokemon pokemon : Cobblemon.INSTANCE.getStorage().getParty(p)) list.add(pokemon);
            list.addAll(Cancellation.madeDuringGame(p));
            all.put(p.getUUID(), new ArrayList<>(list));
        }
        return all;
    }

    /** Appelé après la téléportation ; passe directement au combat si personne n'a plus de six Pokémon. */
    static void begin(MinecraftServer server, Map<UUID, List<Pokemon>> candidates) {
        reset();
        int seconds = AlchemyConfig.get().game.choiceSeconds;
        candidates.forEach((id, list) -> {
            if (seconds > 0 && list.size() > ChoicePayload.TEAM) PICKS.put(id, new Pick(list));
        });
        if (PICKS.isEmpty()) {
            ArenaBattles.begin(server);
            return;
        }
        delay = DELAY_TICKS;
        ticksLeft = seconds * 20;
    }

    public static void tick(MinecraftServer server) {
        if (PICKS.isEmpty()) return;
        if (delay > 0) {
            delay--;
            return;
        }
        // Un joueur parti ne fait pas attendre les autres.
        boolean everyoneReady = PICKS.entrySet().stream()
                .allMatch(e -> e.getValue().ready || server.getPlayerList().getPlayer(e.getKey()) == null);
        if (ticksLeft <= 0 || everyoneReady) {
            finish(server);
            return;
        }
        if (ticksLeft % 20 == 0) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) send(p);
        }
        ticksLeft--;
    }

    private static void send(ServerPlayer p) {
        Pick pick = PICKS.get(p.getUUID());
        int seconds = (ticksLeft + 19) / 20;
        if (pick == null || !ServerPlayNetworking.canSend(p, ChoicePayload.TYPE)) {
            p.displayClientMessage(Component.translatable("choice.cobblemonalchemy.others", seconds).withStyle(ChatFormatting.YELLOW), true);
            return;
        }
        List<ChoicePayload.Mon> mons = pick.from.stream().map(pk -> new ChoicePayload.Mon(pk.getUuid(),
                pk.getSpecies().getResourceIdentifier().toString(), FrenchNames.of(pk.getSpecies().getName()),
                List.copyOf(pk.getAspects()), CreatedPokemon.rarity(pk.getSpecies()))).toList();
        ServerPlayNetworking.send(p, new ChoicePayload(seconds, pick.ready, mons));
    }

    /** Choix envoyé par un joueur : gardé même sans validation, pour la fin du temps. */
    public static void receive(ServerPlayer player, ChoiceActionPayload payload) {
        Pick pick = PICKS.get(player.getUUID());
        if (pick == null || pick.ready) return;
        Set<UUID> known = new LinkedHashSet<>(payload.team());
        known.retainAll(pick.from.stream().map(Pokemon::getUuid).toList());
        pick.team = List.copyOf(known);
        pick.ready = payload.ready() && pick.team.size() == ChoicePayload.TEAM;
        if (pick.ready) send(player);
    }

    private static void finish(MinecraftServer server) {
        Map<UUID, Pick> picks = Map.copyOf(PICKS);
        reset();
        picks.forEach((id, pick) -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) return;
            try {
                apply(p, pick);
            } catch (Exception e) {
                CobblemonAlchemy.LOGGER.error("Équipe finale de {}", p.getGameProfile().getName(), e);
            }
            if (ServerPlayNetworking.canSend(p, ChoicePayload.TYPE)) ServerPlayNetworking.send(p, ChoicePayload.closed());
        });
        ArenaBattles.begin(server);
    }

    /** Met les Pokémon choisis dans l'équipe, dans l'ordre, et range les autres au PC. */
    private static void apply(ServerPlayer player, Pick pick) {
        PlayerPartyStore party = Cobblemon.INSTANCE.getStorage().getParty(player);
        PCStore pc = Cobblemon.INSTANCE.getStorage().getPC(player);
        // Relu dans l'équipe et le PC : un Pokémon relâché entre-temps ne revient pas.
        Map<UUID, Pokemon> owned = new HashMap<>();
        for (Pokemon p : party) owned.put(p.getUuid(), p);
        for (Pokemon p : pc) owned.put(p.getUuid(), p);
        Set<Pokemon> team = new LinkedHashSet<>();
        for (UUID id : pick.team) if (owned.containsKey(id)) team.add(owned.get(id));
        for (Pokemon p : pick.from) {
            if (team.size() < ChoicePayload.TEAM && owned.containsKey(p.getUuid())) team.add(owned.get(p.getUuid()));
        }
        List<Pokemon> before = new ArrayList<>();
        for (Pokemon p : party) before.add(p);
        for (Pokemon p : before) {
            if (p.getEntity() != null) p.recall();
            party.remove(p);
        }
        // Le PC se vide d'abord des choisis : il a toujours la place pour ceux qui sortent de l'équipe.
        for (Pokemon p : team) {
            if (!before.contains(p)) pc.remove(p);
            party.add(p);
        }
        for (Pokemon p : before) if (!team.contains(p)) pc.add(p);
    }
}
