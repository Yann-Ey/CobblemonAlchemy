package io.github.yanney.cobblemonalchemy.network;

import io.github.yanney.cobblemonalchemy.CobblemonAlchemy;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Serveur → client : un indice, la silhouette d'un Pokémon de {@code owner}. */
public record HintPayload(String species, String owner) implements CustomPacketPayload {
    public static final Type<HintPayload> TYPE = new Type<>(CobblemonAlchemy.id("hint"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HintPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, HintPayload::species,
            ByteBufCodecs.STRING_UTF8, HintPayload::owner, HintPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
