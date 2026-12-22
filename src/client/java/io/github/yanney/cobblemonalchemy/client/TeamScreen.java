package io.github.yanney.cobblemonalchemy.client;

import com.cobblemon.mod.common.client.gui.summary.widgets.ModelWidget;
import io.github.yanney.cobblemonalchemy.client.FairGui.Sprite;
import io.github.yanney.cobblemonalchemy.network.ChoiceActionPayload;
import io.github.yanney.cobblemonalchemy.network.ChoicePayload;
import io.github.yanney.cobblemonalchemy.network.ChoicePayload.Mon;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Choix des six Pokémon du combat final : tous ceux de la partie sur le stand, l'équipe choisie sur le comptoir,
 * dans l'ordre d'entrée au combat. Chaque clic part au serveur, qui décide de la fin.
 */
public class TeamScreen extends Screen {
    private static final int CELL_W = 52, CELL_H = 52, MODEL = 36, SLOT = 30, SIGN_H = 28, COUNTER_H = 46;
    /** Sous ce nombre de secondes, le temps restant passe au rouge. */
    private static final int HURRY = 10;

    private ChoicePayload data;
    private final List<UUID> team = new ArrayList<>();
    private final Map<UUID, ModelWidget> big = new HashMap<>(), small = new HashMap<>();
    private FairButton readyButton;
    private boolean sent;
    private int scroll;
    private int age;

    // Disposition (calculée dans init)
    private int x, y, w, h, cols, visibleRows, gridX, gridY, slotsX;

    public TeamScreen(ChoicePayload data) {
        super(Component.translatable("choice.cobblemonalchemy.title"));
        this.data = data;
        this.sent = data.ready();
    }

    /** Une fois par seconde : ouvre l'écran, le met à jour, ou le ferme quand le choix est fini. */
    static void onPayload(Minecraft mc, ChoicePayload payload) {
        TeamScreen open = mc.screen instanceof TeamScreen s ? s : null;
        if (payload.mons().isEmpty()) {
            if (open != null) mc.setScreen(null);
        } else if (open == null) {
            if (mc.player != null) mc.player.closeContainer();
            mc.setScreen(new TeamScreen(payload));
        } else {
            open.data = payload;
            open.sent = payload.ready();
            if (payload.seconds() <= HURRY && !open.sent) open.sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1f);
        }
    }

    @Override
    protected void init() {
        w = Math.min(394, width - 8);
        cols = (w - 24) / CELL_W;
        int rows = rows(), fit = Math.max(1, (height - SIGN_H - COUNTER_H - 26) / CELL_H);
        visibleRows = Math.min(rows, fit);
        h = SIGN_H + 18 + visibleRows * CELL_H + COUNTER_H;
        x = (width - w) / 2;
        y = Math.max(2, (height - h) / 2);
        gridX = x + (w - cols * CELL_W) / 2;
        gridY = y + SIGN_H + 14;
        slotsX = x + 10;
        int bx = slotsX + ChoicePayload.TEAM * (SLOT + 4) + 6;
        readyButton = addRenderableWidget(new FairButton(bx, counterY() + 11, x + w - 10 - bx, 25,
                Component.translatable("choice.cobblemonalchemy.ready"), b -> ready(), FairButton.Look.CLOTH));
        scroll = Mth.clamp(scroll, 0, maxScroll());
    }

    private int rows() {
        return (data.mons().size() + cols - 1) / cols;
    }

    private int maxScroll() {
        return Math.max(0, rows() - visibleRows);
    }

    private int counterY() {
        return y + h - COUNTER_H;
    }

    // ---------------------------------------------------------------- choix

    private void ready() {
        if (team.size() < ChoicePayload.TEAM || sent) return;
        sent = true;
        send();
        sound(SoundEvents.PLAYER_LEVELUP, 1.4f);
    }

    private void send() {
        ClientPlayNetworking.send(new ChoiceActionPayload(List.copyOf(team), sent));
    }

    private void toggle(Mon mon) {
        if (sent) return;
        if (team.remove(mon.id())) {
            sound(SoundEvents.UI_BUTTON_CLICK.value(), 0.8f);
        } else if (team.size() < ChoicePayload.TEAM) {
            team.add(mon.id());
            sound(SoundEvents.NOTE_BLOCK_PLING.value(), 0.7f + team.size() * 0.12f);
        } else {
            sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.6f);
            return;
        }
        send();
    }

    private void sound(SoundEvent sound, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, 0.6f));
    }

    private Mon mon(UUID id) {
        for (Mon m : data.mons()) if (m.id().equals(id)) return m;
        return null;
    }

    /** Le Pokémon sous la souris, sur le stand ou sur le comptoir. */
    private Mon at(double mouseX, double mouseY) {
        for (int i = 0; i < team.size(); i++) {
            if (inside(mouseX, mouseY, slotsX + i * (SLOT + 4), counterY() + 8, SLOT, SLOT)) return mon(team.get(i));
        }
        for (int i = scroll * cols; i < Math.min(data.mons().size(), (scroll + visibleRows) * cols); i++) {
            if (inside(mouseX, mouseY, cellX(i), cellY(i), CELL_W - 2, CELL_H - 2)) return data.mons().get(i);
        }
        return null;
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private int cellX(int i) {
        return gridX + i % cols * CELL_W + 1;
    }

    private int cellY(int i) {
        return gridY + (i / cols - scroll) * CELL_H + 1;
    }

    // ---------------------------------------------------------------- dessin

    @Override
    public void tick() {
        age++;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        readyButton.active = team.size() == ChoicePayload.TEAM && !sent;
        readyButton.visible = readyButton.active;
        FairGui.shadow(g, x, y + SIGN_H, w, h - SIGN_H);
        FairGui.board(g, x + 4, y + SIGN_H, w - 8, h - SIGN_H - 4, false);
        drawSign(g);
        Mon hovered = at(mouseX, mouseY);
        for (int i = scroll * cols; i < Math.min(data.mons().size(), (scroll + visibleRows) * cols); i++) {
            drawCell(g, data.mons().get(i), cellX(i), cellY(i), data.mons().get(i) == hovered, partialTick);
        }
        drawScrollBar(g);
        drawCounter(g, partialTick);
        for (var c : children()) if (c instanceof Renderable r) r.render(g, mouseX, mouseY, partialTick);
        if (hovered != null) FairGui.tooltip(g, font, Component.literal(hovered.name()), null, mouseX, mouseY);
    }

    private void drawSign(GuiGraphics g) {
        String title = getTitle().getString();
        int sw = font.width(title) * 2 + 24, sx = x + (w - sw) / 2;
        FairGui.board(g, sx, y, sw, SIGN_H, true);
        g.pose().pushPose();
        g.pose().translate(sx + 12, y + 7, 0);
        g.pose().scale(2, 2, 1);
        FairGui.text(g, font, title, 0, 0, FairGui.YELLOW);
        g.pose().popPose();
        FairGui.sprite(g, Sprite.MASCOT, sx - 26, y + 1);
        String clock = GameHud.clock(data.seconds());
        int color = data.seconds() <= HURRY ? FairGui.RED : FairGui.CREAM;
        g.pose().pushPose();
        g.pose().translate(sx + sw + 10, y + 8, 0);
        g.pose().scale(2, 2, 1);
        FairGui.text(g, font, clock, 0, 0, color);
        g.pose().popPose();
    }

    private void drawCell(GuiGraphics g, Mon mon, int cx, int cy, boolean hover, float partialTick) {
        int rank = team.indexOf(mon.id()), cw = CELL_W - 2, ch = CELL_H - 2;
        // Fiche dorée une fois choisi, claire au survol.
        int color = rank >= 0 ? 0xFFF0C860 : hover && !sent ? 0xFFFFF3D2 : FairGui.PAPER;
        FairGui.paper(g, cx, cy, cw, ch - 1, color, FairGui.shade(color, .7f));
        ModelWidget model = big.computeIfAbsent(mon.id(), id -> PokemonModels.create(mon.species(), mon.aspects(), MODEL, MODEL, 1.05f));
        PokemonModels.draw(model, g, cx + (cw - MODEL) / 2, cy + 2, hover ? age + partialTick : 0, partialTick);
        overlay(g, () -> {
            String name = font.plainSubstrByWidth(mon.name(), cw - 2);
            FairGui.centered(g, font, name, cx + cw / 2, cy + ch - 13, WorkshopScreen.RARITY_COLORS[Mth.clamp(mon.rarity(), 0, 2)]);
            if (mon.aspects().contains("shiny")) FairGui.sprite(g, Sprite.SPARKLE, cx + cw - 14, cy + 2);
            if (rank >= 0) FairGui.text(g, font, String.valueOf(rank + 1), cx + 4, cy + 4, FairGui.YELLOW);
        });
    }

    private void drawCounter(GuiGraphics g, float partialTick) {
        int cy = counterY();
        FairGui.board(g, x, cy, w, COUNTER_H, true);
        for (int i = 0; i < ChoicePayload.TEAM; i++) {
            int sx = slotsX + i * (SLOT + 4), sy = cy + 8;
            g.fill(sx, sy, sx + SLOT, sy + SLOT, FairGui.INK);
            g.fill(sx + 1, sy + 1, sx + SLOT - 1, sy + SLOT - 1, i < team.size() ? 0xFFF0C860 : 0xFF3A2516);
            Mon mon = i < team.size() ? mon(team.get(i)) : null;
            if (mon != null) {
                ModelWidget model = small.computeIfAbsent(mon.id(), id ->
                        PokemonModels.create(mon.species(), mon.aspects(), SLOT - 2, SLOT - 2, 0.8f));
                PokemonModels.draw(model, g, sx + 1, sy + 1, 0, partialTick);
            }
            int number = i + 1;
            overlay(g, () -> FairGui.text(g, font, String.valueOf(number), sx + 3, sy + SLOT - 9,
                    mon == null ? 0xFFB08A60 : FairGui.YELLOW));
        }
        if (readyButton.visible) return;
        // À la place du bouton : ce qu'il reste à faire.
        var lines = font.split(Component.translatable(sent ? "choice.cobblemonalchemy.waiting" : "choice.cobblemonalchemy.pick"), readyButton.getWidth());
        int ty = cy + COUNTER_H / 2 - lines.size() * 5;
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, lines.get(i), readyButton.getX() + (readyButton.getWidth() - font.width(lines.get(i))) / 2, ty + i * 10, FairGui.CREAM, false);
        }
    }

    /** Au-dessus des modèles 3D, qui dépassent en profondeur. */
    private static void overlay(GuiGraphics g, Runnable draw) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 250);
        draw.run();
        g.pose().popPose();
    }

    private void drawScrollBar(GuiGraphics g) {
        if (maxScroll() == 0) return;
        int track = visibleRows * CELL_H, bx = x + w - 11, knob = track * visibleRows / rows();
        int ky = gridY + (track - knob) * scroll / maxScroll();
        g.fill(bx, gridY, bx + 3, gridY + track, 0xFF3A2516);
        g.fill(bx, ky, bx + 3, ky + knob, FairGui.PAPER);
    }

    // ---------------------------------------------------------------- souris

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        Mon mon = button == 0 ? at(mouseX, mouseY) : null;
        if (mon == null) return super.mouseClicked(mouseX, mouseY, button);
        toggle(mon);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Mth.clamp(scroll - (int) Math.signum(scrollY), 0, maxScroll());
        return true;
    }

    /** Le serveur rouvrirait l'écran une seconde plus tard. */
    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
