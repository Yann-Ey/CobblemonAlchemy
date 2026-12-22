package io.github.yanney.cobblemonalchemy.client;

import com.cobblemon.mod.common.client.CobblemonClient;
import io.github.yanney.cobblemonalchemy.network.HudPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Petit tableau de partie en bas à droite : éléments et équipe de chaque joueur, rappel des touches. */
final class GameHud {
    private static final int W = 128;

    private GameHud() {}

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        HudPayload hud = ClientGameState.hud;
        // En combat, Cobblemon affiche son journal au même endroit : on lui laisse la place.
        if (hud == null || !ClientGameState.hudVisible || mc.options.hideGui || mc.player == null
                || CobblemonClient.INSTANCE.getBattle() != null) return;
        Font font = mc.font;
        int rows = Math.min(hud.rows().size(), 6);
        int h = rows * 11 + 16;
        int x = g.guiWidth() - W - 4, y = g.guiHeight() - h - 4;
        board(g, x, y, W, h);
        String me = mc.player.getGameProfile().getName();
        int ry = y + 5;
        for (HudPayload.Row r : hud.rows().subList(0, rows)) {
            g.drawString(font, font.plainSubstrByWidth(r.name(), 62), x + 6, ry, r.name().equals(me) ? 0xFFFFD27A : 0xFFF4E2BE);
            String found = String.valueOf(r.elements());
            g.drawString(font, found, x + W - 46 - font.width(found), ry, 0xFFB79A72);
            for (int i = 0; i < 6; i++) ball(g, x + W - 42 + i * 6, ry + 1, i < r.team());
            ry += 11;
        }
        Component keys = Component.translatable("hud.cobblemonalchemy.keys", CobblemonAlchemyClient.WORKSHOP_KEY.getTranslatedKeyMessage(),
                CobblemonAlchemyClient.SCAN_KEY.getTranslatedKeyMessage());
        g.drawString(font, keys, x + 6, ry, 0xFFB79A72);
    }

    /** Place dans l'équipe : une petite Poké Ball, ou un trou si elle est vide. */
    private static void ball(GuiGraphics g, int x, int y, boolean full) {
        g.fill(x, y + 1, x + 5, y + 4, 0xFF140C08);
        g.fill(x + 1, y, x + 4, y + 5, 0xFF140C08);
        if (!full) return;
        g.fill(x + 1, y + 1, x + 4, y + 2, McGui.POKE_RED);
        g.fill(x + 1, y + 3, x + 4, y + 4, 0xFFF0F0F0);
    }

    /** Petite planche clouée, dans le bois de la table de l'atelier. */
    private static void board(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF140C08);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xF03A2417);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0xFF8C623C);
        for (int nx : new int[] {x + 2, x + w - 4}) {
            for (int ny : new int[] {y + 3, y + h - 4}) g.fill(nx, ny, nx + 1, ny + 1, 0xFF9A9CA4);
        }
    }
}
