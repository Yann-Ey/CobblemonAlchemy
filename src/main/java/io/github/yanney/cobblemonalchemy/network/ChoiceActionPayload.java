package io.github.yanney.cobblemonalchemy.network;

import io.github.yanney.cobblemonalchemy.CobblemonAlchemy;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;
import java.util.UUID;

/** Client → serveur : l'équipe choisie pour l'instant, dans l'ordre d'entrée au combat, et si elle est validée. */
public record ChoiceActionPayload(List<UUID> team, boolean ready) implements CustomPacketPayload {
    public static final Type<ChoiceActionPayload> TYPE = new Type<>(CobblemonAlchemy.id("choice_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ChoiceActionPayload> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list(ChoicePayload.TEAM)), ChoiceActionPayload::team,
            ByteBufCodecs.BOOL, ChoiceActionPayload::ready,
            ChoiceActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
