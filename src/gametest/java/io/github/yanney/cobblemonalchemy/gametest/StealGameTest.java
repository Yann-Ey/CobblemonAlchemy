package io.github.yanney.cobblemonalchemy.gametest;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.item.PokeBallItem;
import com.cobblemon.mod.common.pokemon.Pokemon;
import io.github.yanney.cobblemonalchemy.alchemy.CreatedPokemon;
import io.github.yanney.cobblemonalchemy.alchemy.Workshop;
import io.github.yanney.cobblemonalchemy.alchemy.Workshop.Kind;
import io.github.yanney.cobblemonalchemy.config.AlchemyConfig;
import io.github.yanney.cobblemonalchemy.game.GameManager;
import io.github.yanney.cobblemonalchemy.game.StealJoker;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/** Le joker de vol : le voleur vient, attend, lance une vraie Poké Ball, puis retourne chez lui. */
public class StealGameTest implements FabricGameTest {
    private static final int LEVELS = 20;

    private record Match(ServerPlayer maker, ServerPlayer thief, Vec3 home, PokemonEntity magmar, int paid) {}

    @GameTest(template = EMPTY_STRUCTURE, batch = "vol", timeoutTicks = 900)
    public void armedJokerLetsTheRivalStealARarePokemon(GameTestHelper helper) {
        int chance = AlchemyConfig.get().workshop.makerCatchRare;
        AlchemyConfig.get().workshop.makerCatchRare = 100;
        Match m = begin(helper);
        helper.assertTrue(!CreatedPokemon.canCapture(m.magmar.getPokemon(), m.maker), "capture bloquée pour le créateur au début");
        helper.assertTrue(!CreatedPokemon.canCapture(m.magmar.getPokemon(), m.thief), "capture bloquée pour le voleur au début");
        helper.runAfterDelay(20, () -> throwBall(m.thief, m.magmar)); // trop tôt : refusée
        helper.runAfterDelay(130, () -> {
            helper.assertTrue(!owns(m.thief, "magmar"), "une Ball lancée pendant l'attente ne compte pas");
            helper.assertTrue(CreatedPokemon.canCapture(m.magmar.getPokemon(), m.maker), "ouvert au créateur");
            helper.assertTrue(CreatedPokemon.canCapture(m.magmar.getPokemon(), m.thief), "ouvert au voleur");
            throwBall(m.thief, m.magmar);
        });
        helper.runAfterDelay(135, () -> helper.succeedWhen(() -> {
            helper.assertTrue(owns(m.thief, "magmar"), "le voleur doit avoir Magmar");
            helper.assertTrue(m.thief.position().distanceTo(m.home) < 1, "le voleur est ramené chez lui");
            helper.assertTrue(m.maker.experienceLevel == LEVELS - m.paid + (m.paid + 1) / 2, "la moitié est rendue : " + m.maker.experienceLevel);
            helper.assertTrue(StealJoker.state(m.thief) == StealJoker.OFF, "le joker ne sert qu'une fois");
            AlchemyConfig.get().workshop.makerCatchRare = chance;
            end(helper, m);
        }));
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "vol_rate", timeoutTicks = 700)
    public void nobodyCatchesAndTheThiefGoesHome(GameTestHelper helper) {
        AlchemyConfig.GameSettings cfg = AlchemyConfig.get().game;
        int seconds = cfg.stealSeconds;
        cfg.stealSeconds = 10;
        Match m = begin(helper);
        helper.runAfterDelay(350, () -> {
            cfg.stealSeconds = seconds;
            helper.assertTrue(m.thief.position().distanceTo(m.home) < 1, "le voleur est ramené chez lui");
            helper.assertTrue(m.maker.experienceLevel == LEVELS - m.paid, "rien n'est rendu");
            helper.assertTrue(CreatedPokemon.canCapture(m.magmar.getPokemon(), m.maker), "Magmar reste à son créateur");
            helper.assertTrue(!CreatedPokemon.canCapture(m.magmar.getPokemon(), m.thief), "le voleur n'y a plus droit");
            end(helper, m);
        });
    }

    /** Le voleur arme son joker loin de là, un Rattata ne le déclenche pas, un Magmar oui. */
    private static Match begin(GameTestHelper helper) {
        // Sans vrai client, les chunks voisins ne tournent pas : une Ball lancée dedans resterait figée.
        ChunkPos center = new ChunkPos(helper.absolutePos(BlockPos.ZERO));
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) helper.getLevel().setChunkForced(center.x + x, center.z + z, true);
        TestPlayers.clean(helper);
        ServerPlayer maker = TestPlayers.join(helper, "Createur", 0), thief = TestPlayers.join(helper, "Voleur", 1);
        // Tout le duel tient dans la zone d'essai : elle est entourée de barrières qui arrêtent les Poké Balls.
        Vec3 edge = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 0, 0)));
        maker.teleportTo(edge.x, edge.y, edge.z);
        GameManager.start(helper.getLevel().getServer(), 60);
        Vec3 home = maker.position().add(200, 0, 0);
        thief.teleportTo(home.x, home.y, home.z);
        thief.setNoGravity(true);
        maker.setExperienceLevels(LEVELS + 1);
        helper.assertTrue(StealJoker.state(thief) == StealJoker.READY, "un joker au départ");
        Workshop.steal(thief);
        Workshop.steal(thief);
        helper.assertTrue(StealJoker.state(thief) == StealJoker.READY, "il se désarme");
        Workshop.steal(thief);
        Workshop.discover(maker, "volcan");
        PokemonEntity rattata = CreatedPokemon.spawn(maker, CreatedPokemon.species("rattata"));
        StealJoker.onCreated(maker, rattata, CreatedPokemon.COMMON, 1);
        rattata.discard(); // il prendrait la Ball à la place de Magmar, qui apparaît au même endroit
        helper.assertTrue(StealJoker.state(thief) == StealJoker.ARMED, "un Pokémon commun ne déclenche rien");
        maker.setExperienceLevels(LEVELS);
        helper.assertTrue(Workshop.combine(maker, "volcan", "pokeball").kind() == Kind.POKEMON, "Magmar");
        PokemonEntity magmar = helper.getLevel().getEntitiesOfClass(PokemonEntity.class, maker.getBoundingBox().inflate(8),
                e -> StealJoker.contested(e.getPokemon())).getFirst();
        helper.assertTrue(thief.distanceTo(magmar) < 6, "le voleur arrive près de Magmar : " + thief.distanceTo(magmar));
        helper.assertTrue(helper.getBounds().inflate(0, 1, 0).contains(thief.position()), "le voleur est dans la zone d'essai");
        return new Match(maker, thief, home, magmar, LEVELS - maker.experienceLevel);
    }

    private static void throwBall(ServerPlayer player, PokemonEntity target) {
        for (int i = 0; i < 9; i++) {
            if (!(player.getInventory().getItem(i).getItem() instanceof PokeBallItem)) continue;
            player.getInventory().selected = i;
            player.lookAt(EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter().add(0, 0.2, 0));
            player.gameMode.useItem(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
            return;
        }
        throw new IllegalStateException("pas de Poké Ball en main");
    }

    private static boolean owns(ServerPlayer player, String species) {
        for (Pokemon p : Cobblemon.INSTANCE.getStorage().getParty(player)) {
            if (p.getSpecies().getResourceIdentifier().getPath().equals(species)) return true;
        }
        return false;
    }

    private static void end(GameTestHelper helper, Match m) {
        GameManager.stop(helper.getLevel().getServer(), false);
        m.magmar.discard();
        TestPlayers.leave(m.maker);
        TestPlayers.leave(m.thief);
        helper.succeed();
    }
}
