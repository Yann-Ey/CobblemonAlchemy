package io.github.yanney.cobblemonalchemy.alchemy;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.api.pokemon.evolution.Evolution;
import com.cobblemon.mod.common.api.storage.party.PlayerPartyStore;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.Species;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.reflect.TypeToken;
import io.github.yanney.cobblemonalchemy.CobblemonAlchemy;
import io.github.yanney.cobblemonalchemy.config.AlchemyConfig;
import io.github.yanney.cobblemonalchemy.game.Cancellation;
import io.github.yanney.cobblemonalchemy.game.GameManager;
import io.github.yanney.cobblemonalchemy.game.GameStats;
import io.github.yanney.cobblemonalchemy.game.StealJoker;
import io.github.yanney.cobblemonalchemy.network.WorkshopPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * L'atelier portable, côté serveur : éléments découverts par chaque joueur, combinaisons et scan.
 * Le client n'envoie que « je combine ceci avec cela » ; tout est revérifié ici.
 *
 * <p>Un ingrédient est soit un élément (« eau »), soit un Pokémon de l'équipe (« pkmn:&lt;uuid&gt; »).
 */
public final class Workshop {
    public static final String POKEMON_PREFIX = "pkmn:";
    private static final double SCAN_RANGE = 6;
    private static final String BURNED = "workshop.cobblemonalchemy.burned";

    public enum Kind { NOTHING, ELEMENT, ALREADY_KNOWN, POKEMON, EVOLUTION, REFUSED }

    /** Résultat d'une combinaison. {@code id} : élément ou espèce ; {@code message} : raison d'un refus. */
    public record Result(Kind kind, String id, int rarity, String message) {
        static Result of(Kind kind, String id) {
            return new Result(kind, id, 0, "");
        }

        static Result refused(String key) {
            return new Result(Kind.REFUSED, "", 0, key);
        }
    }

    private static final class State {
        final Set<String> found = new LinkedHashSet<>(RecipeBook.get().startingElements());
        /** Paires d'éléments déjà essayées, pour les griser dans l'atelier. */
        final Set<String> tried = new LinkedHashSet<>();
    }

    private static final Map<UUID, State> STATES = new HashMap<>();

    private Workshop() {}

    public static JsonElement save() {
        return new Gson().toJsonTree(STATES);
    }

    public static void load(JsonElement saved) {
        STATES.clear();
        STATES.putAll(new Gson().fromJson(saved, new TypeToken<HashMap<UUID, State>>() {}));
        // Éléments d'un add-on retiré depuis.
        STATES.values().forEach(s -> s.found.retainAll(RecipeBook.get().ids()));
    }

    public static void reset() {
        STATES.clear();
    }

    private static State state(ServerPlayer player) {
        return STATES.computeIfAbsent(player.getUUID(), id -> new State());
    }

    public static Set<String> found(ServerPlayer player) {
        return Set.copyOf(state(player).found);
    }

    /** Débloque un élément ; false s'il était déjà connu. */
    public static boolean discover(ServerPlayer player, String element) {
        return state(player).found.add(element);
    }

    // ---------------------------------------------------------------- demandes du client

    public static void open(ServerPlayer player) {
        if (!allowed(player)) return;
        send(player, WorkshopPayload.Outcome.NONE);
    }

    /** L'équipe a changé en dehors de l'atelier : met à jour l'écran s'il est ouvert, sans l'ouvrir. */
    public static void refresh(ServerPlayer player) {
        send(player, WorkshopPayload.Outcome.REFRESH);
    }

    /** Ferme l'atelier s'il est ouvert : un duel de vol commence. */
    public static void close(ServerPlayer player) {
        send(player, WorkshopPayload.Outcome.CLOSE);
    }

    /** Pose le cadenas sur un Pokémon de l'équipe : choix définitif. */
    public static void lock(ServerPlayer player, String who) {
        if (!allowed(player)) return;
        Pokemon pokemon = who.startsWith(POKEMON_PREFIX) ? pokemon(Cobblemon.INSTANCE.getStorage().getParty(player), who) : null;
        if (pokemon != null) Cancellation.lock(player, pokemon);
        refresh(player);
    }

    /** Arme ou désarme le joker de vol. */
    public static void steal(ServerPlayer player) {
        if (!allowed(player)) return;
        StealJoker.toggle(player);
        refresh(player);
    }

    public static void handleCombine(ServerPlayer player, String a, String b) {
        if (!allowed(player)) return;
        Result result;
        try {
            result = combine(player, a, b);
        } catch (Exception e) {
            CobblemonAlchemy.LOGGER.error("Combinaison {} + {} de {}", a, b, player.getGameProfile().getName(), e);
            result = Result.refused("workshop.cobblemonalchemy.error");
        }
        send(player, new WorkshopPayload.Outcome(result.kind().ordinal(), result.id(), name(result), result.rarity(), result.message()));
    }

    private static boolean allowed(ServerPlayer player) {
        if (GameManager.isRunning() && !player.isSpectator()) return true;
        player.displayClientMessage(Component.translatable("workshop.cobblemonalchemy.no_game").withStyle(ChatFormatting.RED), true);
        return false;
    }

    // ---------------------------------------------------------------- combinaisons

    public static Result combine(ServerPlayer player, String a, String b) {
        boolean pa = a.startsWith(POKEMON_PREFIX), pb = b.startsWith(POKEMON_PREFIX);
        if (pa && pb) return merge(player, a, b);
        if (pa) return transform(player, a, b);
        if (pb) return transform(player, b, a);
        State state = state(player);
        if (!state.found.contains(a) || !state.found.contains(b)) return Result.refused("workshop.cobblemonalchemy.unknown");
        if (a.equals(RecipeBook.POKE_BALL) || b.equals(RecipeBook.POKE_BALL)) {
            return create(player, a.equals(RecipeBook.POKE_BALL) ? b : a);
        }
        state.tried.add(RecipeBook.pair(a, b));
        String made = RecipeBook.get().combine(a, b);
        if (made == null) return Result.of(Kind.NOTHING, "");
        return Result.of(state.found.add(made) ? Kind.ELEMENT : Kind.ALREADY_KNOWN, made);
    }

    /** Élément + Poké Ball : un Pokémon sauvage apparaît devant le joueur. */
    private static Result create(ServerPlayer player, String element) {
        String id = RecipeBook.get().element(element).pokemon;
        Species species = id == null ? null : CreatedPokemon.species(id);
        if (species == null) return Result.of(Kind.NOTHING, "");
        if (Cancellation.isBurned(species)) return Result.refused(BURNED);
        int rarity = CreatedPokemon.rarity(species);
        int cost = CreatedPokemon.cost(rarity);
        if (!pay(player, cost)) return Result.refused("workshop.cobblemonalchemy.no_xp");
        PokemonEntity entity = CreatedPokemon.spawn(player, species);
        Recipe.add(entity.getPokemon(), element);
        GameStats.pokemonCreated(player);
        StealJoker.onCreated(player, entity, rarity, cost);
        return new Result(Kind.POKEMON, species.getResourceIdentifier().toString(), rarity, "");
    }

    /** Pokémon + même Pokémon : le premier évolue, le second disparaît. */
    private static Result merge(ServerPlayer player, String a, String b) {
        PlayerPartyStore party = Cobblemon.INSTANCE.getStorage().getParty(player);
        Pokemon keep = pokemon(party, a), used = pokemon(party, b);
        if (keep == null || used == null || keep == used) return Result.refused("workshop.cobblemonalchemy.unknown");
        if (inBattle(player)) return Result.refused("workshop.cobblemonalchemy.in_battle");
        if (keep.getSpecies() != used.getSpecies()) return Result.of(Kind.NOTHING, "");
        if (used.getUuid().equals(Cancellation.locked(player))) {
            // Le Pokémon protégé est toujours celui qui reste.
            Pokemon other = keep;
            keep = used;
            used = other;
        }
        boolean burned = false;
        for (Evolution evolution : keep.getSpecies().getEvolutions()) {
            Species target = target(evolution);
            if (target == null) continue;
            if (Cancellation.isBurned(target)) {
                burned = true;
                continue;
            }
            int rarity = CreatedPokemon.rarity(target);
            if (!pay(player, CreatedPokemon.cost(rarity))) return Result.refused("workshop.cobblemonalchemy.no_xp");
            recall(used);
            party.remove(used);
            change(keep, target);
            Recipe.add(keep, Recipe.TWIN);
            return new Result(Kind.EVOLUTION, target.getResourceIdentifier().toString(), rarity, "");
        }
        return Result.refused(burned ? BURNED : "workshop.cobblemonalchemy.no_evolution");
    }

    /** Pokémon + élément : transformation écrite dans le livre de recettes (Évoli + Eau = Aquali). */
    private static Result transform(ServerPlayer player, String who, String element) {
        PlayerPartyStore party = Cobblemon.INSTANCE.getStorage().getParty(player);
        Pokemon pokemon = pokemon(party, who);
        if (pokemon == null || !state(player).found.contains(element)) return Result.refused("workshop.cobblemonalchemy.unknown");
        if (inBattle(player)) return Result.refused("workshop.cobblemonalchemy.in_battle");
        String id = RecipeBook.get().transform(pokemon.getSpecies().getResourceIdentifier().getPath(), element);
        Species target = id == null ? null : CreatedPokemon.species(id);
        if (target == null) return Result.of(Kind.NOTHING, "");
        if (Cancellation.isBurned(target)) return Result.refused(BURNED);
        int rarity = CreatedPokemon.rarity(target);
        if (!pay(player, CreatedPokemon.cost(rarity))) return Result.refused("workshop.cobblemonalchemy.no_xp");
        change(pokemon, target);
        Recipe.add(pokemon, element);
        return new Result(Kind.EVOLUTION, target.getResourceIdentifier().toString(), rarity, "");
    }

    private static Species target(Evolution evolution) {
        String id = evolution.getResult().getSpecies();
        return id == null ? null : CreatedPokemon.species(id);
    }

    /** Change l'espèce : par l'évolution normale de Cobblemon si elle existe, sinon directement. */
    private static void change(Pokemon pokemon, Species target) {
        recall(pokemon);
        for (Evolution evolution : pokemon.getSpecies().getEvolutions()) {
            if (target(evolution) == target) {
                evolution.applyTo(pokemon);
                pokemon.heal();
                return;
            }
        }
        pokemon.setSpecies(target);
        pokemon.initializeMoveset(true);
        pokemon.heal();
    }

    /** Un Pokémon sorti de sa Poké Ball est rappelé avant d'être modifié. */
    private static void recall(Pokemon pokemon) {
        if (pokemon.getEntity() != null) pokemon.recall();
    }

    private static boolean inBattle(ServerPlayer player) {
        return BattleRegistry.INSTANCE.getBattleByParticipatingPlayer(player) != null;
    }

    private static Pokemon pokemon(PlayerPartyStore party, String key) {
        try {
            UUID id = UUID.fromString(key.substring(POKEMON_PREFIX.length()));
            for (Pokemon p : party) if (p.getUuid().equals(id)) return p;
        } catch (IllegalArgumentException ignored) {
            // Identifiant invalide envoyé par le client : traité comme un Pokémon absent.
        }
        return null;
    }

    private static boolean pay(ServerPlayer player, int levels) {
        if (player.isCreative() || levels <= 0) return true;
        if (player.experienceLevel < levels) return false;
        player.giveExperienceLevels(-levels);
        return true;
    }

    // ---------------------------------------------------------------- scan

    /** Scanne le bloc visé, ou à défaut l'objet tenu en main. */
    public static void scan(ServerPlayer player) {
        if (!allowed(player)) return;
        Vec3 eye = player.getEyePosition();
        var hit = player.level().clip(new ClipContext(eye, eye.add(player.getLookAngle().scale(SCAN_RANGE)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player));
        String element = null;
        if (hit.getType() == HitResult.Type.BLOCK) element = elementOf(player.level().getBlockState(hit.getBlockPos()));
        if (element == null) element = elementOf(player.getMainHandItem());
        if (element == null) {
            player.displayClientMessage(Component.translatable("workshop.cobblemonalchemy.scan_nothing").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        String name = RecipeBook.get().element(element).name;
        boolean fresh = discover(player, element);
        player.displayClientMessage(Component.translatable(fresh ? "workshop.cobblemonalchemy.scan_new"
                : "workshop.cobblemonalchemy.scan_known", name).withStyle(fresh ? ChatFormatting.GREEN : ChatFormatting.GRAY), true);
        if (fresh) player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7f, 1.6f);
    }

    public static String elementOf(BlockState state) {
        if (state.isAir()) return null;
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        for (String element : RecipeBook.get().ids()) {
            for (String s : RecipeBook.get().element(element).scan) {
                if (s.startsWith("#") ? state.is(TagKey.create(Registries.BLOCK, ResourceLocation.parse(s.substring(1)))) : s.equals(id)) {
                    return element;
                }
            }
        }
        return null;
    }

    public static String elementOf(ItemStack stack) {
        if (stack.isEmpty()) return null;
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        for (String element : RecipeBook.get().ids()) {
            if (RecipeBook.get().element(element).scan.contains(id)) return element;
        }
        if (stack.getItem() instanceof net.minecraft.world.item.BlockItem block) return elementOf(block.getBlock().defaultBlockState());
        return null;
    }

    // ---------------------------------------------------------------- envoi au client

    private static void send(ServerPlayer player, WorkshopPayload.Outcome outcome) {
        if (!ServerPlayNetworking.canSend(player, WorkshopPayload.TYPE)) return;
        State state = state(player);
        List<WorkshopPayload.Entry> elements = new ArrayList<>();
        for (String id : state.found) {
            RecipeBook.Element e = RecipeBook.get().element(id);
            elements.add(new WorkshopPayload.Entry(id, e.name, e.icon));
        }
        List<WorkshopPayload.Entry> team = new ArrayList<>();
        for (Pokemon p : Cobblemon.INSTANCE.getStorage().getParty(player)) {
            team.add(new WorkshopPayload.Entry(POKEMON_PREFIX + p.getUuid(), p.getNickname() == null ? FrenchNames.of(p.getSpecies().getName()) : p.getNickname().getString(),
                    p.getSpecies().getResourceIdentifier().toString()));
        }
        AlchemyConfig.WorkshopSettings w = AlchemyConfig.get().workshop;
        AlchemyConfig.GameSettings g = AlchemyConfig.get().game;
        UUID locked = Cancellation.locked(player);
        String lock = !g.cancelDuplicates || !g.padlock ? WorkshopPayload.LOCK_OFF
                : locked == null ? WorkshopPayload.LOCK_FREE : POKEMON_PREFIX + locked;
        ServerPlayNetworking.send(player, new WorkshopPayload(elements, team, List.copyOf(state.tried),
                RecipeBook.get().ids().size(), List.of(w.costCommon, w.costRare, w.costLegendary),
                lock, StealJoker.state(player), outcome));
    }

    private static String name(Result result) {
        return switch (result.kind()) {
            case ELEMENT, ALREADY_KNOWN -> RecipeBook.get().element(result.id()).name;
            default -> "";
        };
    }
}
