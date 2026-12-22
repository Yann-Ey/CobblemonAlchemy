package io.github.yanney.cobblemonalchemy.gametest;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.pokeball.catching.CaptureContext;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import io.github.yanney.cobblemonalchemy.alchemy.CreatedPokemon;
import io.github.yanney.cobblemonalchemy.alchemy.Recipe;
import io.github.yanney.cobblemonalchemy.alchemy.RecipeBook;
import io.github.yanney.cobblemonalchemy.alchemy.Workshop;
import io.github.yanney.cobblemonalchemy.alchemy.Workshop.Kind;
import io.github.yanney.cobblemonalchemy.config.AlchemyConfig;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

/** L'atelier sur un vrai serveur : recettes contre le vrai Cobblemon, apparition, évolution, coût, scan. */
public class WorkshopGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE, batch = "recettes")
    public void everyRecipeUsesRealBlocksItemsAndPokemon(GameTestHelper helper) {
        RecipeBook book = RecipeBook.get();
        for (String id : book.ids()) {
            RecipeBook.Element e = book.element(id);
            helper.assertTrue(BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(e.icon)), id + " : icône inconnue " + e.icon);
            if (e.pokemon != null) helper.assertTrue(CreatedPokemon.species(e.pokemon) != null, id + " : Pokémon absent " + e.pokemon);
            for (String s : e.scan) {
                if (s.startsWith("#")) {
                    var tag = BuiltInRegistries.BLOCK.getTag(TagKey.create(Registries.BLOCK, ResourceLocation.parse(s.substring(1))));
                    helper.assertTrue(tag.isPresent() && tag.get().size() > 0, id + " : étiquette vide " + s);
                } else {
                    ResourceLocation rl = ResourceLocation.parse(s);
                    helper.assertTrue(BuiltInRegistries.BLOCK.containsKey(rl) || BuiltInRegistries.ITEM.containsKey(rl), id + " : scan inconnu " + s);
                }
            }
        }
        book.transforms().forEach((from, to) -> {
            helper.assertTrue(CreatedPokemon.species(from.split("\\+")[0]) != null, "Pokémon absent : " + from);
            helper.assertTrue(CreatedPokemon.species(to) != null, "Pokémon absent : " + to);
        });
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "atelier")
    public void elementPlusPokeBallSpawnsAReservedPokemon(GameTestHelper helper) {
        ServerPlayer maker = TestPlayers.join(helper, "Createur", 0), rival = TestPlayers.join(helper, "Rival", 1);
        helper.assertTrue(Workshop.combine(maker, "lave", "terre").kind() == Kind.REFUSED, "la lave n'est pas encore découverte");
        helper.assertTrue(Workshop.combine(maker, "terre", "feu").kind() == Kind.ELEMENT, "terre + feu = lave");
        helper.assertTrue(Workshop.combine(maker, "feu", "terre").kind() == Kind.ALREADY_KNOWN, "déjà découvert");
        helper.assertTrue(Workshop.combine(maker, "lave", "terre").id().equals("volcan"), "lave + terre = volcan");
        helper.assertTrue(!Workshop.found(rival).contains("volcan"), "chaque joueur a ses propres éléments");
        helper.assertTrue(Workshop.combine(maker, "volcan", "pokeball").kind() == Kind.REFUSED, "sans expérience, pas de Pokémon");
        maker.giveExperienceLevels(10);
        Workshop.Result made = Workshop.combine(maker, "volcan", "pokeball");
        helper.assertTrue(made.kind() == Kind.POKEMON && made.id().equals("cobblemon:magmar"), "volcan + Poké Ball = Magmar, pas " + made);
        helper.assertTrue(maker.experienceLevel == 10 - CreatedPokemon.cost(made.rarity()), "coût en niveaux");
        var spawned = helper.getLevel().getEntitiesOfClass(PokemonEntity.class, maker.getBoundingBox().inflate(8),
                e -> e.getPokemon().getSpecies().getResourceIdentifier().getPath().equals("magmar")); // un sauvage peut passer par là
        helper.assertTrue(spawned.size() == 1, "Pokémon apparus : " + spawned.size());
        Pokemon magmar = spawned.get(0).getPokemon();
        helper.assertTrue(Recipe.of(magmar).equals(List.of("volcan")), "recette de Magmar : " + Recipe.of(magmar));
        helper.assertTrue(CreatedPokemon.canCapture(magmar, maker), "le créateur peut le capturer");
        helper.assertTrue(!CreatedPokemon.canCapture(magmar, rival), "le rival doit attendre");
        CaptureContext missed = new CaptureContext(1, false, false);
        helper.assertTrue(CreatedPokemon.helpMaker(missed, magmar, rival) == missed, "le rival garde les chances de Cobblemon");
        spawned.get(0).discard();
        PokemonEntity common = CreatedPokemon.spawn(maker, CreatedPokemon.species("eevee"));
        helper.assertTrue(CreatedPokemon.helpMaker(missed, common.getPokemon(), maker).isSuccessfulCapture(),
                "le créateur attrape un Pokémon commun du premier coup");
        common.discard();
        int saved = AlchemyConfig.get().workshop.claimSeconds;
        AlchemyConfig.get().workshop.claimSeconds = 0;
        PokemonEntity free = CreatedPokemon.spawn(maker, CreatedPokemon.species("eevee"));
        AlchemyConfig.get().workshop.claimSeconds = saved;
        helper.assertTrue(CreatedPokemon.canCapture(free.getPokemon(), rival), "après le délai, il est volable");
        free.discard();
        finish(helper, maker, rival);
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "evolution")
    public void twinsEvolveAndElementsTransform(GameTestHelper helper) {
        ServerPlayer p = TestPlayers.join(helper, "Eleveur", 0);
        p.giveExperienceLevels(50);
        var party = Cobblemon.INSTANCE.getStorage().getParty(p);
        Pokemon a = add(p, "charmander"), b = add(p, "charmander"), eevee = add(p, "eevee");
        helper.assertTrue(Workshop.combine(p, key(a), key(a)).kind() == Kind.REFUSED, "un Pokémon avec lui-même");
        helper.assertTrue(Workshop.combine(p, key(a), key(eevee)).kind() == Kind.NOTHING, "espèces différentes");
        helper.assertTrue(Workshop.combine(p, key(a), key(b)).kind() == Kind.EVOLUTION, "deux Salamèche évoluent");
        helper.assertTrue(name(a).equals("charmeleon"), "attendu Reptincel, obtenu " + name(a));
        helper.assertTrue(Recipe.of(a).equals(List.of(Recipe.TWIN)), "recette de Reptincel : " + Recipe.of(a));
        int size = 0;
        for (Pokemon ignored : party) size++;
        helper.assertTrue(size == 2, "le second Salamèche doit disparaître");
        helper.assertTrue(Workshop.combine(p, "eau", key(eevee)).kind() == Kind.EVOLUTION, "Évoli + Eau");
        helper.assertTrue(name(eevee).equals("vaporeon"), "attendu Aquali, obtenu " + name(eevee));
        helper.assertTrue(Recipe.of(eevee).equals(List.of("eau")), "recette d'Aquali : " + Recipe.of(eevee));
        Pokemon rat = add(p, "rattata");
        Workshop.discover(p, "foudre");
        Workshop.combine(p, key(rat), "foudre");
        helper.assertTrue(name(rat).equals("pikachu"), "attendu Pikachu, obtenu " + name(rat));
        helper.assertTrue(rat.getMoveSet().getMoves().size() > 0, "Pikachu sans attaque");
        finish(helper, p);
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "scan")
    public void blocksAndItemsUnlockTheirElement(GameTestHelper helper) {
        helper.assertTrue("obsidienne".equals(Workshop.elementOf(Blocks.OBSIDIAN.defaultBlockState())), "obsidienne");
        helper.assertTrue("foret".equals(Workshop.elementOf(Blocks.BIRCH_LOG.defaultBlockState())), "bûche de bouleau");
        helper.assertTrue("terre".equals(Workshop.elementOf(Blocks.GRASS_BLOCK.defaultBlockState())), "herbe");
        helper.assertTrue("or".equals(Workshop.elementOf(new ItemStack(Items.RAW_GOLD))), "or brut");
        helper.assertTrue("foret".equals(Workshop.elementOf(new ItemStack(Items.OAK_LOG))), "bûche en main");
        helper.assertTrue(Workshop.elementOf(Blocks.BEDROCK.defaultBlockState()) == null, "la bedrock ne donne rien");
        helper.succeed();
    }

    private static Pokemon add(ServerPlayer p, String species) {
        Pokemon pokemon = CreatedPokemon.species(species).create(10);
        Cobblemon.INSTANCE.getStorage().getParty(p).add(pokemon);
        return pokemon;
    }

    private static String key(Pokemon p) {
        return Workshop.POKEMON_PREFIX + p.getUuid();
    }

    private static String name(Pokemon p) {
        return p.getSpecies().getResourceIdentifier().getPath();
    }

    private static void finish(GameTestHelper helper, ServerPlayer... players) {
        for (ServerPlayer p : players) TestPlayers.leave(p);
        Workshop.reset();
        helper.succeed();
    }
}
