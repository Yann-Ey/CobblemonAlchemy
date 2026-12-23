package io.github.yanney.cobblemonalchemy.game;

import com.cobblemon.mod.common.api.Priority;
import com.cobblemon.mod.common.api.battles.model.actor.BattleActor;
import com.cobblemon.mod.common.api.events.CobblemonEvents;
import com.cobblemon.mod.common.api.events.battles.BattleStartedEvent;
import com.cobblemon.mod.common.battles.BattleRegistry;
import com.cobblemon.mod.common.battles.actor.PokemonBattleActor;
import com.cobblemon.mod.common.entity.pokemon.PokemonEntity;
import com.cobblemon.mod.common.pokemon.Pokemon;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import io.github.yanney.cobblemonalchemy.alchemy.CreatedPokemon;
import io.github.yanney.cobblemonalchemy.alchemy.FrenchNames;
import io.github.yanney.cobblemonalchemy.alchemy.Workshop;
import io.github.yanney.cobblemonalchemy.config.AlchemyConfig;
import io.github.yanney.cobblemonalchemy.network.NoticePayload;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Le joker de vol : un par joueur et par partie, armé en secret dans l'atelier. Au prochain Pokémon rare ou
 * légendaire fabriqué par un adversaire, le voleur apparaît en face de lui. Personne ne peut capturer pendant
 * quelques secondes, puis les deux ont les mêmes chances ; à la fin, le voleur retourne où il était.
 */
public final class StealJoker {
    /** État du joker envoyé à l'atelier. */
    public static final int OFF = 0, READY = 1, ARMED = 2;
    /** Plus de vol juste avant l'arène : le duel doit avoir le temps de finir. */
    private static final int QUIET_END_SECONDS = 30;
    /** Le Pokémon disparaît du monde juste avant l'annonce de sa capture : on laisse ce délai à l'annonce. */
    private static final int GONE_TICKS = 100;
    private static final int GIFT_BALLS = 3;
    /** Compte à rebours en grands chiffres ; avant, l'enseigne occupe la même place. */
    private static final int COUNT_FROM = 3;
    /**
     * Recherche d'une place au voleur autour du Pokémon, et écarts minimaux. À moins de trois blocs du Pokémon,
     * une Poké Ball part déjà derrière lui : vu en jeu, cinq de suite le rataient.
     */
    private static final int SEARCH = 7, SEARCH_HEIGHT = 6;
    private static final double FROM_MAKER = 2, FROM_POKEMON = 3;

    /** Où ramener un voleur ; gardé avec la partie, au cas où il se déconnecte pendant le duel. */
    private record Place(String dimension, double x, double y, double z, float yaw, float pitch) {
        static Place of(ServerPlayer p) {
            return new Place(p.level().dimension().location().toString(), p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot());
        }
    }

    private static final class Duel {
        final PokemonEntity entity;
        final UUID pokemon, maker, thief;
        final int paid;
        int age, gone;

        Duel(PokemonEntity entity, UUID maker, UUID thief, int paid) {
            this.entity = entity;
            this.pokemon = entity.getPokemon().getUuid();
            this.maker = maker;
            this.thief = thief;
            this.paid = paid;
        }

        boolean open() {
            return age >= AlchemyConfig.get().game.stealWaitSeconds * 20;
        }
    }

    private static final Set<UUID> ARMED_BY = new HashSet<>(), USED_BY = new HashSet<>();
    /** Déjà visés une fois : à trois joueurs, personne n'est volé deux fois. */
    private static final Set<UUID> VICTIMS = new HashSet<>();
    private static final Map<UUID, Place> RETURNS = new HashMap<>();
    private static Duel duel;

    private StealJoker() {}

    public static void register() {
        CobblemonEvents.BATTLE_STARTED_PRE.subscribe(Priority.NORMAL, (Consumer<BattleStartedEvent.Pre>) StealJoker::onBattle);
    }

    static JsonObject save() {
        Gson gson = new Gson();
        JsonObject o = new JsonObject();
        o.add("armed", gson.toJsonTree(ARMED_BY));
        o.add("used", gson.toJsonTree(USED_BY));
        o.add("victims", gson.toJsonTree(VICTIMS));
        o.add("returns", gson.toJsonTree(RETURNS));
        return o;
    }

    /** {@code saved} est absent d'une partie commencée avec une version plus ancienne du mod. */
    static void load(JsonElement saved) {
        clear();
        if (saved == null) return;
        JsonObject o = saved.getAsJsonObject();
        Gson gson = new Gson();
        TypeToken<Set<UUID>> ids = new TypeToken<>() {};
        ARMED_BY.addAll(gson.fromJson(o.get("armed"), ids));
        USED_BY.addAll(gson.fromJson(o.get("used"), ids));
        VICTIMS.addAll(gson.fromJson(o.get("victims"), ids));
        RETURNS.putAll(gson.fromJson(o.get("returns"), new TypeToken<Map<UUID, Place>>() {}));
    }

    private static void clear() {
        ARMED_BY.clear();
        USED_BY.clear();
        VICTIMS.clear();
        RETURNS.clear();
        duel = null;
    }

    /** Fin de partie : un voleur encore en plein duel est ramené d'abord. */
    public static void reset(MinecraftServer server) {
        duel = null;
        bringBack(server);
        clear();
    }

    public static int state(ServerPlayer player) {
        if (!AlchemyConfig.get().game.stealJoker || USED_BY.contains(player.getUUID())) return OFF;
        return ARMED_BY.contains(player.getUUID()) ? ARMED : READY;
    }

    /** Arme le joker, ou le désarme tant qu'il n'a pas servi. */
    public static void toggle(ServerPlayer player) {
        switch (state(player)) {
            case READY -> ARMED_BY.add(player.getUUID());
            case ARMED -> ARMED_BY.remove(player.getUUID());
            default -> {}
        }
    }

    /** Un Pokémon vient de sortir d'un atelier : le premier adversaire dont le joker est armé vient le disputer. */
    public static void onCreated(ServerPlayer maker, PokemonEntity entity, int rarity, int paid) {
        AlchemyConfig.GameSettings cfg = AlchemyConfig.get().game;
        if (rarity == CreatedPokemon.COMMON || duel != null || VICTIMS.contains(maker.getUUID()) || !enoughTime(cfg)) return;
        for (ServerPlayer thief : maker.getServer().getPlayerList().getPlayers()) {
            if (thief == maker || state(thief) != ARMED || !thief.isAlive() || thief.isSpectator()
                    || BattleRegistry.INSTANCE.getBattleByParticipatingPlayer(thief) != null) continue;
            begin(maker, thief, entity, paid);
            return;
        }
    }

    private static boolean enoughTime(AlchemyConfig.GameSettings cfg) {
        return GameManager.secondsLeft() > cfg.stealWaitSeconds + cfg.stealSeconds + cfg.arenaCountdownSeconds + QUIET_END_SECONDS;
    }

    private static void begin(ServerPlayer maker, ServerPlayer thief, PokemonEntity entity, int paid) {
        ARMED_BY.remove(thief.getUUID());
        USED_BY.add(thief.getUUID());
        VICTIMS.add(maker.getUUID());
        RETURNS.put(thief.getUUID(), Place.of(thief));
        duel = new Duel(entity, maker.getUUID(), thief.getUUID(), paid);

        thief.closeContainer();
        thief.stopRiding();
        Vec3 at = opposite(maker, thief, entity);
        Vec3 look = entity.position().subtract(at);
        thief.teleportTo(maker.serverLevel(), at.x, at.y, at.z, (float) Math.toDegrees(Math.atan2(-look.x, look.z)), 0f);
        thief.fallDistance = 0;

        Component name = Component.literal(FrenchNames.of(entity.getPokemon().getSpecies().getName()));
        Show.sign(maker, Component.translatable("steal.cobblemonalchemy.victim.title").withStyle(ChatFormatting.RED),
                Component.translatable("steal.cobblemonalchemy.victim.subtitle", thief.getDisplayName(), name));
        Show.sign(thief, Component.translatable("steal.cobblemonalchemy.thief.title").withStyle(ChatFormatting.LIGHT_PURPLE),
                Component.translatable("steal.cobblemonalchemy.thief.subtitle", name, maker.getDisplayName()));
        for (ServerPlayer p : new ServerPlayer[] {maker, thief}) {
            BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("cobblemon", "poke_ball"))
                    .ifPresent(ball -> p.getInventory().placeItemBackInInventory(new ItemStack(ball, GIFT_BALLS)));
            p.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.MASTER, 1f, 1f);
        }
        Workshop.close(maker);
        Workshop.close(thief);
    }

    /** De l'autre côté du Pokémon, aussi loin que son créateur ; sur un terrain difficile, la place libre la plus proche de là. */
    private static Vec3 opposite(ServerPlayer maker, ServerPlayer thief, PokemonEntity entity) {
        ServerLevel level = maker.serverLevel();
        Vec3 pokemon = entity.position(), ideal = pokemon.add(pokemon.subtract(maker.position()).multiply(1, 0, 1));
        BlockPos center = BlockPos.containing(ideal);
        Vec3 best = null;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-SEARCH, -SEARCH_HEIGHT, -SEARCH), center.offset(SEARCH, SEARCH_HEIGHT, SEARCH))) {
            Vec3 feet = Vec3.atBottomCenterOf(pos);
            if (best != null && feet.distanceToSqr(ideal) >= best.distanceToSqr(ideal)) continue;
            if (feet.distanceTo(maker.position()) < FROM_MAKER || feet.distanceTo(pokemon) < FROM_POKEMON) continue;
            if (canStand(level, thief, feet)) best = feet;
        }
        return best == null ? maker.position() : best;
    }

    private static boolean canStand(ServerLevel level, ServerPlayer player, Vec3 feet) {
        BlockPos below = BlockPos.containing(feet).below();
        AABB body = player.getDimensions(player.getPose()).makeBoundingBox(feet);
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)
                && level.noCollision(player, body) && !level.containsAnyLiquid(body);
    }

    /** Appelé à chaque tick pendant la partie. */
    public static void tick(MinecraftServer server) {
        if (duel == null) {
            if (!RETURNS.isEmpty()) bringBack(server);
            return;
        }
        AlchemyConfig.GameSettings cfg = AlchemyConfig.get().game;
        Duel d = duel;
        int wait = cfg.stealWaitSeconds * 20, end = wait + cfg.stealSeconds * 20;
        ServerPlayer maker = server.getPlayerList().getPlayer(d.maker), thief = server.getPlayerList().getPlayer(d.thief);
        if (d.age <= wait && d.age % 20 == 0) {
            int left = (wait - d.age) / 20;
            for (ServerPlayer p : new ServerPlayer[] {maker, thief}) {
                if (p == null) continue;
                if (left > COUNT_FROM) continue;
                if (left > 0) {
                    Show.count(p, left, Component.translatable("steal.cobblemonalchemy.wait"));
                    p.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.MASTER, 1f, 1f);
                } else {
                    Component go = Component.translatable("steal.cobblemonalchemy.go").withStyle(ChatFormatting.GOLD);
                    Show.notice(p, NoticePayload.BALL, null, go, go);
                    p.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.MASTER, 1f, 2f);
                }
            }
        }
        d.age++;
        d.gone = d.entity.isRemoved() ? d.gone + 1 : 0;
        // Une Poké Ball déjà en train de se refermer a le droit de finir.
        if (d.gone > GONE_TICKS || d.age > end && d.gone == 0 && !d.entity.isBusy()) {
            Component text = Component.translatable("steal.cobblemonalchemy.nobody").withStyle(ChatFormatting.GRAY);
            for (ServerPlayer p : new ServerPlayer[] {maker, thief}) {
                if (p != null) Show.notice(p, NoticePayload.STAR, null, text, text);
            }
            finish(server);
        }
    }

    /** Ce Pokémon est-il disputé en ce moment ? */
    public static boolean contested(Pokemon pokemon) {
        return duel != null && duel.pokemon.equals(pokemon.getUuid());
    }

    /** Pendant un duel, les deux joueurs peuvent capturer dès que l'attente est finie. */
    public static boolean canCapture(Pokemon pokemon, ServerPlayer player) {
        return contested(pokemon) && duel.open() && takesPart(pokemon, player.getUUID());
    }

    /** Le voleur a les mêmes chances de capture que le créateur. */
    public static boolean takesPart(Pokemon pokemon, UUID player) {
        return contested(pokemon) && (duel.maker.equals(player) || duel.thief.equals(player));
    }

    /** Le Pokémon disputé a été capturé : annonce, remboursement de la victime, retour du voleur. */
    public static void onCaptured(Pokemon pokemon, ServerPlayer winner) {
        if (!contested(pokemon)) return;
        MinecraftServer server = winner.getServer();
        String name = FrenchNames.of(pokemon.getSpecies().getName());
        boolean stolen = winner.getUUID().equals(duel.thief);
        Component text = Component.translatable(stolen ? "steal.cobblemonalchemy.stolen" : "steal.cobblemonalchemy.saved", name)
                .withStyle(stolen ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GREEN);
        Show.notice(winner, text, Component.translatable("steal.cobblemonalchemy.chat", winner.getDisplayName(), text));
        ServerPlayer maker = server.getPlayerList().getPlayer(duel.maker);
        if (stolen && maker != null) maker.giveExperienceLevels((duel.paid + 1) / 2);
        finish(server);
    }

    private static void finish(MinecraftServer server) {
        duel = null;
        bringBack(server);
    }

    /** Ramène les voleurs présents ; un absent ou un mort attendra son retour. */
    private static void bringBack(MinecraftServer server) {
        RETURNS.entrySet().removeIf(e -> {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null || !p.isAlive()) return false;
            Place to = e.getValue();
            ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(to.dimension)));
            if (level == null) return true;
            p.stopRiding();
            p.teleportTo(level, to.x, to.y, to.z, to.yaw, to.pitch);
            p.fallDistance = 0;
            return true;
        });
    }

    /** Pas de combat contre le Pokémon disputé : il bloquerait la capture de l'autre joueur. */
    private static void onBattle(BattleStartedEvent.Pre event) {
        for (BattleActor actor : event.getBattle().getActors()) {
            if (actor instanceof PokemonBattleActor wild && contested(wild.getPokemon().getOriginalPokemon())) {
                event.setReason(Component.translatable("steal.cobblemonalchemy.no_battle"));
                event.cancel();
                return;
            }
        }
    }
}
