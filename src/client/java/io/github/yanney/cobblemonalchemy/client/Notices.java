package io.github.yanney.cobblemonalchemy.client;

import io.github.yanney.cobblemonalchemy.client.FairGui.Sprite;
import io.github.yanney.cobblemonalchemy.network.NoticePayload;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/** Petites notifications à droite de l'écran : une image, deux ou trois mots, aucun cadre. */
final class Notices {
    private static final int MAX = 4, SLIDE_MS = 200, LIFE_MS = 5000;

    /** Le temps compte à partir du premier affichage : une notification reçue pendant une scène ou un combat attend la fin. */
    private static final class Shown {
        final NoticePayload notice;
        long since;

        Shown(NoticePayload notice) {
            this.notice = notice;
        }
    }

    private static final List<Shown> SHOWN = new ArrayList<>();

    private Notices() {}

    static void add(NoticePayload notice) {
        SHOWN.add(new Shown(notice));
        if (SHOWN.size() > MAX) SHOWN.remove(0);
    }

    static void clear() {
        SHOWN.clear();
    }

    static void render(GuiGraphics g, Font font) {
        long now = Util.getMillis();
        for (Shown s : SHOWN) if (s.since == 0) s.since = now;
        SHOWN.removeIf(s -> now - s.since > LIFE_MS);
        // Sous les notifications de Minecraft et de Cobblemon.
        int y = g.guiHeight() * 40 / 100;
        for (Shown s : SHOWN) {
            long age = now - s.since, left = LIFE_MS - age;
            float in = Math.min(1, Math.min(age, left) / (float) SLIDE_MS);
            String text = s.notice.text().getString();
            var color = s.notice.text().getStyle().getColor();
            int width = font.width(text) + 24;
            int x = g.guiWidth() - 6 - font.width(text) + Math.round((1 - in) * width);
            FairGui.text(g, font, text, x, y, color == null ? FairGui.CREAM : 0xFF000000 | color.getValue());
            if (s.notice.icon() == NoticePayload.FACE) {
                FairGui.face(g, s.notice.player(), x - 15, y - 1, 1);
            } else {
                Sprite icon = s.notice.icon() == NoticePayload.BALL ? Sprite.BALL : Sprite.STAR;
                FairGui.sprite(g, icon, x - 4 - icon.w, y + 4 - icon.h / 2);
            }
            y += 17;
        }
    }
}
