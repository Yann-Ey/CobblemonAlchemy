package io.github.yanney.cobblemonalchemy.network;

import io.github.yanney.cobblemonalchemy.CobblemonAlchemy;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * Serveur → client : contenu de l'atelier, et résultat de la dernière combinaison.
 *
 * @param elements éléments découverts ({@code icon} = objet)
 * @param team     Pokémon de l'équipe ({@code icon} = espèce)
 * @param tried    paires d'éléments déjà essayées
 * @param total    nombre d'éléments qui existent
 * @param costs    coût en niveaux d'un Pokémon commun, rare, légendaire
 */
public record WorkshopPayload(List<Entry> elements, List<Entry> team, List<String> tried, int total, List<Integer> costs,
                              Outcome outcome) implements CustomPacketPayload {
    public record Entry(String id, String name, String icon) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Entry::id, ByteBufCodecs.STRING_UTF8, Entry::name,
                ByteBufCodecs.STRING_UTF8, Entry::icon, Entry::new);
    }

    /** {@code kind} : ordinal de Workshop.Kind, ou -1 si l'atelier vient d'être ouvert. */
    public record Outcome(int kind, String id, String name, int rarity, String message) {
        public static final Outcome NONE = new Outcome(-1, "", "", 0, "");
        public static final StreamCodec<RegistryFriendlyByteBuf, Outcome> CODEC = StreamCodec.composite(
                ByteBufCodecs.INT, Outcome::kind, ByteBufCodecs.STRING_UTF8, Outcome::id, ByteBufCodecs.STRING_UTF8, Outcome::name,
                ByteBufCodecs.VAR_INT, Outcome::rarity, ByteBufCodecs.STRING_UTF8, Outcome::message, Outcome::new);
    }

    private static final StreamCodec<RegistryFriendlyByteBuf, List<Entry>> ENTRIES = Entry.CODEC.apply(ByteBufCodecs.list());
    private static final StreamCodec<RegistryFriendlyByteBuf, List<String>> STRINGS =
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).cast();
    private static final StreamCodec<RegistryFriendlyByteBuf, List<Integer>> INTS =
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()).cast();

    public static final Type<WorkshopPayload> TYPE = new Type<>(CobblemonAlchemy.id("workshop"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WorkshopPayload> CODEC = StreamCodec.composite(
            ENTRIES, WorkshopPayload::elements, ENTRIES, WorkshopPayload::team, STRINGS, WorkshopPayload::tried,
            ByteBufCodecs.VAR_INT, WorkshopPayload::total, INTS, WorkshopPayload::costs,
            Outcome.CODEC, WorkshopPayload::outcome, WorkshopPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
