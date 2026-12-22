package io.github.yanney.cobblemonalchemy.gametest;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.battles.model.actor.BattleActor;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.battles.BattleVictoryEvent;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.battles.ShowdownActionRequest;
import com.cobblemon.mod.common.battles.ai.RandomBattleAI;
import com.cobblemon.mod.common.pokemon.Pokemon;
import io.github.yanney.cobblemonalchemy.alchemy.CreatedPokemon;
import io.github.yanney.cobblemonalchemy.alchemy.RecipeBook;
import io.github.yanney.cobblemonalchemy.alchemy.Workshop;
import io.github.yanney.cobblemonalchemy.config.AlchemyConfig;
import io.github.yanney.cobblemonalchemy.game.Cancellation;
import io.github.yanney.cobblemonalchemy.game.GameManager;
import io.github.yanney.cobblemonalchemy.game.GameStats;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Une partie entière d'une minute avec deux joueurs simulés : départ, chrono, téléportation, niveau commun, combat final. */
public class FullGameTest implements FabricGameTest {
    private static final String[][] TEAMS = {{"magmar", "squirtle"}, {"bulbasaur", "abra"}};
    private static final List<BattleVictoryEvent> VICTORIES = new ArrayList<>();

    /** Le monde se ferme en pleine partie : au retour, tout est retrouvé, et le chrono attend les absents. */
    @GameTest(template = EMPTY_STRUCTURE, batch = "reprise", timeoutTicks = 600)
    public void gameSurvivesRestart(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ServerPlayer a = TestPlayers.join(helper, "Hote", 0), b = TestPlayers.join(helper, "Ami", 1);
        GameManager.start(server, 60);
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(Workshop.discover(a, "essai"), "nouvel élément");
            Pokemon fetiche = CreatedPokemon.species("magikarp").create(10);
            Cobblemon.INSTANCE.getStorage().getParty(a).add(fetiche);
            helper.assertTrue(Cancellation.lock(a, fetiche), "cadenas posé");
            GameStats.pokemonCreated(a);
            long left = GameManager.secondsLeft();
            GameManager.shutdown(server);
            helper.assertFalse(GameManager.isRunning(), "rien ne tourne une fois le monde fermé");
            server.getPlayerList().remove(b);
            GameManager.restore(server);
            helper.assertTrue(GameManager.isRunning() && GameManager.secondsLeft() == left, "chrono retrouvé : " + GameManager.secondsLeft());
            helper.assertFalse(Workshop.discover(a, "essai"), "élément retrouvé");
            helper.assertTrue(fetiche.getUuid().equals(Cancellation.locked(a)) && GameStats.created(a) == 1, "cadenas et compteur retrouvés");
            helper.assertTrue(Cancellation.madeDuringGame(a).contains(fetiche), "ce Pokémon compte toujours pour la partie");
            helper.runAfterDelay(60, () -> {
                helper.assertTrue(GameManager.secondsLeft() == left, "le chrono doit attendre le joueur absent");
                helper.assertTrue(GameManager.resume(server), "reprise sans attendre");
                helper.assertFalse(GameManager.resume(server), "déjà repartie");
                helper.runAfterDelay(60, () -> {
                    helper.assertTrue(GameManager.secondsLeft() < left, "le chrono doit repartir");
                    GameManager.stop(server, false);
                    GameManager.restore(server);
                    helper.assertFalse(GameManager.isRunning(), "une partie arrêtée ne revient pas");
                    server.getPlayerList().remove(a);
                    helper.succeed();
                });
            });
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "partie", timeoutTicks = 300000)
    public void fullGame(GameTestHelper helper) {
        CobblemonEvents.BATTLE_VICTORY.subscribe(Priority.LOWEST, (Consumer<BattleVictoryEvent>) VICTORIES::add);
        var server = helper.getLevel().getServer();
        AlchemyConfig.GameSettings cfg = AlchemyConfig.get().game;
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        Vec3 arena = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 1, 4)));
        cfg.arenaSet = true;
        cfg.arenaX = arena.x;
        cfg.arenaY = arena.y;
        cfg.arenaZ = arena.z;
        cfg.minMinutes = 1;
        List<ServerPlayer> players = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            ServerPlayer p = TestPlayers.join(helper, "Joueur" + (i + 1), i);
            for (String s : TEAMS[i]) Cobblemon.INSTANCE.getStorage().getParty(p).add(CreatedPokemon.species(s).create(10));
            Workshop.discover(p, "volcan");
            players.add(p);
        }
        // Un caméraman en mode spectateur ne doit pas être tiré au sort pour le combat.
        ServerPlayer camera = TestPlayers.join(helper, "Camera", 0);
        camera.setGameMode(GameType.SPECTATOR);
        GameManager.start(server, 1);
        for (ServerPlayer p : players) {
            helper.assertTrue(Workshop.found(p).equals(RecipeBook.get().startingElements()), "une partie repart des cinq éléments");
            helper.assertTrue(p.experienceLevel == cfg.startLevels, "niveaux de départ");
        }
        helper.onEachTick(() -> {
            for (ServerPlayer p : players) {
                // Un vrai client confirme ses téléportations : sans ça, les chunks autour du joueur ne tournent pas.
                p.serverLevel().getChunkSource().move(p);
                playRandomly(p);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(VICTORIES.size() == 1, "combats gagnés : " + VICTORIES.size());
            helper.assertFalse(GameManager.isRunning(), "la partie doit être finie");
            for (ServerPlayer p : players) {
                helper.assertTrue(p.position().distanceTo(arena) < 8, p.getScoreboardName() + " n'est pas dans l'arène");
                for (Pokemon pk : Cobblemon.INSTANCE.getStorage().getParty(p)) {
                    helper.assertTrue(pk.getLevel() == cfg.arenaLevel, "niveau d'arène : " + pk.getLevel());
                }
            }
            for (ServerPlayer p : players) TestPlayers.leave(p);
            TestPlayers.leave(camera);
            cfg.minMinutes = 10;
            cfg.arenaSet = false;
        });
    }

    /** Joue un coup au hasard dès que Cobblemon attend le choix de ce joueur. */
    private static void playRandomly(ServerPlayer player) {
        PokemonBattle battle = BattleRegistry.INSTANCE.getBattleByParticipatingPlayer(player);
        if (battle == null || battle.getEnded()) return;
        BattleActor actor = battle.getActor(player);
        if (actor == null || !actor.getMustChoose()) return;
        ShowdownActionRequest request = actor.getRequest();
        if (request == null || request.getWait()) return;
        RandomBattleAI ai = new RandomBattleAI();
        actor.setActionResponses(request.iterate(actor.getActivePokemon(),
                (active, moves, force) -> ai.choose(active, battle, actor.getSide(), moves, force)));
    }
}
