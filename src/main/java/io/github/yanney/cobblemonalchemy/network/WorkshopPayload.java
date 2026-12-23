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
 * @param lock     Pokémon protégé par le cadenas, {@link #LOCK_FREE} s'il reste à poser, {@link #LOCK_OFF} s'il est coupé
 * @param steal    joker de vol : StealJoker.OFF, READY ou ARMED
 */
public record WorkshopPayload(List<Entry> elements, List<Entry> team, List<String> tried, int total, List<Integer> costs,
                              String lock, int steal, Outcome outcome) implements CustomPacketPayload {
    public static final String LOCK_FREE = "", LOCK_OFF = "-";

    public record Entry(String id, String name, String icon) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Entry::id, ByteBufCodecs.STRING_UTF8, Entry::name,
                ByteBufCodecs.STRING_UTF8, Entry::icon, Entry::new);
    }

    /** {@code kind} : ordinal de Workshop.Kind, -1 pour ouvrir l'atelier, -2 pour seulement le mettre à jour, -3 pour le fermer. */
    public record Outcome(int kind, String id, String name, int rarity, String message) {
        public static final Outcome NONE = new Outcome(-1, "", "", 0, "");
        public static final Outcome REFRESH = new Outcome(-2, "", "", 0, "");
        public static final Outcome CLOSE = new Outcome(-3, "", "", 0, "");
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
    public static final StreamCodec<RegistryFriendlyByteBuf, WorkshopPayload> CODEC = StreamCodec.of((buf, p) -> {
        ENTRIES.encode(buf, p.elements);
        ENTRIES.encode(buf, p.team);
        STRINGS.encode(buf, p.tried);
        buf.writeVarInt(p.total);
        INTS.encode(buf, p.costs);
        buf.writeUtf(p.lock);
        buf.writeVarInt(p.steal);
        Outcome.CODEC.encode(buf, p.outcome);
    }, buf -> new WorkshopPayload(ENTRIES.decode(buf), ENTRIES.decode(buf), STRINGS.decode(buf), buf.readVarInt(),
            INTS.decode(buf), buf.readUtf(), buf.readVarInt(), Outcome.CODEC.decode(buf)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
