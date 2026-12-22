package io.github.yanney.cobblemonalchemy.client;

import com.cobblemon.mod.common.client.gui.summary.widgets.ModelWidget;
import io.github.yanney.cobblemonalchemy.network.CancelPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * L'annonce d'une annulation, en grand et sans cadre : le Pokémon apparaît, « ANNULÉ » tombe dessus comme un coup de tampon
 * et il devient une ombre. Les têtes des joueurs qui l'ont perdu sont dessous.
 */
final class CancelBanner {
    private static final int SIZE = 72, TOP = 26, STAMP = 16, END = 75;
    private static final Deque<CancelPayload> WAITING = new ArrayDeque<>();
    private static CancelPayload current;
    private static ModelWidget model;
    private static int age;

    private CancelBanner() {}

    static void add(CancelPayload payload) {
        WAITING.add(payload);
    }

    static void clear() {
        WAITING.clear();
        current = null;
        model = null;
    }

    static void tick() {
        if (current != null && ++age >= END) current = null;
        if (current == null) {
            current = WAITING.poll();
            if (current == null) return;
            age = 0;
            model = PokemonModels.create(current.species(), null, SIZE, SIZE, 2.2f);
        }
        if (age == STAMP && ClientGameState.hudVisible) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ANVIL_LAND, 0.8f, 0.5f));
        }
    }

    static void render(GuiGraphics g, float partialTick) {
        if (current == null || !ClientGameState.hudVisible) return;
        Font font = Minecraft.getInstance().font;
        int cx = g.guiWidth() / 2;
        boolean stamped = age >= STAMP;
        // Le texte déjà en attente doit partir avant qu'on change la couleur, sinon il devient noir lui aussi.
        g.flush();
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);
        if (stamped) g.setColor(0.08f, 0.05f, 0.04f, 1);
        PokemonModels.draw(model, g, cx - SIZE / 2, TOP, 0, partialTick);
        g.setColor(1, 1, 1, 1);
        // Les gros modèles ont beaucoup de profondeur : le texte passe loin devant.
        g.pose().translate(0, 0, 1500);
        scaled(g, font, PokemonModels.speciesName(current.species()).getString(), cx, TOP - 18, 2, FairGui.CREAM);
        if (stamped) {
            // Le tampon arrive de près et s'écrase en trois images.
            float scale = Math.max(3, 6 - (age - STAMP + partialTick));
            scaled(g, font, Component.translatable("cancel.cobblemonalchemy.stamp").getString(), cx, TOP + SIZE / 2, scale, FairGui.RED);
            int x = cx - current.losers().size() * 11 + 2;
            for (String name : current.losers()) {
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
