package io.github.yanney.cobblemonalchemy.network;

import io.github.yanney.cobblemonalchemy.CobblemonAlchemy;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/** Serveur → client, une fois par seconde pendant une partie : temps restant et une ligne par joueur. */
public record HudPayload(boolean running, int secondsLeft, List<Row> rows) implements CustomPacketPayload {
    /** Un joueur : nom, éléments découverts, Pokémon dans l'équipe. */
    public record Row(String name, int elements, int team) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Row> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Row::name, ByteBufCodecs.VAR_INT, Row::elements,
                ByteBufCodecs.VAR_INT, Row::team, Row::new);
    }

    public static final Type<HudPayload> TYPE = new Type<>(CobblemonAlchemy.id("hud"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HudPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, HudPayload::running, ByteBufCodecs.VAR_INT, HudPayload::secondsLeft,
            Row.CODEC.apply(ByteBufCodecs.list()), HudPayload::rows, HudPayload::new);

    public static HudPayload stopped() {
        return new HudPayload(false, 0, List.of());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
