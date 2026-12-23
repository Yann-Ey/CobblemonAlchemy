package io.github.yanney.cobblemonalchemy.gametest;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.pokemon.Pokemon;
import io.github.yanney.cobblemonalchemy.alchemy.CreatedPokemon;
import io.github.yanney.cobblemonalchemy.alchemy.Workshop;
import io.github.yanney.cobblemonalchemy.alchemy.Workshop.Kind;
import io.github.yanney.cobblemonalchemy.game.Cancellation;
import io.github.yanney.cobblemonalchemy.game.Hints;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/** L'annulation des espèces en double, le cadenas, et ce qui ne doit jamais disparaître. */
public class CancellationGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE, batch = "annulation")
    public void sharedSpeciesDisappearUnlessLocked(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        TestPlayers.clean(helper);
        ServerPlayer a = TestPlayers.join(helper, "Alice", 0), b = TestPlayers.join(helper, "Bob", 1);
        // Des Pokémon d'avant la partie : jamais touchés, même en double.
        give(a, "pikachu");
        give(b, "pikachu");
        Cancellation.begin(server);

        give(a, "magmar");
        give(a, "eevee");
        give(b, "vaporeon");
        Cancellation.check(server, false);
        expect(helper, a, "pikachu", "magmar", "eevee");
        expect(helper, b, "pikachu", "vaporeon");

        // Même espèce chez les deux, dont une rangée dans le PC : perdue partout.
        Cobblemon.INSTANCE.getStorage().getPC(b).add(CreatedPokemon.species("magmar").create(10));
        Cancellation.check(server, false);
        expect(helper, a, "pikachu", "eevee");
        expect(helper, b, "pikachu", "vaporeon");
        for (Pokemon p : Cobblemon.INSTANCE.getStorage().getPC(b)) helper.fail("le PC de Bob devrait être vide : " + p.getSpecies().getName());

        // Espèce grillée : on ne peut plus la fabriquer, et on ne paie pas.
        a.giveExperienceLevels(20);
        Workshop.discover(a, "volcan");
        helper.assertTrue(Workshop.combine(a, "volcan", "pokeball").kind() == Kind.REFUSED, "Magmar est grillé");
        helper.assertTrue(a.experienceLevel == 20, "un refus ne coûte rien");

        // Cadenas : posé une seule fois, il protège son Pokémon ; l'autre joueur perd le sien.
        Pokemon eevee = find(a, "eevee");
        helper.assertTrue(Cancellation.lock(a, eevee), "premier cadenas");
        helper.assertTrue(!Cancellation.lock(a, find(a, "pikachu")), "le cadenas est définitif");
        give(b, "eevee");
        Cancellation.check(server, false);
        expect(helper, a, "pikachu", "eevee");
        expect(helper, b, "pikachu", "vaporeon");
        Cancellation.check(server, true);
        expect(helper, a, "pikachu", "eevee");

        // Indices : Alice peut voir Aquali ; Bob ne voit rien, Évoli est sous cadenas et Pikachu date d'avant la partie.
        helper.assertTrue(Hints.send(server) == 1, "un seul indice possible");

        Hints.reset();
        Cancellation.reset();
        TestPlayers.leave(a);
        TestPlayers.leave(b);
        helper.succeed();
    }

    private static void give(ServerPlayer player, String species) {
        Cobblemon.INSTANCE.getStorage().getParty(player).add(CreatedPokemon.species(species).create(10));
    }

    private static Pokemon find(ServerPlayer player, String species) {
        for (Pokemon p : Cobblemon.INSTANCE.getStorage().getParty(player)) if (name(p).equals(species)) return p;
        throw new IllegalStateException(species + " absent");
    }

    private static String name(Pokemon p) {
        return p.getSpecies().getResourceIdentifier().getPath();
    }

    private static void expect(GameTestHelper helper, ServerPlayer player, String... species) {
        List<String> team = new ArrayList<>();
        for (Pokemon p : Cobblemon.INSTANCE.getStorage().getParty(player)) team.add(name(p));
        helper.assertTrue(team.equals(List.of(species)), player.getScoreboardName() + " a " + team + " au lieu de " + List.of(species));
    }
}
