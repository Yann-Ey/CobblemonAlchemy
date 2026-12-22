package io.github.yanney.cobblemonalchemy.client;

import com.cobblemon.mod.common.client.CobblemonClient;
import io.github.yanney.cobblemonalchemy.network.HudPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Petit tableau de partie en bas à droite : temps, éléments et équipe de chaque joueur, rappel des touches. */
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
        int h = 14 + rows * 10 + 14;
        int x = g.guiWidth() - W - 4, y = g.guiHeight() - h - 4;
        box(g, x, y, W, h);
        g.drawString(font, Component.literal("ATELIER").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), x + 4, y + 4, 0xFFFFFFFF);
        String time = String.format("⌚ %d:%02d", hud.secondsLeft() / 60, hud.secondsLeft() % 60);
        g.drawString(font, time, x + W - 4 - font.width(time), y + 4, hud.secondsLeft() <= 60 ? 0xFFFF5555 : 0xFFFFFFFF);
        g.fill(x + 3, y + 13, x + W - 3, y + 14, 0x40FFFFFF);
        String me = mc.player.getGameProfile().getName();
        int ry = y + 16;
        for (HudPayload.Row r : hud.rows().subList(0, rows)) {
            if (r.name().equals(me)) g.fill(x + 2, ry - 1, x + W - 2, ry + 9, 0x30FFFFFF);
            g.drawString(font, font.plainSubstrByWidth(r.name(), 62), x + 5, ry, 0xFFFFFFFF);
            Component stats = Component.literal("✦" + r.elements()).withStyle(ChatFormatting.AQUA)
                    .append(Component.literal(" " + r.team() + "/6").withStyle(ChatFormatting.GOLD));
            g.drawString(font, stats, x + W - 4 - font.width(stats), ry, 0xFFFFFFFF);
            ry += 10;
        }
        g.fill(x + 3, ry + 1, x + W - 3, ry + 2, 0x40FFFFFF);
        Component keys = Component.translatable("hud.cobblemonalchemy.keys", CobblemonAlchemyClient.WORKSHOP_KEY.getTranslatedKeyMessage(),
                CobblemonAlchemyClient.SCAN_KEY.getTranslatedKeyMessage()).withStyle(ChatFormatting.GRAY);
        g.drawString(font, keys, x + 4, ry + 4, 0xFFFFFFFF);
    }

    /** Fond d'infobulle Minecraft : rectangle sombre et liseré dégradé. */
    private static void box(GuiGraphics g, int x, int y, int w, int h) {
        int bg = 0xE0100010, top = 0x5040C0FF, bottom = 0x50206090;
        g.fill(x + 1, y, x + w - 1, y + 1, bg);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, bg);
        g.fill(x, y + 1, x + w, y + h - 1, bg);
        g.fillGradient(x + 1, y + 1, x + 2, y + h - 1, top, bottom);
        g.fillGradient(x + w - 2, y + 1, x + w - 1, y + h - 1, top, bottom);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, top);
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, bottom);
    }
}
