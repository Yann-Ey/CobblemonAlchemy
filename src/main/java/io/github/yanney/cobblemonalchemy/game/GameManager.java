package io.github.yanney.cobblemonalchemy.game;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.storage.party.PlayerPartyStore;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.google.gson.JsonObject;
import io.github.yanney.cobblemonalchemy.CobblemonAlchemy;
import io.github.yanney.cobblemonalchemy.config.AlchemyConfig;
import io.github.yanney.cobblemonalchemy.alchemy.Workshop;
import io.github.yanney.cobblemonalchemy.network.HudPayload;
import io.github.yanney.cobblemonalchemy.network.NoticePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Une partie : kit, atelier, chrono en barre de boss, puis téléportation dans
 * l'arène (stade du mod gambling) avec tous les Pokémon au même niveau et combat final.
 */
public final class GameManager {
    private static boolean running;
    private static long ticksLeft;
    private static boolean arenaPrepared;
    /** Hasard de la partie : graine tirée au lancement (fixable avec /alchemy debug seed pour rejouer). */
    private static Random random = new Random();
    private static Long forcedSeed;
    /** Le collage progressif du stade commence au plus tard 60 s avant la fin. */
    private static final int ARENA_LEAD_SECONDS = 90;
    /** Un plantage fait perdre au plus 10 s de partie. */
    private static final int SAVE_EVERY_TICKS = 200;

    private GameManager() {}

    public static boolean isRunning() {
        return running;
    }

    public static long secondsLeft() {
        return ticksLeft / 20;
    }

    public static Random random() {
        return random;
    }

    /** La prochaine partie utilisera cette graine (tirages identiques). */
    public static void forceSeed(Long seed) {
        forcedSeed = seed;
    }

    public static void start(MinecraftServer server, int minutes) {
        AlchemyConfig.GameSettings cfg = AlchemyConfig.get().game;
        minutes = Math.max(cfg.minMinutes, Math.min(cfg.maxMinutes, minutes));
        stop(server, false);
        long seed = forcedSeed != null ? forcedSeed : new Random().nextLong();
        random = new Random(seed);
        Workshop.reset();
        running = true;
        ticksLeft = minutes * 60L * 20L;
        GameStats.reset();
        Cancellation.begin(server);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (cfg.giveKit) giveKit(p, cfg);
            p.giveExperienceLevels(cfg.startLevels);
            Component sub = Component.translatable("game.cobblemonalchemy.start.subtitle", minutes);
            Show.sign(p, Component.translatable("game.cobblemonalchemy.start.title").withStyle(ChatFormatting.LIGHT_PURPLE), sub);
            p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1f, 1f);
            p.sendSystemMessage(Component.translatable("game.cobblemonalchemy.start.keys", key("workshop"), key("scan"), key("hud"))
                    .withStyle(ChatFormatting.GRAY));
            if (cfg.offerStarter) offerStarter(p);
            else StarterPrompt.hide(p);
        }
        CobblemonAlchemy.LOGGER.info("Partie lancée pour {} min (graine {})", minutes, seed);
        warnIfArenaMissing(server);
        SavedGame.remember(server);
        save(server);
        SavedGame.saveWorld(server);
    }

    /** Le stade est activé mais son fichier est introuvable : on prévient l'hôte tout de suite. */
    public static void warnIfArenaMissing(MinecraftServer server) {
        if (!ArenaStructure.missing(server)) return;
        String config = ArenaStructure.file().getParent().toAbsolutePath().normalize().toString();
        String world = ArenaStructure.worldFile(server).getParent().toAbsolutePath().normalize().toString();
        CobblemonAlchemy.LOGGER.warn("Stade introuvable : ni {} ni {}", ArenaStructure.file(), ArenaStructure.worldFile(server));
        Component msg = Component.translatable("game.cobblemonalchemy.arena.missing", config, world).withStyle(ChatFormatting.RED);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (server.getPlayerList().isOp(p.getGameProfile()) || server.isSingleplayerOwner(p.getGameProfile())) {
                p.sendSystemMessage(msg);
            }
        }
    }

    /** Fin voulue de la partie : elle ne reviendra pas au prochain lancement du monde. */
    public static void stop(MinecraftServer server, boolean announce) {
        reset(server, announce);
        SavedGame.delete(server);
    }

    /** Le monde se ferme : la partie en cours est gardée pour le prochain lancement. */
    public static void shutdown(MinecraftServer server) {
        if (running && !SavedGame.paused()) save(server);
        reset(server, false);
    }

    private static void save(MinecraftServer server) {
        JsonObject state = new JsonObject();
        state.addProperty("ticksLeft", ticksLeft);
        state.add("workshop", Workshop.save());
        state.add("cancellation", Cancellation.save());
        state.add("hints", Hints.save());
        state.add("steal", StealJoker.save());
        state.add("starter", StarterPrompt.save());
        state.add("stats", GameStats.save());
        SavedGame.write(server, state);
    }

    /** Au lancement du monde : retrouve la partie coupée, en pause jusqu'au retour des joueurs. */
    public static void restore(MinecraftServer server) {
        reset(server, false);
        JsonObject state = SavedGame.read(server);
        if (state == null) return;
        ticksLeft = state.get("ticksLeft").getAsLong();
        random = new Random();
        Workshop.load(state.get("workshop"));
        Cancellation.load(state.getAsJsonObject("cancellation"));
        Hints.load(state.get("hints"));
        StealJoker.load(state.get("steal"));
        StarterPrompt.load(state.get("starter"));
        GameStats.load(state.get("stats"));
        running = true;
        CobblemonAlchemy.LOGGER.info("Partie en cours retrouvée : {} s restantes, en attente des joueurs", secondsLeft());
    }

    /** Repart sans attendre les absents ; false si aucune partie n'est en pause. */
    public static boolean resume(MinecraftServer server) {
        return running && SavedGame.unpause(server);
    }

    private static void reset(MinecraftServer server, boolean announce) {
        SavedGame.clear();
        if (running) sendHud(server, HudPayload.stopped());
        ArenaBattles.reset();
        TeamChoice.reset();
        Cancellation.reset();
        Hints.reset();
        StealJoker.reset(server);
        StarterPrompt.restore(server);
        arenaPrepared = false;
        ArenaStructure.cancelLoading();
        if (running && announce) {
            server.getPlayerList().broadcastSystemMessage(Component.translatable("game.cobblemonalchemy.stopped"), false);
            GameStats.announce(server);
        }
        running = false;
    }

    /** Tableau de partie (petit HUD) : envoyé à tous une fois par seconde. */
    private static void tickHud(MinecraftServer server) {
        if (server.getTickCount() % 20 != 0) return;
        sendHud(server, new HudPayload(true, (int) Math.max(0, ticksLeft / 20), GameStats.rows(server)));
    }

    private static void sendHud(MinecraftServer server, HudPayload payload) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (ServerPlayNetworking.canSend(p, HudPayload.TYPE)) ServerPlayNetworking.send(p, payload);
        }
    }

    public static void tick(MinecraftServer server) {
        if (!running) return;
        tickHud(server);
        if (SavedGame.paused()) {
            if (SavedGame.everyoneBack(server)) resume(server);
            return;
        }
        if (server.getTickCount() % SAVE_EVERY_TICKS == 0) save(server);
        ticksLeft--;
        StealJoker.tick(server);
        if (ticksLeft % 20 == 0) {
            Cancellation.check(server, false);
            Hints.tick(server, ticksLeft / 20);
            long s = ticksLeft / 20;
            if (s == 600 || s == 300 || s == 60) {
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    Component warning = Component.translatable("game.cobblemonalchemy.warning", s / 60);
                    Show.notice(p, NoticePayload.STAR, null, warning, warning.copy().withStyle(ChatFormatting.YELLOW));
                    p.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.MASTER, 1f, 1f);
                }
            }
            int countdown = countdownSeconds();
            if (!arenaPrepared && s <= Math.max(countdown, ARENA_LEAD_SECONDS)) {
                arenaPrepared = ArenaStructure.startWhenLoaded(server);
            }
            if (s > 0 && s <= countdown) {
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    Show.count(p, (int) s, Component.translatable("game.cobblemonalchemy.arena.countdown", s).withStyle(ChatFormatting.GOLD));
                    p.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.MASTER, 1f,
                            0.5f + Math.min(10, s) * 0.1f);
                }
            }
        }
        if (ticksLeft <= 0) endPhase(server);
    }

    /** Touche telle que le joueur l'a réglée. */
    private static Component key(String name) {
        return Component.keybind("key.cobblemonalchemy." + name).withStyle(ChatFormatting.YELLOW);
    }

    private static int countdownSeconds() {
        return Math.max(0, AlchemyConfig.get().game.arenaCountdownSeconds);
    }

    /** /alchemy arena : saute au décompte avant l'arène. */
    public static void arenaCountdown(MinecraftServer server) {
        int countdown = countdownSeconds();
        if (countdown <= 0) {
            endPhase(server);
            return;
        }
        long ticks = countdown * 20L + 1;
        warnIfArenaMissing(server);
        if (running) {
            ticksLeft = Math.min(ticksLeft, ticks);
            return;
        }
        stop(server, false);
        running = true;
        ticksLeft = ticks;
        Cancellation.begin(server);
        SavedGame.remember(server);
    }

    /** Un joueur mort à l'appel du combat réapparaît d'abord : sinon l'écran de combat recouvre l'écran de mort. */
    static void reviveAll(MinecraftServer server) {
        for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) {
            if (p.isDeadOrDying()) {
                p.connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
            }
        }
    }

    /** Fin du temps : arène, niveau commun, choix des équipes, combat final. */
    public static void endPhase(MinecraftServer server) {
        reviveAll(server);
        if (running) Cancellation.check(server, true);
        GameStats.announce(server);
        Map<UUID, List<Pokemon>> candidates = TeamChoice.candidates(server);
        boolean prepared = arenaPrepared;
        stop(server, false);
        AlchemyConfig.GameSettings cfg = AlchemyConfig.get().game;
        if (prepared) ArenaStructure.finishNow();
        else prepared = ArenaStructure.prepare(server);
        ServerLevel arena = null;
        double ax = cfg.arenaX, ay = cfg.arenaY, az = cfg.arenaZ;
        if (prepared && ArenaStructure.preparedLevel() != null) {
            arena = ArenaStructure.preparedLevel();
            ax = ArenaStructure.preparedSpawn().x;
            ay = ArenaStructure.preparedSpawn().y;
            az = ArenaStructure.preparedSpawn().z;
        } else if (cfg.arenaSet) {
            ResourceLocation dim = ResourceLocation.tryParse(cfg.arenaDimension);
            if (dim != null) arena = server.getLevel(ResourceKey.create(Registries.DIMENSION, dim));
        }
        ArenaStructure.reset();
        // Sans stade, le combat se fait quand même, à la surface, au point d'apparition du monde.
        boolean outside = arena == null;
        if (outside) {
            arena = server.overworld();
            ax = arena.getSharedSpawnPos().getX() + 0.5;
            az = arena.getSharedSpawnPos().getZ() + 0.5;
            server.getPlayerList().broadcastSystemMessage(
                    Component.translatable("game.cobblemonalchemy.arena.not_set").withStyle(ChatFormatting.GRAY), false);
        }
        int i = 0;
        var players = server.getPlayerList().getPlayers();
        int count = players.size();
        for (ServerPlayer p : players) {
            try {
                setPartyLevel(p, cfg.arenaLevel, cfg.healInArena);
            } catch (Exception e) {
                CobblemonAlchemy.LOGGER.error("Niveau d'arène de l'équipe de {}", p.getName().getString(), e);
            }
            // En cercle de 5 blocs autour du point de l'arène, tournés vers le centre (face à face à 2).
            double angle = count <= 1 ? 0 : (Math.PI * 2 * i / count);
            double x = ax + Math.cos(angle) * (count <= 1 ? 0 : 5);
            double z = az + Math.sin(angle) * (count <= 1 ? 0 : 5);
            float yaw = count <= 1 ? p.getYRot() : (float) Math.toDegrees(Math.atan2(-(ax - x), az - z));
            double y = outside ? surface(arena, x, z) : ay;
            p.teleportTo(arena, x, y, z, yaw, 0f);
            p.setYHeadRot(yaw);
            p.fallDistance = 0;
            Show.sign(p, Component.translatable("game.cobblemonalchemy.arena.title").withStyle(ChatFormatting.RED),
                    Component.translatable("game.cobblemonalchemy.arena.subtitle", cfg.arenaLevel));
            p.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.MASTER, 1f, 1f);
            i++;
        }
        TeamChoice.begin(server, candidates);
    }

    private static int surface(ServerLevel level, double x, double z) {
        BlockPos pos = BlockPos.containing(x, 0, z);
        level.getChunk(pos); // chargé avant de lire sa hauteur
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ());
    }

    public static void setPartyLevel(ServerPlayer player, int level, boolean heal) {
        PlayerPartyStore party = Cobblemon.INSTANCE.getStorage().getParty(player);
        for (int slot = 0; slot < 6; slot++) {
            Pokemon pk = party.get(slot);
            if (pk == null) continue;
            pk.setLevel(level);
            if (heal) pk.heal();
        }
        for (Pokemon pk : Cobblemon.INSTANCE.getStorage().getPC(player)) {
            if (pk == null) continue;
            pk.setLevel(level);
            if (heal) pk.heal();
        }
    }

    private static void giveKit(ServerPlayer player, AlchemyConfig.GameSettings cfg) {
        for (Map.Entry<String, Integer> e : cfg.starterKit.entrySet()) {
            ResourceLocation id = ResourceLocation.tryParse(e.getKey());
            if (id == null) continue;
            BuiltInRegistries.ITEM.getOptional(id).ifPresent(item ->
                    player.getInventory().placeItemBackInInventory(new ItemStack(item, e.getValue())));
        }
    }

    private static void offerStarter(ServerPlayer player) {
        try {
            PlayerPartyStore party = Cobblemon.INSTANCE.getStorage().getParty(player);
            boolean empty = true;
            for (int slot = 0; slot < 6; slot++) if (party.get(slot) != null) empty = false;
            if (empty) Cobblemon.INSTANCE.getStarterHandler().requestStarterChoice(player);
        } catch (Exception e) {
            CobblemonAlchemy.LOGGER.warn("Impossible d'ouvrir le choix du starter", e);
        }
    }

    /** Titre de Minecraft, pour un client sans le mod (sinon voir {@link Show}). */
    static void title(ServerPlayer p, Component title, Component subtitle) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 50, 15));
        p.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
        p.connection.send(new ClientboundSetTitleTextPacket(title));
    }
}
