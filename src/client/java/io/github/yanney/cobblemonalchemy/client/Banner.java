package io.github.yanney.cobblemonalchemy.client;

import com.cobblemon.mod.common.client.gui.summary.widgets.ModelWidget;
import io.github.yanney.cobblemonalchemy.network.CancelPayload;
import io.github.yanney.cobblemonalchemy.network.HintPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * Les annonces en grand, sans cadre, avec la silhouette d'un Pokémon :
 * <ul>
 *   <li>annulation : le Pokémon apparaît, « ANNULÉ » tombe dessus comme un coup de tampon et il devient une ombre ;
 *   dessous, les têtes des joueurs qui l'ont perdu ;</li>
 *   <li>indice : la silhouette d'un Pokémon adverse, avec la tête de son propriétaire.</li>
 * </ul>
 */
final class Banner {
    private static final int SIZE = 72, TOP = 26, STAMP = 16, END = 75, HINT_END = 120;

    /** {@code hint} : silhouette à deviner, sinon une annulation. */
    private record Item(String species, List<String> players, boolean hint) {}

    private static final Deque<Item> WAITING = new ArrayDeque<>();
    private static Item current;
    private static ModelWidget model;
    private static int age;

    private Banner() {}

    static void cancelled(CancelPayload payload) {
        WAITING.add(new Item(payload.species(), payload.losers(), false));
    }

    static void hint(HintPayload payload) {
        WAITING.add(new Item(payload.species(), List.of(payload.owner()), true));
    }

    static void clear() {
        WAITING.clear();
        current = null;
        model = null;
    }

    static void tick() {
        if (current != null && ++age >= (current.hint ? HINT_END : END)) current = null;
        if (current == null) {
            current = WAITING.poll();
            if (current == null) return;
            age = 0;
            model = PokemonModels.create(current.species, null, SIZE, SIZE, 2.2f);
        }
        if (!ClientGameState.hudVisible) return;
        if (current.hint && age == 0) sound(SoundEvents.UI_TOAST_IN, 0.7f, 1f);
        if (!current.hint && age == STAMP) sound(SoundEvents.ANVIL_LAND, 0.8f, 0.5f);
    }

    private static void sound(SoundEvent event, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, volume));
    }

    static void render(GuiGraphics g, float partialTick) {
        if (current == null || !ClientGameState.hudVisible) return;
        // Dans l'atelier, l'indice est déjà épinglé sur la table.
        if (current.hint && Minecraft.getInstance().screen instanceof WorkshopScreen) return;
        Font font = Minecraft.getInstance().font;
        int cx = g.guiWidth() / 2;
        boolean stamped = !current.hint && age >= STAMP;
        // Le texte déjà en attente doit partir avant qu'on change la couleur, sinon il devient noir lui aussi.
        g.flush();
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);
        if (stamped || current.hint) g.setColor(0.08f, 0.05f, 0.04f, 1);
        PokemonModels.draw(model, g, cx - SIZE / 2, TOP, 0, partialTick);
        g.setColor(1, 1, 1, 1);
        // Les gros modèles ont beaucoup de profondeur : le texte passe loin devant.
        g.pose().translate(0, 0, 1500);
        scaled(g, font, current.hint ? Component.translatable("hint.cobblemonalchemy.title").getString()
                : PokemonModels.speciesName(current.species).getString(), cx, TOP - 18, 2, current.hint ? FairGui.YELLOW : FairGui.CREAM);
        if (current.hint) {
            String owner = current.players.getFirst();
            String text = Component.translatable("hint.cobblemonalchemy.owner", owner).getString();
            int x = cx - (font.width(text) + 14) / 2;
            FairGui.face(g, owner, x, TOP + SIZE + 2, 1);
            FairGui.text(g, font, text, x + 14, TOP + SIZE + 3, FairGui.CREAM);
        }
        if (stamped) {
            // Le tampon arrive de près et s'écrase en trois images.
            float scale = Math.max(3, 6 - (age - STAMP + partialTick));
            scaled(g, font, Component.translatable("cancel.cobblemonalchemy.stamp").getString(), cx, TOP + SIZE / 2, scale, FairGui.RED);
            int x = cx - current.players.size() * 11 + 2;
            for (String name : current.players) {
                FairGui.face(g, name, x, TOP + SIZE + 2, 2);
                x += 22;
            }
        }
        g.pose().popPose();
    }

    private static void scaled(GuiGraphics g, Font font, String text, int cx, int y, float scale, int color) {
        g.pose().pushPose();
        g.pose().translate(cx, y, 0);
        g.pose().scale(scale, scale, 1);
        FairGui.centered(g, font, text, 0, scale > 2 ? -4 : 0, color);
        g.pose().popPose();
    }
}
