package io.github.yanney.cobblemonalchemy.client;

import com.cobblemon.mod.common.client.CobblemonClient;
import io.github.yanney.cobblemonalchemy.alchemy.RecipeBook;
import io.github.yanney.cobblemonalchemy.network.HudPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Affichage en jeu, sans panneau (choix de Yann) : l'heure, puis la tête de chaque joueur et ses éléments. Touche H pour le cacher. */
final class GameHud {
    private static final int MARGIN = 6, HEAD = 10, LINE = 13, MAX_ROWS = 6;

    private GameHud() {}

    static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        // L'atelier dessine lui-même les annonces et les scènes, par-dessus la table.
        if (!(mc.screen instanceof WorkshopScreen)) {
            if (!mc.options.hideGui && !Scenes.playing()) Banner.render(g, delta.getGameTimeDeltaPartialTick(false));
            Scenes.render(g);
        }
        HudPayload hud = ClientGameState.hud;
        // En combat, Cobblemon affiche son journal au même endroit : on lui laisse la place.
        if (hud == null || !ClientGameState.hudVisible || mc.options.hideGui || mc.player == null
                || Scenes.playing() || CobblemonClient.INSTANCE.getBattle() != null) return;
        Notices.render(g, mc.font);
        int right = g.guiWidth() - MARGIN, rows = Math.min(hud.rows().size(), MAX_ROWS);
        int y = g.guiHeight() - MARGIN - HEAD - (rows - 1) * LINE;
        String time = clock(hud.secondsLeft());
        FairGui.text(g, mc.font, time, right - mc.font.width(time), y - LINE, hud.secondsLeft() <= 60 ? FairGui.RED : FairGui.CREAM);

        int total = RecipeBook.get().ids().size(), widest = 0;
        for (HudPayload.Row r : hud.rows().subList(0, rows)) widest = Math.max(widest, mc.font.width(score(r, total)));
        String me = mc.player.getGameProfile().getName();
        for (HudPayload.Row r : hud.rows().subList(0, rows)) {
            int x = right - widest - 5 - HEAD;
            FairGui.face(g, r.name(), x, y - 1, 1);
            FairGui.text(g, mc.font, score(r, total), x + HEAD + 5, y, r.name().equals(me) ? FairGui.YELLOW : FairGui.CREAM);
            y += LINE;
        }
    }

    private static String score(HudPayload.Row row, int total) {
        return row.elements() + "/" + total;
    }

    static String clock(int seconds) {
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }
}
