package io.github.yanney.cobblemonalchemy.network;

import io.github.yanney.cobblemonalchemy.CobblemonAlchemy;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;
import java.util.UUID;

/**
 * Serveur → client, chaque seconde : choix des six Pokémon du combat final.
 *
 * @param seconds temps restant
 * @param ready   ce joueur a validé, il attend les autres
 * @param mons    les Pokémon parmi lesquels choisir ; vide : le choix est fini, l'écran se ferme
 */
public record ChoicePayload(int seconds, boolean ready, List<Mon> mons) implements CustomPacketPayload {
    /** Taille d'une équipe. */
    public static final int TEAM = 6;

    public record Mon(UUID id, String species, String name, List<String> aspects, int rarity) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Mon> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Mon::id,
                ByteBufCodecs.STRING_UTF8, Mon::species,
                ByteBufCodecs.STRING_UTF8, Mon::name,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Mon::aspects,
                ByteBufCodecs.VAR_INT, Mon::rarity,
                Mon::new);
    }

    public static final Type<ChoicePayload> TYPE = new Type<>(CobblemonAlchemy.id("choice"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ChoicePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ChoicePayload::seconds,
            ByteBufCodecs.BOOL, ChoicePayload::ready,
            Mon.CODEC.apply(ByteBufCodecs.list()), ChoicePayload::mons,
            ChoicePayload::new);

    public static ChoicePayload closed() {
        return new ChoicePayload(0, true, List.of());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
