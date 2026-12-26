package io.github.yanney.cobblemonalchemy.gametest;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.battles.model.PokemonBattle;
import com.cobblemon.mod.common.api.battles.model.actor.BattleActor;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.battles.BattleVictoryEvent;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.pokemon.Pokemon;
import io.github.yanney.cobblemonalchemy.alchemy.CreatedPokemon;
import io.github.yanney.cobblemonalchemy.alchemy.RecipeBook;
import io.github.yanney.cobblemonalchemy.alchemy.Workshop;
import io.github.yanney.cobblemonalchemy.config.AlchemyConfig;
import io.github.yanney.cobblemonalchemy.game.Cancellation;
import io.github.yanney.cobblemonalchemy.game.GameManager;
import io.github.yanney.cobblemonalchemy.game.GameStats;
import io.github.yanney.cobblemonalchemy.game.TeamChoice;
import io.github.yanney.cobblemonalchemy.network.ChoiceActionPayload;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Une partie entière d'une minute avec deux joueurs simulés : départ, chrono, téléportation, niveau commun, choix des six, combat final. */
public class FullGameTest implements FabricGameTest {
    private static final String[][] TEAMS = {{"magmar", "squirtle"}, {"bulbasaur", "abra"}};
    /** Obtenus pendant la partie : sept Pokémon chacun, donc un au PC et un choix à faire avant le combat. */
    private static final String[][] MADE = {{"eevee", "snover", "shinx", "dialga", "groudon"}, {"lotad", "wingull", "aron", "palkia", "kyogre"}};
    private static final List<BattleVictoryEvent> VICTORIES = new ArrayList<>();

    /** Le monde se ferme en pleine partie : au retour, tout est retrouvé, et le chrono attend les absents. */
    @GameTest(template = EMPTY_STRUCTURE, batch = "reprise", timeoutTicks = 600)
    public void gameSurvivesRestart(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        TestPlayers.clean(helper);
        ServerPlayer a = TestPlayers.join(helper, "Hote", 0), b = TestPlayers.join(helper, "Ami", 1);
        GameManager.start(server, 60);
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(Workshop.discover(a, "lave"), "nouvel élément");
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
            helper.assertFalse(Workshop.discover(a, "lave"), "élément retrouvé");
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
        TestPlayers.clean(helper);
        CobblemonEvents.BATTLE_VICTORY.subscribe(Priority.LOWEST, (Consumer<BattleVictoryEvent>) VICTORIES::add);
        var server = helper.getLevel().getServer();
        AlchemyConfig.GameSettings cfg = AlchemyConfig.get().game;
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        Vec3 arena = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 1, 4)));
        // Sans vrai client, les chunks voisins ne tournent pas, et un Pokémon envoyé dedans bloque le combat.
        ChunkPos center = new ChunkPos(BlockPos.containing(arena));
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) helper.getLevel().setChunkForced(center.x + x, center.z + z, true);
        cfg.arenaSet = true;
        cfg.arenaX = arena.x;
        cfg.arenaY = arena.y;
        cfg.arenaZ = arena.z;
        cfg.minMinutes = 1;
        cfg.choiceSeconds = 10;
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
        List<List<Pokemon>> made = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            List<Pokemon> list = new ArrayList<>();
            for (String s : MADE[i]) {
                Pokemon pokemon = CreatedPokemon.species(s).create(10);
                Cobblemon.INSTANCE.getStorage().getParty(players.get(i)).add(pokemon);
                list.add(pokemon);
            }
            made.add(list);
            helper.assertTrue(teamOf(players.get(i)).size() == 6, "équipe pleine, le septième au PC");
        }
        // Le premier joueur met Groudon (au PC) en tête et laisse Magmar ; le second ne répond pas.
        List<Pokemon> chosen = new ArrayList<>(made.get(0).reversed());
        chosen.add(teamOf(players.get(0)).get(1));
        List<UUID> team = chosen.stream().map(Pokemon::getUuid).toList();
        helper.onEachTick(() -> {
            TeamChoice.receive(players.get(0), new ChoiceActionPayload(team, true));
            for (ServerPlayer p : players) {
                // Un vrai client confirme ses téléportations : sans ça, les chunks autour du joueur ne tournent pas.
                p.serverLevel().getChunkSource().move(p);
                fallInBattle(helper, p);
            }
            giveUp(players.get(1));
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(VICTORIES.size() == 1, "combats gagnés : " + VICTORIES.size());
            helper.assertFalse(GameManager.isRunning(), "la partie doit être finie");
            for (ServerPlayer p : players) {
                helper.assertTrue(p.position().distanceTo(arena) < 8, p.getScoreboardName() + " n'est pas dans l'arène");
                for (Pokemon pk : Cobblemon.INSTANCE.getStorage().getParty(p)) {
                    helper.assertTrue(pk.getLevel() == cfg.arenaLevel, "niveau d'arène : " + pk.getLevel());
                    // Un combat de la finale ne rapporte rien : un seul point d'expérience suffit à échouer, pas seulement un niveau.
                    helper.assertTrue(pk.getExperience() == pk.getExperienceGroup().getExperience(cfg.arenaLevel),
                            "expérience gagnée au stade : " + pk.getSpecies().getName());
                }
            }
            helper.assertTrue(teamOf(players.get(0)).equals(chosen), "équipe choisie, dans l'ordre : " + names(teamOf(players.get(0))));
            helper.assertTrue(teamOf(players.get(1)).size() == 6, "sans réponse, l'équipe du moment se bat");
            for (int i = 0; i < 2; i++) {
                int stored = 0;
                for (Pokemon ignored : Cobblemon.INSTANCE.getStorage().getPC(players.get(i))) stored++;
                helper.assertTrue(stored == 1, "le septième est rangé au PC : " + stored);
            }
            cfg.choiceSeconds = 60;
            for (ServerPlayer p : players) TestPlayers.leave(p);
            TestPlayers.leave(camera);
            cfg.minMinutes = 10;
            cfg.arenaSet = false;
        });
    }

    private static List<Pokemon> teamOf(ServerPlayer player) {
        List<Pokemon> team = new ArrayList<>();
        for (Pokemon p : Cobblemon.INSTANCE.getStorage().getParty(player)) team.add(p);
        return team;
    }

    private static List<String> names(List<Pokemon> team) {
        return team.stream().map(p -> p.getSpecies().getName()).toList();
    }

    /** Au premier tour, ce joueur abandonne : à douze Pokémon, un combat entier au hasard dure trop longtemps. */
    private static void giveUp(ServerPlayer player) {
        PokemonBattle battle = BattleRegistry.INSTANCE.getBattleByParticipatingPlayer(player);
        if (battle == null || battle.getEnded() || battle.getTurn() < 1) return;
        BattleActor actor = battle.getActor(player);
        if (actor != null && actor.getMustChoose()) battle.writeShowdownAction(">forcelose " + actor.getShowdownId());
    }

    /** Une chute mortelle en plein combat du stade ne doit pas tuer : le combat serait coupé. */
    private static void fallInBattle(GameTestHelper helper, ServerPlayer p) {
        if (BattleRegistry.INSTANCE.getBattleByParticipatingPlayer(p) == null) return;
        p.setInvulnerable(false);
        p.hurt(p.damageSources().fall(), 1000);
        p.setInvulnerable(true);
        helper.assertTrue(p.isAlive(), "personne ne doit mourir au stade");
    }
}
