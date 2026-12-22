package io.github.yanney.cobblemonalchemy.network;

import io.github.yanney.cobblemonalchemy.CobblemonAlchemy;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/** Serveur → client : une espèce vient d'être annulée, et les joueurs qui l'ont perdue. */
public record CancelPayload(String species, List<String> losers) implements CustomPacketPayload {
    public static final Type<CancelPayload> TYPE = new Type<>(CobblemonAlchemy.id("cancel"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CancelPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, CancelPayload::species,
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), CancelPayload::losers, CancelPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
