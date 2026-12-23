package io.github.yanney.cobblemonalchemy.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.github.yanney.cobblemonalchemy.CobblemonAlchemy;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Réglages du mod, lus depuis config/cobblemonalchemy.json (créé au premier lancement).
 * Tout l'équilibrage vit ici : aucun nombre magique dans le code de jeu.
 */
public class AlchemyConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static AlchemyConfig instance = new AlchemyConfig();

    public GameSettings game = new GameSettings();
    public WorkshopSettings workshop = new WorkshopSettings();

    /** Partie : durée, kit, arène. */
    public static class GameSettings {
        public int defaultMinutes = 60;
        public int minMinutes = 10;
        public int maxMinutes = 120;
        /** Starter Cobblemon au lancement : coupé, toute l'équipe se fabrique dans l'atelier. */
        public boolean offerStarter = false;
        public boolean giveKit = true;
        public Map<String, Integer> starterKit = new LinkedHashMap<>(Map.of(
                "cobblemon:poke_ball", 20,
                "minecraft:bread", 16,
                "minecraft:wooden_pickaxe", 1));
        /** Niveaux d'expérience donnés au lancement, pour fabriquer les premiers Pokémon. */
        public int startLevels = 5;
        public boolean endOfGameStats = true;
        /** Une espèce que deux joueurs possèdent disparaît des deux équipes. */
        public boolean cancelDuplicates = true;
        /** Chaque joueur peut protéger un seul Pokémon de l'annulation. */
        public boolean padlock = true;
        /** Un joker de vol par joueur ; sans lui, un Pokémon fabriqué n'est capturable que par son créateur. */
        public boolean stealJoker = true;
        /** Secondes pendant lesquelles personne ne peut capturer le Pokémon disputé, puis durée du duel. */
        public int stealWaitSeconds = 6;
        public int stealSeconds = 60;
        /** Minutes entre deux indices sur l'équipe adverse ; 0 : aucun. */
        public int hintMinutes = 10;

        // Arène (reprise du mod gambling : même stade, recollé dans le ciel au-dessus de 0,0)
        public int arenaLevel = 50;
        public boolean healInArena = true;
        public int arenaCountdownSeconds = 10;
        /** Temps pour choisir ses six Pokémon avant le combat final ; 0 : l'équipe du moment se bat. */
        public int choiceSeconds = 60;
        public boolean useArenaStructure = true;
        /** Nom du fichier .nbt (sans extension) dans config/cobblemonalchemy/arenas/ (ou celui du mod gambling). */
        public String arenaStructure = "arena";
        public int arenaStructureX = 0;
        public int arenaStructureY = -1;
        public int arenaStructureZ = 0;
        public String arenaDimension = "minecraft:overworld";
        public boolean arenaLights = true;
        public boolean autoBattle = true;
        /** Point d'arène manuel (/alchemy setarena), utilisé si aucun stade n'est disponible. */
        public boolean arenaSet = false;
        public double arenaX, arenaY, arenaZ;
    }

    /** L'atelier : Pokémon fabriqués, coût, capture. */
    public static class WorkshopSettings {
        /** Niveau des Pokémon qui sortent de l'atelier. */
        public int minLevel = 5;
        public int maxLevel = 15;
        /** Coût en niveaux d'expérience selon la rareté. */
        public int costCommon = 1;
        public int costRare = 3;
        public int costLegendary = 8;
        /** Total des statistiques de base à partir duquel un Pokémon est « rare ». */
        public int rareStatTotal = 480;
        /** Chance (en %) que chaque Ball du créateur réussisse, au moins : il a déjà payé son Pokémon en niveaux. */
        public int makerCatchCommon = 100;
        public int makerCatchRare = 75;
        public int makerCatchLegendary = 30;
        public int shinyOneIn = 256;
    }

    private void sanitize() {
        if (game == null) game = new GameSettings();
        if (workshop == null) workshop = new WorkshopSettings();
        game.minMinutes = Math.max(1, game.minMinutes);
        game.maxMinutes = Math.max(game.minMinutes, game.maxMinutes);
        game.defaultMinutes = Math.max(game.minMinutes, Math.min(game.maxMinutes, game.defaultMinutes));
        game.arenaLevel = clamp(game.arenaLevel, 1, 100);
        game.choiceSeconds = clamp(game.choiceSeconds, 0, 300);
        game.hintMinutes = clamp(game.hintMinutes, 0, 60);
        game.stealWaitSeconds = clamp(game.stealWaitSeconds, 0, 30);
        game.stealSeconds = clamp(game.stealSeconds, 10, 300);
        game.startLevels = clamp(game.startLevels, 0, 100);
        workshop.minLevel = clamp(workshop.minLevel, 1, 100);
        workshop.maxLevel = clamp(workshop.maxLevel, workshop.minLevel, 100);
        workshop.costCommon = clamp(workshop.costCommon, 0, 100);
        workshop.costRare = clamp(workshop.costRare, 0, 100);
        workshop.costLegendary = clamp(workshop.costLegendary, 0, 100);
        workshop.makerCatchCommon = clamp(workshop.makerCatchCommon, 0, 100);
        workshop.makerCatchRare = clamp(workshop.makerCatchRare, 0, 100);
        workshop.makerCatchLegendary = clamp(workshop.makerCatchLegendary, 0, 100);
        workshop.shinyOneIn = Math.max(1, workshop.shinyOneIn);
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    public static AlchemyConfig get() {
        return instance;
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve(CobblemonAlchemy.MOD_ID + ".json");
    }

    public static void load() {
        Path p = path();
        try {
            if (Files.exists(p)) {
                try (Reader r = Files.newBufferedReader(p)) {
                    AlchemyConfig loaded = GSON.fromJson(r, AlchemyConfig.class);
                    if (loaded != null) instance = loaded;
                }
            }
            instance.sanitize();
            save();
        } catch (Exception e) {
            CobblemonAlchemy.LOGGER.error("Impossible de lire {}, valeurs par défaut utilisées", p, e);
            instance = new AlchemyConfig();
            instance.sanitize();
        }
    }

    /** Borne les valeurs puis enregistre (après un changement depuis le menu). */
    public static void applyAndSave() {
        instance.sanitize();
        save();
    }

    public static void save() {
        try {
            Files.createDirectories(path().getParent());
            try (Writer w = Files.newBufferedWriter(path())) {
                GSON.toJson(instance, w);
            }
        } catch (Exception e) {
            CobblemonAlchemy.LOGGER.error("Impossible d'écrire la config", e);
        }
    }
}
