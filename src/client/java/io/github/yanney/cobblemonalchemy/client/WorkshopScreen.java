package io.github.yanney.cobblemonalchemy.client;

import com.cobblemon.mod.common.client.gui.summary.widgets.ModelWidget;
import io.github.yanney.cobblemonalchemy.alchemy.RecipeBook;
import io.github.yanney.cobblemonalchemy.alchemy.Workshop;
import io.github.yanney.cobblemonalchemy.network.WorkshopActionPayload;
import io.github.yanney.cobblemonalchemy.network.WorkshopPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * L'atelier : à gauche les éléments découverts, à droite la combinaison en cours et l'équipe.
 * Deux clics suffisent : le premier ingrédient, puis le second, et la combinaison part au serveur.
 */
final class WorkshopScreen extends Screen {
    private static final int W = 316, H = 200;
    private static final int LIST_W = 172, CHIP_H = 20, COLS = 2, ROWS = 7;
    private static final int CHIP_W = (LIST_W - 8) / COLS;
    /** Durée du suspense (couleur de la rareté, puis le Pokémon) et délai avant de rendre la main au joueur. */
    private static final int SUSPENSE = 16, CLOSE_AFTER = 55;
    private static final int[] RARITY_COLORS = {0xFF58B368, 0xFF3D8BFF, 0xFFC060FF};
    private static final Workshop.Kind[] KINDS = Workshop.Kind.values();

    private WorkshopPayload data;
    private Set<String> tried;
    private String first;
    /** Dernière paire envoyée, gardée dans les cases pendant qu'on lit le résultat. */
    private WorkshopPayload.Entry sentA, sentB;
    private boolean waiting;
    private int scroll;
    private int age;
    private int outcomeAge;
    private String lastElement = "";
    private EditBox search;
    private String searchText = "";
    private int left, top;
    private ModelWidget resultModel;
    private final Map<String, ModelWidget> teamModels = new HashMap<>();

    WorkshopScreen(WorkshopPayload data) {
        super(Component.translatable("workshop.cobblemonalchemy.title"));
        accept(data);
    }

    /** Nouvel état envoyé par le serveur (ouverture, ou résultat d'une combinaison). */
    void update(WorkshopPayload payload) {
        accept(payload);
        waiting = false;
        first = null;
        Workshop.Kind kind = kind();
        if (kind == null) return;
        switch (kind) {
            case ELEMENT -> {
                sound(SoundEvents.PLAYER_LEVELUP, 1.6f);
                lastElement = payload.outcome().id();
                scroll = maxScroll();
            }
            case POKEMON, EVOLUTION -> sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.2f);
            case ALREADY_KNOWN -> sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.2f);
            default -> sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7f);
        }
    }

    private void accept(WorkshopPayload payload) {
        data = payload;
        tried = new HashSet<>(payload.tried());
        outcomeAge = 0;
        resultModel = null;
        Workshop.Kind kind = kind();
        if (kind == Workshop.Kind.POKEMON || kind == Workshop.Kind.EVOLUTION) {
            resultModel = PokemonModels.create(payload.outcome().id(), null, 76, 58, 2.0f);
        }
        teamModels.clear();
        for (WorkshopPayload.Entry e : payload.team()) {
            ModelWidget model = PokemonModels.create(e.icon(), null, 18, 18, 0.55f);
            if (model != null) teamModels.put(e.id(), model);
        }
    }

    private Workshop.Kind kind() {
        int k = data.outcome().kind();
        return k < 0 || k >= KINDS.length ? null : KINDS[k];
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        search = new EditBox(font, left + 8, top + 21, LIST_W - 8, 12, Component.translatable("workshop.cobblemonalchemy.search"));
        search.setHint(Component.translatable("workshop.cobblemonalchemy.search"));
        search.setMaxLength(24);
        search.setValue(searchText);
        search.setResponder(s -> {
            searchText = s;
            scroll = 0;
        });
        addRenderableWidget(search);
    }

    @Override
    public void tick() {
        age++;
        outcomeAge++;
        // Le Pokémon est apparu devant le joueur : on lui rend la main pour qu'il l'attrape.
        if (kind() == Workshop.Kind.POKEMON && outcomeAge > CLOSE_AFTER && first == null) onClose();
    }

    // ---------------------------------------------------------------- liste des éléments

    private static String plain(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").replace("Œ", "OE").toLowerCase(Locale.ROOT);
    }

    private List<WorkshopPayload.Entry> visible() {
        if (searchText.isBlank()) return data.elements();
        List<WorkshopPayload.Entry> list = new ArrayList<>();
        for (WorkshopPayload.Entry e : data.elements()) if (plain(e.name()).contains(plain(searchText.trim()))) list.add(e);
        return list;
    }

    private int maxScroll() {
        return Math.max(0, (visible().size() + COLS - 1) / COLS - ROWS);
    }

    private int listTop() {
        return top + 37;
    }

    private WorkshopPayload.Entry entryAt(double mx, double my) {
        int col = Mth.floor((mx - left - 8) / CHIP_W), row = Mth.floor((my - listTop()) / CHIP_H);
        if (col >= 0 && col < COLS && row >= 0 && row < ROWS) {
            int index = (scroll + row) * COLS + col;
            List<WorkshopPayload.Entry> list = visible();
            if (index < list.size()) return list.get(index);
        }
        for (int i = 0; i < data.team().size(); i++) {
            int x = teamX(i), y = teamY();
            if (mx >= x && mx < x + 18 && my >= y && my < y + 18) return data.team().get(i);
        }
        return null;
    }

    private int teamX(int i) {
        return left + LIST_W + 16 + i * 20;
    }

    private int teamY() {
        return top + H - 28;
    }

    private WorkshopPayload.Entry byId(String id) {
        for (WorkshopPayload.Entry e : data.elements()) if (e.id().equals(id)) return e;
        for (WorkshopPayload.Entry e : data.team()) if (e.id().equals(id)) return e;
        return null;
    }

    // ---------------------------------------------------------------- dessin

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        McGui.panel(g, left, top, W, H);
        McGui.pokeHeader(g, left + 4, top + 4, W - 8);
        g.drawString(font, title, left + 18, top + 6, 0xFFFFFFFF);
        String count = data.elements().size() + " / " + data.total();
        g.drawString(font, count, left + W - 8 - font.width(count), top + 6, 0xFFFFE0A0);
        search.render(g, mouseX, mouseY, partialTick);

        WorkshopPayload.Entry hovered = entryAt(mouseX, mouseY);
        List<WorkshopPayload.Entry> list = visible();
        scroll = Mth.clamp(scroll, 0, maxScroll());
        for (int i = 0; i < COLS * ROWS; i++) {
            int index = scroll * COLS + i;
            if (index >= list.size()) break;
            chip(g, list.get(index), left + 8 + (i % COLS) * CHIP_W, listTop() + (i / COLS) * CHIP_H, hovered);
        }
        if (maxScroll() > 0) {
            int track = ROWS * CHIP_H, bar = Math.max(12, track * ROWS / (ROWS + maxScroll()));
            int y = listTop() + (track - bar) * scroll / maxScroll();
            g.fill(left + 8 + COLS * CHIP_W, listTop(), left + 11 + COLS * CHIP_W, listTop() + track, McGui.SLOT_DARK);
            g.fill(left + 8 + COLS * CHIP_W, y, left + 11 + COLS * CHIP_W, y + bar, McGui.LIGHT);
        }

        bench(g, partialTick);
        for (int i = 0; i < 6; i++) {
            int x = teamX(i), y = teamY();
            WorkshopPayload.Entry e = i < data.team().size() ? data.team().get(i) : null;
            if (e != null && e.id().equals(first)) McGui.selectedSlot(g, x, y);
            else McGui.slot(g, x, y);
            if (e != null && !PokemonModels.draw(teamModels.get(e.id()), g, x, y, 0, partialTick)) {
                g.drawString(font, e.name().substring(0, 1), x + 6, y + 5, 0xFFFFFFFF);
            }
        }
        g.drawString(font, Component.translatable("workshop.cobblemonalchemy.team"), teamX(0), teamY() - 11, McGui.TEXT, false);
        if (hovered != null) g.renderTooltip(font, Component.literal(hovered.name()), mouseX, mouseY);
    }

    private void chip(GuiGraphics g, WorkshopPayload.Entry e, int x, int y, WorkshopPayload.Entry hovered) {
        boolean selected = e.id().equals(first);
        // Déjà essayé avec l'ingrédient choisi : grisé, pour ne pas refaire deux fois la même combinaison.
        boolean done = first != null && !selected && tried.contains(RecipeBook.pair(first, e.id()));
        int w = CHIP_W - 2, h = CHIP_H - 2;
        g.fill(x, y, x + w, y + h, selected ? McGui.GOLD : e.id().equals(lastElement) && (age / 6) % 2 == 0 && outcomeAge < 60
                ? 0xFF7CFF9A : McGui.OUTLINE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, done ? 0xFF6A6A6A : e == hovered ? 0xFFFFFFFF : 0xFFE4E4E4);
        g.renderItem(icon(e.icon()), x + 2, y + 1);
        String name = font.plainSubstrByWidth(e.name(), w - 22);
        g.drawString(font, name, x + 20, y + 5, done ? 0xFFA8A8A8 : McGui.TEXT, false);
    }

    /** Établi : ingrédient + ingrédient = résultat. */
    private void bench(GuiGraphics g, float partialTick) {
        int x = left + LIST_W + 14, y = top + 22, w = W - LIST_W - 22;
        McGui.inset(g, x, y, w, 134, 0xFF22252E);
        int cx = x + w / 2;
        boolean showSent = waiting || (first == null && kind() != null);
        slotOf(g, showSent ? sentA : first == null ? null : byId(first), cx - 34, y + 8);
        g.drawString(font, "+", cx - 2, y + 13, 0xFFFFFFFF);
        slotOf(g, showSent ? sentB : null, cx + 16, y + 8);
        WorkshopPayload.Outcome o = data.outcome();
        Workshop.Kind kind = kind();
        if (first != null || waiting || kind == null) {
            lines(g, Component.translatable(waiting ? "workshop.cobblemonalchemy.mixing" : first == null
                    ? "workshop.cobblemonalchemy.hint_first" : "workshop.cobblemonalchemy.hint_second"), cx, y + 46, w - 10, 0xFFB8C0D0);
            if (first == null && !waiting) costs(g, x + 6, y + 100);
            return;
        }
        switch (kind) {
            case ELEMENT, ALREADY_KNOWN -> {
                WorkshopPayload.Entry e = byId(o.id());
                float pop = 2f + (outcomeAge < 6 ? (6 - outcomeAge - partialTick) * 0.15f : 0);
                g.pose().pushPose();
                g.pose().translate(cx, y + 62, 0);
                g.pose().scale(pop, pop, 1);
                if (e != null) g.renderItem(icon(e.icon()), -8, -8);
                g.pose().popPose();
                centered(g, Component.literal(o.name()), cx, y + 88, 0xFFFFFFFF);
                centered(g, Component.translatable(kind == Workshop.Kind.ELEMENT ? "workshop.cobblemonalchemy.new"
                        : "workshop.cobblemonalchemy.known"), cx, y + 102, kind == Workshop.Kind.ELEMENT ? 0xFF7CFF9A : 0xFF9098A8);
            }
            case POKEMON, EVOLUTION -> {
                int color = RARITY_COLORS[Mth.clamp(o.rarity(), 0, 2)];
                if (outcomeAge < SUSPENSE) {
                    // La couleur dit toujours la vraie rareté, juste avant de montrer le Pokémon.
                    int r = 10 + outcomeAge + (outcomeAge / 2) % 2 * 4;
                    McGui.pokeball(g, cx, y + 64, r / 2 + 4);
                    g.renderOutline(cx - r - 8, y + 64 - r - 4, 2 * r + 16, 2 * r + 8, color);
                    return;
                }
                g.fillGradient(x + 2, y + 32, x + w - 2, y + 92, 0x00000000, (color & 0xFFFFFF) | 0x90000000);
                if (!PokemonModels.draw(resultModel, g, cx - 38, y + 32, age, partialTick)) centered(g, Component.literal("?"), cx, y + 60, color);
                centered(g, PokemonModels.speciesName(o.id()), cx, y + 96, color);
                lines(g, Component.translatable(kind == Workshop.Kind.POKEMON ? "workshop.cobblemonalchemy.catch"
                        : "workshop.cobblemonalchemy.evolved"), cx, y + 108, w - 8, 0xFFFFFFFF);
            }
            case REFUSED -> lines(g, Component.translatable(o.message()), cx, y + 54, w - 10, 0xFFFF7070);
            default -> lines(g, Component.translatable("workshop.cobblemonalchemy.nothing"), cx, y + 54, w - 10, 0xFF9098A8);
        }
    }

    private void costs(GuiGraphics g, int x, int y) {
        for (int i = 0; i < Math.min(3, data.costs().size()); i++) {
            Component text = Component.translatable("workshop.cobblemonalchemy.cost." + i, data.costs().get(i));
            g.drawString(font, text, x, y + i * 10, RARITY_COLORS[i] == 0xFF58B368 ? 0xFF8FE3A0 : RARITY_COLORS[i], false);
        }
    }

    private void slotOf(GuiGraphics g, WorkshopPayload.Entry e, int x, int y) {
        McGui.slot(g, x, y);
        if (e == null) return;
        if (!e.id().startsWith(Workshop.POKEMON_PREFIX)) g.renderItem(icon(e.icon()), x + 1, y + 1);
        else PokemonModels.draw(teamModels.get(e.id()), g, x, y, 0, 0);
    }

    private void centered(GuiGraphics g, Component text, int cx, int y, int color) {
        g.drawString(font, text, cx - font.width(text) / 2, y, color);
    }

    private void lines(GuiGraphics g, Component text, int cx, int y, int w, int color) {
        for (var line : font.split(text, w)) {
            g.drawString(font, line, cx - font.width(line) / 2, y, color);
            y += 10;
        }
    }

    private static ItemStack icon(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return new ItemStack(rl == null ? Items.PAPER : BuiltInRegistries.ITEM.getOptional(rl).orElse(Items.PAPER));
    }

    private void sound(SoundEvent event, float pitch) {
        if (minecraft != null) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, 0.5f));
    }

    // ---------------------------------------------------------------- souris et clavier

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        WorkshopPayload.Entry e = entryAt(mouseX, mouseY);
        if (e == null) return super.mouseClicked(mouseX, mouseY, button);
        setFocused(null);
        if (waiting) return true;
        sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.3f);
        if (button == 1 || (first != null && first.equals(e.id()) && e.id().startsWith(Workshop.POKEMON_PREFIX))) {
            first = null;
        } else if (first == null) {
            first = e.id();
        } else {
            waiting = true;
            sentA = byId(first);
            sentB = e;
            ClientPlayNetworking.send(new WorkshopActionPayload(WorkshopActionPayload.COMBINE, first, e.id()));
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Mth.clamp(scroll - (int) Math.signum(scrollY), 0, maxScroll());
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!search.isFocused() && CobblemonAlchemyClient.WORKSHOP_KEY.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
