package io.github.yanney.cobblemonalchemy.game;

import io.github.yanney.cobblemonalchemy.config.AlchemyConfig;
import io.github.yanney.cobblemonalchemy.network.OpenSetupPayload;
import io.github.yanney.cobblemonalchemy.network.SetupOption;
import io.github.yanney.cobblemonalchemy.network.StartGamePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

import static io.github.yanney.cobblemonalchemy.network.SetupOption.BOOL;
import static io.github.yanney.cobblemonalchemy.network.SetupOption.MINUTES;
import static io.github.yanney.cobblemonalchemy.network.SetupOption.NUMBER;
import static io.github.yanney.cobblemonalchemy.network.SetupOption.ONE_IN;
import static io.github.yanney.cobblemonalchemy.network.SetupOption.SECONDS;

/** Menu de début de partie : les réglages modifiables au clic, lus et écrits dans la config. */
public final class GameSetup {
    private GameSetup() {}

    private static int b(boolean v) {
        return v ? 1 : 0;
    }

    public static List<SetupOption> options() {
        AlchemyConfig c = AlchemyConfig.get();
        AlchemyConfig.GameSettings g = c.game;
        AlchemyConfig.WorkshopSettings w = c.workshop;
        List<SetupOption> o = new ArrayList<>();
        // Partie
        o.add(new SetupOption("duration", "game", "minecraft:clock", MINUTES, g.defaultMinutes, g.minMinutes, g.maxMinutes, 5));
        o.add(new SetupOption("offer_starter", "game", "cobblemon:poke_ball", BOOL, b(g.offerStarter), 0, 1, 1));
        o.add(new SetupOption("kit", "game", "minecraft:bread", BOOL, b(g.giveKit), 0, 1, 1));
        o.add(new SetupOption("start_levels", "game", "minecraft:experience_bottle", NUMBER, g.startLevels, 0, 100, 1));
        o.add(new SetupOption("end_stats", "game", "minecraft:writable_book", BOOL, b(g.endOfGameStats), 0, 1, 1));
        o.add(new SetupOption("cancel", "game", "minecraft:barrier", BOOL, b(g.cancelDuplicates), 0, 1, 1));
        o.add(new SetupOption("padlock", "game", "minecraft:tripwire_hook", BOOL, b(g.padlock), 0, 1, 1));
        o.add(new SetupOption("hints", "game", "minecraft:spyglass", MINUTES, g.hintMinutes, 0, 60, 5));
        // Atelier
        o.add(new SetupOption("cost_common", "workshop", "cobblemon:poke_ball", NUMBER, w.costCommon, 0, 100, 1));
        o.add(new SetupOption("cost_rare", "workshop", "cobblemon:great_ball", NUMBER, w.costRare, 0, 100, 1));
        o.add(new SetupOption("cost_legendary", "workshop", "cobblemon:master_ball", NUMBER, w.costLegendary, 0, 100, 1));
        o.add(new SetupOption("claim", "workshop", "minecraft:lead", SECONDS, w.claimSeconds, 0, 600, 10));
        o.add(new SetupOption("min_level", "workshop", "minecraft:experience_bottle", NUMBER, w.minLevel, 1, 100, 1));
        o.add(new SetupOption("max_level", "workshop", "minecraft:experience_bottle", NUMBER, w.maxLevel, 1, 100, 1));
        o.add(new SetupOption("shiny_one_in", "workshop", "minecraft:glowstone_dust", ONE_IN, w.shinyOneIn, 2, 4096, 2));
        // Arène
        o.add(new SetupOption("arena_level", "arena", "minecraft:experience_bottle", NUMBER, g.arenaLevel, 1, 100, 5));
        o.add(new SetupOption("heal", "arena", "minecraft:glistering_melon_slice", BOOL, b(g.healInArena), 0, 1, 1));
        o.add(new SetupOption("choice", "arena", "cobblemon:pc", SECONDS, g.choiceSeconds, 0, 300, 10));
        o.add(new SetupOption("countdown", "arena", "minecraft:note_block", SECONDS, g.arenaCountdownSeconds, 0, 60, 5));
        o.add(new SetupOption("arena_structure", "arena", "minecraft:bricks", BOOL, b(g.useArenaStructure), 0, 1, 1));
        o.add(new SetupOption("auto_battle", "arena", "cobblemon:poke_ball", BOOL, b(g.autoBattle), 0, 1, 1));
        o.add(new SetupOption("arena_lights", "arena", "minecraft:glowstone", BOOL, b(g.arenaLights), 0, 1, 1));
        return o;
    }

    /** Applique une valeur venue du menu (bornée par la définition du réglage). */
    private static void apply(List<SetupOption> defs, String key, int value) {
        SetupOption def = null;
        for (SetupOption o : defs) if (o.key().equals(key)) def = o;
        if (def == null) return;
        int v = Math.max(def.min(), Math.min(def.max(), value));
        boolean on = v != 0;
        AlchemyConfig c = AlchemyConfig.get();
        AlchemyConfig.GameSettings g = c.game;
        AlchemyConfig.WorkshopSettings w = c.workshop;
        switch (key) {
            case "duration" -> g.defaultMinutes = v;
            case "offer_starter" -> g.offerStarter = on;
            case "kit" -> g.giveKit = on;
            case "end_stats" -> g.endOfGameStats = on;
            case "cancel" -> g.cancelDuplicates = on;
            case "padlock" -> g.padlock = on;
            case "hints" -> g.hintMinutes = v;
            case "start_levels" -> g.startLevels = v;
            case "cost_common" -> w.costCommon = v;
            case "cost_rare" -> w.costRare = v;
            case "cost_legendary" -> w.costLegendary = v;
            case "claim" -> w.claimSeconds = v;
            case "min_level" -> w.minLevel = v;
            case "max_level" -> w.maxLevel = v;
            case "shiny_one_in" -> w.shinyOneIn = v;
            case "arena_level" -> g.arenaLevel = v;
            case "heal" -> g.healInArena = on;
            case "choice" -> g.choiceSeconds = v;
            case "countdown" -> g.arenaCountdownSeconds = v;
            case "arena_structure" -> g.useArenaStructure = on;
            case "arena_lights" -> g.arenaLights = on;
            case "auto_battle" -> g.autoBattle = on;
            default -> {}
        }
    }

    public static void open(ServerPlayer player) {
        if (player.containerMenu != player.inventoryMenu) player.closeContainer();
        MinecraftServer server = player.getServer();
        List<String> names = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) names.add(p.getGameProfile().getName());
        ServerPlayNetworking.send(player, new OpenSetupPayload(options(), names, GameManager.isRunning(),
                (int) GameManager.secondsLeft()));
    }

    /** Réception du menu : enregistre les réglages puis lance ou arrête la partie. Réservé aux opérateurs. */
    public static void receive(ServerPlayer player, StartGamePayload payload) {
        if (!player.hasPermissions(2)) return;
        List<SetupOption> defs = options();
        int n = Math.min(payload.keys().size(), payload.values().size());
        for (int i = 0; i < n; i++) apply(defs, payload.keys().get(i), payload.values().get(i));
        AlchemyConfig.applyAndSave();
        MinecraftServer server = player.getServer();
        switch (payload.action()) {
            case StartGamePayload.START -> GameManager.start(server, AlchemyConfig.get().game.defaultMinutes);
            case StartGamePayload.STOP -> GameManager.stop(server, true);
            default -> {}
        }
    }
}
