package io.github.yanney.cobblemonalchemy.alchemy;

import com.cobblemon.mod.common.CobblemonEntities;
import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.pokeball.PokeBallCaptureCalculatedEvent;
import com.cobblemon.mod.common.api.events.pokeball.ThrownPokeballHitEvent;
import com.cobblemon.mod.common.api.events.pokemon.PokemonCapturedEvent;
import com.cobblemon.mod.common.api.pokeball.catching.CaptureContext;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.Species;
import io.github.yanney.cobblemonalchemy.CobblemonAlchemy;
import io.github.yanney.cobblemonalchemy.config.AlchemyConfig;
import io.github.yanney.cobblemonalchemy.game.GameManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Set;
import java.util.function.Consumer;

/**
 * Pokémon sortis de l'atelier : apparition sauvage devant le joueur, rareté, et exclusivité de capture
 * (son créateur est le seul à pouvoir l'attraper pendant quelques secondes, ensuite il est volable).
 */
public final class CreatedPokemon {
    public static final int COMMON = 0, RARE = 1, LEGENDARY = 2;
    private static final Set<String> LEGENDARY_LABELS = Set.of("legendary", "mythical", "ultra_beast", "paradox");
    private static final String OWNER = "cobblemonalchemy_owner", UNTIL = "cobblemonalchemy_until";
    /** Distance d'apparition devant le joueur ; un légendaire est souvent géant, à 3 blocs on était dedans. */
    private static final double DISTANCE = 3, LEGENDARY_DISTANCE = 8;
    /** Secousses d'une capture réussie dans Cobblemon. */
    private static final int FULL_SHAKES = 4;

    private CreatedPokemon() {}

    public static void register() {
        CobblemonEvents.THROWN_POKEBALL_HIT.subscribe(Priority.NORMAL, (Consumer<ThrownPokeballHitEvent>) CreatedPokemon::onBallHit);
        CobblemonEvents.POKE_BALL_CAPTURE_CALCULATED.subscribe(Priority.NORMAL, (Consumer<PokeBallCaptureCalculatedEvent>) e ->
                e.setCaptureResult(helpMaker(e.getCaptureResult(), e.getPokemonEntity().getPokemon(), e.getThrower())));
        CobblemonEvents.POKEMON_CAPTURED.subscribe(Priority.NORMAL, (Consumer<PokemonCapturedEvent>) CreatedPokemon::onCaptured);
    }

    /** L'espèce du livre de recettes (« magmar »), ou null si Cobblemon ne la connaît pas ou n'a pas son modèle. */
    public static Species species(String id) {
        Species s = PokemonSpecies.getByIdentifier(ResourceLocation.fromNamespaceAndPath("cobblemon", id));
        return s != null && s.getImplemented() ? s : null;
    }

    public static int rarity(Species species) {
        for (String label : species.getLabels()) if (LEGENDARY_LABELS.contains(label)) return LEGENDARY;
        int total = 0;
        for (int stat : species.getBaseStats().values()) total += stat;
        return total >= AlchemyConfig.get().workshop.rareStatTotal ? RARE : COMMON;
    }

    public static int cost(int rarity) {
        AlchemyConfig.WorkshopSettings w = AlchemyConfig.get().workshop;
        return switch (rarity) {
            case LEGENDARY -> w.costLegendary;
            case RARE -> w.costRare;
            default -> w.costCommon;
        };
    }

    /** Fait apparaître le Pokémon devant le joueur, réservé à lui pendant le délai réglé. */
    public static PokemonEntity spawn(ServerPlayer player, Species species) {
        AlchemyConfig.WorkshopSettings w = AlchemyConfig.get().workshop;
        ServerLevel level = player.serverLevel();
        var random = GameManager.random();
        Pokemon pokemon = species.create(w.minLevel + random.nextInt(w.maxLevel - w.minLevel + 1));
        if (random.nextInt(w.shinyOneIn) == 0) pokemon.setShiny(true);
        CompoundTag data = pokemon.getPersistentData();
        data.putUUID(OWNER, player.getUUID());
        data.putLong(UNTIL, level.getServer().overworld().getGameTime() + w.claimSeconds * 20L);
        Vec3 at = inFront(player, rarity(species) == LEGENDARY ? LEGENDARY_DISTANCE : DISTANCE);
        PokemonEntity entity = new PokemonEntity(level, pokemon, CobblemonEntities.POKEMON);
        Vec3 back = player.position().subtract(at);
        entity.moveTo(at.x, at.y, at.z, (float) Math.toDegrees(Math.atan2(-back.x, back.z)), 0f);
        entity.setPersistenceRequired();
        stay(entity, Attributes.MOVEMENT_SPEED);
        stay(entity, Attributes.FLYING_SPEED);
        level.addFreshEntity(entity);
        level.sendParticles(rarity(species) == LEGENDARY ? ParticleTypes.TOTEM_OF_UNDYING : ParticleTypes.HAPPY_VILLAGER,
                at.x, at.y + 0.8, at.z, 40, 0.6, 0.8, 0.6, 0.1);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.NEUTRAL, 0.8f, 1.4f);
        return entity;
    }

    /** Il attend sur place : payé en niveaux, il ne doit pas s'enfuir après une Poké Ball ratée. */
    private static void stay(PokemonEntity entity, Holder<Attribute> speed) {
        AttributeInstance attribute = entity.getAttribute(speed);
        if (attribute != null) attribute.addPermanentModifier(new AttributeModifier(CobblemonAlchemy.id("stay"), -1,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    /** À cette distance devant, à l'horizontale, ou juste avant le mur s'il y en a un. */
    private static Vec3 inFront(ServerPlayer player, double distance) {
        Vec3 eye = player.getEyePosition();
        Vec3 dir = Vec3.directionFromRotation(0, player.getYRot());
        var hit = player.level().clip(new ClipContext(eye, eye.add(dir.scale(distance)), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        double reach = hit.getType() == HitResult.Type.MISS ? distance : Math.max(0, hit.getLocation().distanceTo(eye) - 0.6);
        return player.position().add(dir.scale(reach));
    }

    /** Ce joueur peut-il capturer ce Pokémon maintenant ? */
    public static boolean canCapture(Pokemon pokemon, ServerPlayer player) {
        CompoundTag data = pokemon.getPersistentData();
        if (!data.hasUUID(OWNER) || data.getUUID(OWNER).equals(player.getUUID())) return true;
        return player.getServer().overworld().getGameTime() >= data.getLong(UNTIL);
    }

    private static void onBallHit(ThrownPokeballHitEvent event) {
        if (!(event.getPokeBall().getOwner() instanceof ServerPlayer player)) return;
        Pokemon pokemon = event.getPokemon().getPokemon();
        if (canCapture(pokemon, player)) return;
        event.cancel();
        long left = pokemon.getPersistentData().getLong(UNTIL) - player.getServer().overworld().getGameTime();
        player.displayClientMessage(Component.translatable("workshop.cobblemonalchemy.reserved", (left + 19) / 20)
                .withStyle(ChatFormatting.RED), true);
    }

    /** Un raté du créateur est retenté avec la chance réglée ; pour les autres joueurs, la capture reste celle de Cobblemon. */
    public static CaptureContext helpMaker(CaptureContext result, Pokemon pokemon, LivingEntity thrower) {
        CompoundTag data = pokemon.getPersistentData();
        if (result.isSuccessfulCapture() || !data.hasUUID(OWNER) || !data.getUUID(OWNER).equals(thrower.getUUID())) return result;
        AlchemyConfig.WorkshopSettings w = AlchemyConfig.get().workshop;
        int percent = switch (rarity(pokemon.getSpecies())) {
            case LEGENDARY -> w.makerCatchLegendary;
            case RARE -> w.makerCatchRare;
            default -> w.makerCatchCommon;
        };
        return GameManager.random().nextInt(100) < percent ? new CaptureContext(FULL_SHAKES, true, false) : result;
    }

    /** Une fois capturé, le Pokémon n'est plus réservé ; les grosses captures sont annoncées à tous. */
    private static void onCaptured(PokemonCapturedEvent event) {
        Pokemon pokemon = event.getPokemon();
        pokemon.getPersistentData().remove(OWNER);
        pokemon.getPersistentData().remove(UNTIL);
        if (!GameManager.isRunning()) return;
        boolean legendary = rarity(pokemon.getSpecies()) == LEGENDARY;
        if (!legendary && !pokemon.getShiny()) return;
        ServerPlayer player = event.getPlayer();
        player.getServer().getPlayerList().broadcastSystemMessage(Component.translatable(
                legendary ? "capture.cobblemonalchemy.legendary" : "capture.cobblemonalchemy.shiny",
                player.getDisplayName(), pokemon.getDisplayName(false))
                .withStyle(legendary ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GOLD), false);
    }
}
