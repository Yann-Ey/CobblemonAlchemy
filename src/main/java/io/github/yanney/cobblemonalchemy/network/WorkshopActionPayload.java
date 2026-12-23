package io.github.yanney.cobblemonalchemy.network;

import io.github.yanney.cobblemonalchemy.CobblemonAlchemy;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client → serveur : ouvrir l'atelier, combiner deux ingrédients, scanner ce qu'on vise, poser le cadenas sur le Pokémon {@code a},
 * ou armer le joker de vol.
 */
public record WorkshopActionPayload(int action, String a, String b) implements CustomPacketPayload {
    public static final int OPEN = 0, COMBINE = 1, SCAN = 2, LOCK = 3, STEAL = 4;

    public static final Type<WorkshopActionPayload> TYPE = new Type<>(CobblemonAlchemy.id("workshop_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WorkshopActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, WorkshopActionPayload::action,
            ByteBufCodecs.stringUtf8(64), WorkshopActionPayload::a,
            ByteBufCodecs.stringUtf8(64), WorkshopActionPayload::b,
            WorkshopActionPayload::new);

    public static WorkshopActionPayload of(int action) {
        return new WorkshopActionPayload(action, "", "");
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
