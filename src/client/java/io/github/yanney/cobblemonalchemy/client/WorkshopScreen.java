package io.github.yanney.cobblemonalchemy.client;

import com.cobblemon.mod.common.client.gui.summary.widgets.ModelWidget;
import io.github.yanney.cobblemonalchemy.CobblemonAlchemy;
import io.github.yanney.cobblemonalchemy.alchemy.RecipeBook;
import io.github.yanney.cobblemonalchemy.alchemy.Workshop;
import io.github.yanney.cobblemonalchemy.game.StealJoker;
import io.github.yanney.cobblemonalchemy.network.HintPayload;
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
import java.util.Random;
import java.util.Set;

/**
 * L'atelier, une table d'alchimiste : on sort les éléments du tiroir (à droite) et on les fait glisser l'un sur l'autre.
 * Cliquer marche aussi : le premier élément se pose dans le cercle, le second lance la combinaison.
 * Le décor vient de tools/art/workshop_table.py, qui utilise les mêmes positions.
 */
final class WorkshopScreen extends Screen {
    private static final ResourceLocation SHEET = CobblemonAlchemy.id("textures/gui/workshop.png");
    private static final int W = 384, H = 240;
    private static final int RING_X = 128, RING_Y = 80, RING_R = 48;
    private static final int DRAWER_X = 246, DRAWER_Y = 40, CELL = 18, COLS = 6, ROWS = 10;
    private static final int TEAM_X = 74, TEAM_Y = 200, TEAM_STEP = 18;
    /** Les huit badges de Kanto sur le rebord : ils s'allument à mesure qu'on découvre des éléments. */
    private static final int BADGE_X = 142, BADGE_Y = 3, BADGE_STEP = 13, BADGES = 8;
    /** Bois libre où l'on peut poser un élément (coin haut gauche de l'icône) ; la bande du bas reste au message. */
    private static final int MIN_X = 18, MAX_X = 220, MIN_Y = 18, MAX_Y = 150;
    /** Distance à laquelle deux icônes se touchent, et nombre d'éléments laissés sur la table. */
    private static final int TOUCH = 17, MAX_TOKENS = 14;
    /** Durée du suspense avant de montrer le Pokémon et délai avant de rendre la main au joueur. */
    private static final int SUSPENSE = 16, CLOSE_AFTER = 55;
    /** Recul de l'ombre d'un Pokémon, pour que le modèle passe toujours devant. */
    private static final int SHADOW_DEPTH = 100, SMALL_SHADOW_DEPTH = 20;
    /** Le cadenas attend à gauche de l'équipe ; on le fait glisser sur le Pokémon à protéger. */
    private static final int LOCK_X = 54, LOCK_Y = 201;
    /** Le joker de vol, à gauche du cadenas ; un clic l'arme ou le désarme. */
    private static final int JOKER_X = 35, JOKER_Y = 201;
    /** Le dernier indice reste épinglé en haut à droite de la table. */
    private static final int HINT_X = 206, HINT_Y = 20, HINT_SIZE = 28;
    private static final String PADLOCK = "cadenas";
    static final int[] RARITY_COLORS = {0xFF7FD88C, 0xFF6FB0FF, 0xFFD58BFF};
    private static final int CREAM = 0xFFF4E2BE, FADED = 0xFFB79A72, BRASS = 0xFFFFD27A, RED = 0xFFFF8A70;
    private static final Workshop.Kind[] KINDS = Workshop.Kind.values();

    /** Un élément posé sur la table ; il glisse vers sa cible au lieu de sauter. */
    private static final class Token {
        final WorkshopPayload.Entry entry;
        float x, y, oldX, oldY, toX, toY;

        Token(WorkshopPayload.Entry entry, float x, float y) {
            this.entry = entry;
            this.x = oldX = toX = x;
            this.y = oldY = toY = y;
        }

        void goTo(float nx, float ny) {
            toX = Mth.clamp(nx, MIN_X, MAX_X);
            toY = Mth.clamp(ny, MIN_Y, MAX_Y);
        }

        void tick() {
            oldX = x;
            oldY = y;
            x += (toX - x) * 0.45f;
            y += (toY - y) * 0.45f;
        }
    }

    private record Spark(float x, float y, float vx, float vy, int born, int color) {}

    /** La table reste comme on l'a laissée quand on referme l'atelier. */
    private static final List<Token> TABLE = new ArrayList<>();

    private WorkshopPayload data;
    private Set<String> tried;
    private final Random random = new Random();
    private final List<Spark> sparks = new ArrayList<>();
    /** Élément posé dans le cercle en cliquant. */
    private Token first;
    /** Ce que la souris tient, où elle l'a pris, et s'il vient de la table. */
    private WorkshopPayload.Entry held;
    private Token heldToken;
    private double pressX, pressY;
    private boolean moved;
    /** Paire partie au serveur, et l'endroit où elle s'est rencontrée. */
    private Token sentA, sentB;
    private float meetX, meetY;
    private boolean waiting;
    private int scroll;
    private int age;
    private int outcomeAge;
    private String lastElement = "";
    private EditBox search;
    private String searchText = "";
    private int left, top;
    private ModelWidget resultModel;
    private HintPayload hint;
    private ModelWidget hintModel;
    private final Map<String, ModelWidget> teamModels = new HashMap<>();

    WorkshopScreen(WorkshopPayload data) {
        super(Component.translatable("workshop.cobblemonalchemy.title"));
        accept(data);
        // Nouvelle partie : les éléments qu'on ne connaît plus quittent la table.
        TABLE.removeIf(t -> byId(t.entry.id()) == null);
    }

    /** Nouvel état envoyé par le serveur (ouverture, ou résultat d'une combinaison). */
    void update(WorkshopPayload payload) {
        int badgesBefore = earnedBadges();
        accept(payload);
        waiting = false;
        Workshop.Kind kind = kind();
        Token a = sentA, b = sentB;
        sentA = sentB = null;
        if (kind == null) return;
        switch (kind) {
            case ELEMENT, ALREADY_KNOWN -> {
                boolean fresh = kind == Workshop.Kind.ELEMENT;
                sound(fresh ? SoundEvents.PLAYER_LEVELUP : SoundEvents.ITEM_PICKUP, fresh ? 1.6f : 0.9f);
                WorkshopPayload.Entry made = byId(payload.outcome().id());
                if (made != null) drop(made, meetX, meetY);
                burst(meetX + 8, meetY + 8, fresh ? 18 : 6, fresh ? BRASS : CREAM);
                if (fresh) {
                    if (earnedBadges() > badgesBefore) sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.7f);
                    lastElement = payload.outcome().id();
                    scroll = maxScroll();
                }
            }
            case POKEMON, EVOLUTION -> {
                clearRing();
                sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.2f);
            }
            default -> {
                sound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7f);
                // Rien : les deux ingrédients se repoussent.
                bounce(a, -20);
                bounce(b, 20);
            }
        }
    }

    private void bounce(Token t, int dx) {
        if (t == null || t.entry.id().startsWith(Workshop.POKEMON_PREFIX)) return;
        drop(t.entry, meetX, meetY).goTo(meetX + dx, meetY + random.nextInt(13) - 6);
    }

    private void accept(WorkshopPayload payload) {
        data = payload;
        tried = new HashSet<>(payload.tried());
        outcomeAge = 0;
        resultModel = null;
        Workshop.Kind kind = kind();
        if (kind == Workshop.Kind.POKEMON || kind == Workshop.Kind.EVOLUTION) {
            resultModel = PokemonModels.create(payload.outcome().id(), null, 76, 70, 2.2f);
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

    private boolean showsPokemon() {
        return kind() == Workshop.Kind.POKEMON || kind() == Workshop.Kind.EVOLUTION;
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        search = new EditBox(font, left + DRAWER_X + 5, top + 25, 66, 9, Component.translatable("workshop.cobblemonalchemy.search"));
        search.setBordered(false);
        search.setTextColor(CREAM & 0xFFFFFF);
        search.setHint(Component.translatable("workshop.cobblemonalchemy.search").withColor(FADED & 0xFFFFFF));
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
        for (Token t : TABLE) t.tick();
        if (first != null) first.tick();
        if (sentA != null) sentA.tick();
        if (sentB != null) sentB.tick();
        sparks.removeIf(s -> age - s.born > 14);
        if (showsPokemon() && outcomeAge == SUSPENSE) {
            burst(RING_X, RING_Y, 26, rarityColor());
            if (kind() == Workshop.Kind.POKEMON) BrollMarks.created(PokemonModels.speciesName(data.outcome().id()));
        }
        // Le Pokémon est apparu devant le joueur : on lui rend la main pour qu'il l'attrape.
        if (kind() == Workshop.Kind.POKEMON && outcomeAge > CLOSE_AFTER && first == null && held == null) onClose();
    }

    // ---------------------------------------------------------------- tiroir, table et équipe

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

    /** Élément du tiroir sous la souris (coordonnées de la table). */
    private WorkshopPayload.Entry drawerAt(double x, double y) {
        int col = Mth.floor((x - DRAWER_X) / CELL), row = Mth.floor((y - DRAWER_Y) / CELL);
        if (col < 0 || col >= COLS || row < 0 || row >= ROWS) return null;
        int index = (scroll + row) * COLS + col;
        List<WorkshopPayload.Entry> list = visible();
        return index < list.size() ? list.get(index) : null;
    }

    private WorkshopPayload.Entry teamAt(double x, double y) {
        int i = Mth.floor((x - TEAM_X) / TEAM_STEP);
        return y >= TEAM_Y && y < TEAM_Y + 18 && x >= TEAM_X && i < data.team().size() ? data.team().get(i) : null;
    }

    private boolean lockFree() {
        return data.lock().equals(WorkshopPayload.LOCK_FREE);
    }

    private boolean onPadlock(double x, double y) {
        return lockFree() && x >= LOCK_X && x < LOCK_X + 16 && y >= LOCK_Y && y < LOCK_Y + 16;
    }

    private boolean onJoker(double x, double y) {
        return data.steal() != StealJoker.OFF && x >= JOKER_X && x < JOKER_X + 16 && y >= JOKER_Y && y < JOKER_Y + 16;
    }

    /** Élément posé sous la souris, celui du dessus d'abord ; le cercle compte aussi. */
    private Token tokenAt(double x, double y) {
        if (first != null && over(first, x, y)) return first;
        for (int i = TABLE.size() - 1; i >= 0; i--) if (over(TABLE.get(i), x, y)) return TABLE.get(i);
        return null;
    }

    private static boolean over(Token t, double x, double y) {
        return x >= t.x - 1 && x < t.x + 17 && y >= t.y - 1 && y < t.y + 17;
    }

    /** Élément posé que l'icône tenue touche (la plus proche). */
    private Token touching(double x, double y) {
        Token best = null;
        double bestDistance = TOUCH * TOUCH;
        List<Token> all = new ArrayList<>(TABLE);
        if (first != null) all.add(first);
        for (Token t : all) {
            double d = Mth.square(t.x + 8 - x) + Mth.square(t.y + 8 - y);
            if (d < bestDistance) {
                best = t;
                bestDistance = d;
            }
        }
        return best;
    }

    private static boolean onTable(double x, double y) {
        return x >= 16 && x < 240 && y >= 16 && y < TEAM_Y - 4;
    }

    private static boolean inRing(double x, double y) {
        return Mth.square(x - RING_X) + Mth.square(y - RING_Y) < RING_R * RING_R;
    }

    private Token drop(WorkshopPayload.Entry e, float x, float y) {
        Token t = new Token(e, Mth.clamp(x, MIN_X, MAX_X), Mth.clamp(y, MIN_Y, MAX_Y));
        TABLE.add(t);
        while (TABLE.size() > MAX_TOKENS) TABLE.removeFirst();
        return t;
    }

    private WorkshopPayload.Entry byId(String id) {
        for (WorkshopPayload.Entry e : data.elements()) if (e.id().equals(id)) return e;
        for (WorkshopPayload.Entry e : data.team()) if (e.id().equals(id)) return e;
        return null;
    }

    private void place(WorkshopPayload.Entry e) {
        clearRing();
        first = new Token(e, RING_X - 8, RING_Y - 8);
        data = new WorkshopPayload(data.elements(), data.team(), data.tried(), data.total(), data.costs(), data.lock(), data.steal(),
                WorkshopPayload.Outcome.NONE);
    }

    /** Les éléments restés sur la Poké Ball s'écartent, vers la place la plus libre sur le bois. */
    private void clearRing() {
        for (Token t : TABLE) {
            if (!inRing(t.toX + 8, t.toY + 8)) continue;
            float bestX = MIN_X, bestY = MIN_Y;
            double best = -1;
            for (int i = 0; i < 24; i++) {
                float x = i % 2 == 0 ? MIN_X + 6 + random.nextInt(32) : 184 + random.nextInt(30), y = 24 + random.nextInt(120);
                double free = Double.MAX_VALUE;
                for (Token o : TABLE) if (o != t) free = Math.min(free, Mth.square(o.toX - x) + Mth.square(o.toY - y));
                if (free > best) {
                    best = free;
                    bestX = x;
                    bestY = y;
                }
            }
            t.goTo(bestX, bestY);
        }
    }

    private void combine(WorkshopPayload.Entry a, WorkshopPayload.Entry b, float x, float y) {
        waiting = true;
        meetX = Mth.clamp(x, MIN_X, MAX_X);
        meetY = Mth.clamp(y, MIN_Y, MAX_Y);
        sentA = new Token(a, meetX - 9, meetY);
        sentB = new Token(b, meetX + 9, meetY);
        sentA.toX = sentB.toX = meetX;
        first = null;
        ClientPlayNetworking.send(new WorkshopActionPayload(WorkshopActionPayload.COMBINE, a.id(), b.id()));
    }

    // ---------------------------------------------------------------- dessin

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        int mx = mouseX - left, my = mouseY - top;
        g.fill(left + 4, top + 5, left + W + 4, top + H + 5, 0x90000000);
        g.blit(SHEET, left, top, 0, 0, W, H, 512, 256);
        search.render(g, mouseX, mouseY, partialTick);
        g.pose().pushPose();
        g.pose().translate(left, top, 0);

        badges(g);
        hint(g, partialTick);
        drawer(g, mx, my);
        circle(g, partialTick);
        for (Token t : TABLE) if (t != heldToken) token(g, t, partialTick);
        if (first != null && first != heldToken) token(g, first, partialTick);
        if (sentA != null) icon(g, sentA.entry, Mth.lerp(partialTick, sentA.oldX, sentA.x), Mth.lerp(partialTick, sentA.oldY, sentA.y));
        if (sentB != null) icon(g, sentB.entry, Mth.lerp(partialTick, sentB.oldX, sentB.x), Mth.lerp(partialTick, sentB.oldY, sentB.y));
        team(g, partialTick);
        for (Spark s : sparks) {
            float t = age - s.born + partialTick;
            int x = Math.round(s.x + s.vx * t), y = Math.round(s.y + s.vy * t + 0.06f * t * t), size = t < 7 ? 2 : 1;
            g.fill(x, y, x + size, y + size, s.color);
        }
        message(g);
        if (held != null && moved) {
            boolean padlock = held.id().equals(PADLOCK);
            Token target = waiting || padlock ? null : touching(mx, my);
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            icon(g, held, mx - 8, my - 8);
            g.pose().popPose();
            if (padlock && teamAt(mx, my) != null) corners(g, TEAM_X + Mth.floor((mx - TEAM_X) / (double) TEAM_STEP) * TEAM_STEP + 1, TEAM_Y + 1, BRASS);
            if (target != null) corners(g, Math.round(target.x), Math.round(target.y), wasTried(held, target.entry) ? FADED : BRASS);
        }
        g.pose().popPose();
        if (held == null) tooltip(g, mouseX, mouseY);
        Banner.render(g, partialTick);
        Scenes.render(g);
    }

    private boolean wasTried(WorkshopPayload.Entry a, WorkshopPayload.Entry b) {
        return tried.contains(RecipeBook.pair(a.id(), b.id()));
    }

    private void badges(GuiGraphics g) {
        for (int i = 0; i < earnedBadges(); i++) {
            g.blit(SHEET, BADGE_X + i * BADGE_STEP, BADGE_Y, 400 + i * 12, 112, 11, 11, 512, 256);
        }
        // Un petit bazar de Dresseur au bord de la table.
        g.renderItem(icon("cobblemon:pokedex_red"), 188, TEAM_Y + 1);
        g.renderItem(icon("cobblemon:potion"), 204, TEAM_Y + 1);
        g.renderItem(icon("cobblemon:oran_berry"), 219, TEAM_Y + 1);
    }

    /** Le premier badge arrive vite, le dernier quand tout est découvert. */
    private int earnedBadges() {
        int start = 5, found = data.elements().size() - start, all = data.total() - start;
        return all <= 0 ? 0 : Mth.clamp(found * BADGES / all, 0, BADGES);
    }

    private void drawer(GuiGraphics g, int mx, int my) {
        List<WorkshopPayload.Entry> list = visible();
        scroll = Mth.clamp(scroll, 0, maxScroll());
        WorkshopPayload.Entry with = held != null ? held : first != null ? first.entry : null;
        for (int i = 0; i < COLS * ROWS && scroll * COLS + i < list.size(); i++) {
            WorkshopPayload.Entry e = list.get(scroll * COLS + i);
            int x = DRAWER_X + i % COLS * CELL, y = DRAWER_Y + i / COLS * CELL;
            if (e.id().equals(lastElement) && outcomeAge < 60 && age / 6 % 2 == 0) g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF8A6428);
            else if (held == null && mx >= x && mx < x + CELL && my >= y && my < y + CELL) g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF55382A);
            g.renderItem(icon(e.icon()), x + 1, y + 1);
            // Déjà essayé avec l'ingrédient choisi : assombri, pour ne pas refaire deux fois la même combinaison.
            if (with != null && with != e && wasTried(with, e)) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 180);
                g.fill(x + 1, y + 1, x + 17, y + 17, 0xC020140D);
                g.pose().popPose();
            }
        }
        if (maxScroll() > 0) {
            int track = ROWS * CELL - 1, bar = Math.max(12, track * ROWS / (ROWS + maxScroll())), y = DRAWER_Y + (track - bar) * scroll / maxScroll();
            g.fill(DRAWER_X + COLS * CELL + 3, DRAWER_Y, DRAWER_X + COLS * CELL + 6, DRAWER_Y + track, 0xFF22150E);
            g.fill(DRAWER_X + COLS * CELL + 3, y, DRAWER_X + COLS * CELL + 6, y + bar, 0xFF96683A);
        }
        String count = data.elements().size() + "/" + data.total();
        g.drawString(font, count, DRAWER_X + COLS * CELL - 4 - font.width(count), 25, FADED);
    }

    /** Sur la Poké Ball peinte : une petite Ball qui remue, puis le Pokémon. */
    private void circle(GuiGraphics g, float partialTick) {
        if (!showsPokemon()) return;
        if (outcomeAge < SUSPENSE) {
            FairGui.sprite(g, FairGui.Sprite.BALL, RING_X - 8 + (outcomeAge / 2 % 2 == 0 ? 1 : -1), RING_Y - 8);
        } else {
            if (!model(resultModel, g, RING_X - 38, RING_Y - 38, age, partialTick)) centered(g, Component.literal("?"), RING_Y - 4, rarityColor());
        }
    }

    /** Le modèle de Cobblemon se découpe en coordonnées d'écran : on annule le décalage de la table avant de le dessiner. */
    private boolean model(ModelWidget model, GuiGraphics g, int x, int y, float time, float partialTick) {
        g.pose().pushPose();
        g.pose().translate(-left, -top, 0);
        // Sa silhouette en noir, décalée derrière lui : il se détache du bois et de la Poké Ball peinte.
        boolean big = model != null && model.getWidth() > 30;
        int offset = big ? 3 : 1;
        g.pose().pushPose();
        g.pose().translate(0, 0, big ? -SHADOW_DEPTH : -SMALL_SHADOW_DEPTH);
        g.setColor(0, 0, 0, 0.55f);
        PokemonModels.draw(model, g, left + x + offset, top + y + offset, time, partialTick);
        g.setColor(1, 1, 1, 1);
        g.pose().popPose();
        boolean drawn = PokemonModels.draw(model, g, left + x, top + y, time, partialTick);
        g.pose().popPose();
        return drawn;
    }

    private int rarityColor() {
        return RARITY_COLORS[Mth.clamp(data.outcome().rarity(), 0, 2)];
    }

    private void token(GuiGraphics g, Token t, float partialTick) {
        float x = Mth.lerp(partialTick, t.oldX, t.x), y = Mth.lerp(partialTick, t.oldY, t.y);
        icon(g, t.entry, x, y);
        String name = t.entry.name();
        g.pose().pushPose();
        g.pose().translate(x + 8 - font.width(name) / 2f, y + 18, 160);
        // Sur la peinture claire de la Poké Ball, le nom a besoin d'un fond.
        if (inRing(x + 8, y + 22)) g.fill(-2, -1, font.width(name) + 2, 9, 0xB020140D);
        g.drawString(font, name, 0, 0, CREAM);
        g.pose().popPose();
    }

    private void icon(GuiGraphics g, WorkshopPayload.Entry e, float x, float y) {
        if (e.id().equals(PADLOCK)) {
            g.blit(SHEET, Math.round(x), Math.round(y), 400, 128, 16, 16, 512, 256);
            return;
        }
        if (e.id().startsWith(Workshop.POKEMON_PREFIX)) {
            model(teamModels.get(e.id()), g, Math.round(x), Math.round(y), 0, 0);
            return;
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.fill(2, 14, 16, 17, 0x50000000);
        g.renderItem(icon(e.icon()), 0, 0);
        g.pose().popPose();
    }

    /** Quatre coins de laiton autour de l'élément sur lequel on va lâcher. */
    private static void corners(GuiGraphics g, int x, int y, int color) {
        for (int cx = 0; cx < 2; cx++) {
            for (int cy = 0; cy < 2; cy++) {
                int px = cx == 0 ? x - 3 : x + 18, py = cy == 0 ? y - 3 : y + 18;
                g.fill(cx == 0 ? px : px - 4, py, cx == 0 ? px + 5 : px + 1, py + 1, color);
                g.fill(px, cy == 0 ? py : py - 4, px + 1, cy == 0 ? py + 5 : py + 1, color);
            }
        }
    }

    /** Une feuille punaisée avec la silhouette du Pokémon à deviner. */
    private void hint(GuiGraphics g, float partialTick) {
        if (hint != ClientGameState.hint) {
            hint = ClientGameState.hint;
            hintModel = hint == null ? null : PokemonModels.create(hint.species(), null, HINT_SIZE - 4, HINT_SIZE - 4, 0.75f);
        }
        if (hint == null) return;
        FairGui.paper(g, HINT_X, HINT_Y, HINT_SIZE, HINT_SIZE, FairGui.PAPER, FairGui.PAPER_DARK);
        FairGui.pin(g, HINT_X + HINT_SIZE / 2 - 2, HINT_Y - 1, FairGui.RED);
        g.flush();
        g.pose().pushPose();
        g.pose().translate(-left, -top, 0);
        g.setColor(0.08f, 0.05f, 0.04f, 1);
        PokemonModels.draw(hintModel, g, left + HINT_X + 2, top + HINT_Y + 2, 0, partialTick);
        g.setColor(1, 1, 1, 1);
        g.pose().popPose();
    }

    private void team(GuiGraphics g, float partialTick) {
        if (lockFree() && !(held != null && moved && held.id().equals(PADLOCK))) g.blit(SHEET, LOCK_X, LOCK_Y, 400, 128, 16, 16, 512, 256);
        if (data.steal() != StealJoker.OFF) {
            g.renderItem(new ItemStack(Items.ENDER_PEARL), JOKER_X, JOKER_Y);
            if (data.steal() == StealJoker.ARMED) corners(g, JOKER_X, JOKER_Y, BRASS);
        }
        for (int i = 0; i < data.team().size() && i < 6; i++) {
            WorkshopPayload.Entry e = data.team().get(i);
            int x = TEAM_X + i * TEAM_STEP;
            if (e == held && moved) continue;
            if (!model(teamModels.get(e.id()), g, x, TEAM_Y, 0, partialTick)) {
                g.drawString(font, e.name().substring(0, 1), x + 7, TEAM_Y + 6, CREAM);
            }
            if (e.id().equals(data.lock())) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 150);
                g.blit(SHEET, x + 11, TEAM_Y + 10, 420, 128, 7, 8, 512, 256);
                g.pose().popPose();
            }
        }
    }

    /** Le texte entre la table et l'équipe : quoi faire, ou ce qui vient de se passer. */
    private void message(GuiGraphics g) {
        Workshop.Kind kind = kind();
        int y = TEAM_Y - 13;
        if (waiting) return;
        if (first != null) {
            centered(g, Component.translatable("workshop.cobblemonalchemy.hint_second"), y, CREAM);
        } else if (kind == null) {
            if (TABLE.isEmpty() && held == null) lines(g, Component.translatable("workshop.cobblemonalchemy.hint_first"), y - 10, CREAM);
        } else if (showsPokemon()) {
            if (outcomeAge < SUSPENSE) return;
            centered(g, PokemonModels.speciesName(data.outcome().id()), y - 10, rarityColor());
            centered(g, Component.translatable(kind == Workshop.Kind.POKEMON ? "workshop.cobblemonalchemy.catch"
                    : "workshop.cobblemonalchemy.evolved"), y, CREAM);
        } else if (outcomeAge < 50) {
            switch (kind) {
                case ELEMENT -> centered(g, Component.translatable("workshop.cobblemonalchemy.new", data.outcome().name()), y, BRASS);
                case ALREADY_KNOWN -> centered(g, Component.translatable("workshop.cobblemonalchemy.known", data.outcome().name()), y, CREAM);
                case REFUSED -> lines(g, Component.translatable(data.outcome().message()), y, RED);
                default -> centered(g, Component.translatable("workshop.cobblemonalchemy.nothing"), y, CREAM);
            }
        }
    }

    private void tooltip(GuiGraphics g, int mouseX, int mouseY) {
        double x = mouseX - left, y = mouseY - top;
        WorkshopPayload.Entry e = drawerAt(x, y);
        if (e == null) e = teamAt(x, y);
        if (e == null) {
            if (hint != null && x >= HINT_X && x < HINT_X + HINT_SIZE && y >= HINT_Y && y < HINT_Y + HINT_SIZE) {
                FairGui.tooltip(g, font, Component.translatable("hint.cobblemonalchemy.owner", hint.owner()),
                        Component.translatable("hint.cobblemonalchemy.desc"), mouseX, mouseY);
            }
            if (onPadlock(x, y)) FairGui.tooltip(g, font, Component.translatable("workshop.cobblemonalchemy.padlock"),
                    Component.translatable("workshop.cobblemonalchemy.padlock.desc"), mouseX, mouseY);
            if (onJoker(x, y)) FairGui.tooltip(g, font, Component.translatable("workshop.cobblemonalchemy.joker"),
                    Component.translatable(data.steal() == StealJoker.ARMED ? "workshop.cobblemonalchemy.joker.armed"
                            : "workshop.cobblemonalchemy.joker.desc"), mouseX, mouseY);
            if (x >= BADGE_X && x < BADGE_X + BADGES * BADGE_STEP && y >= 0 && y < 16) {
                g.renderTooltip(font, Component.translatable("workshop.cobblemonalchemy.badges", earnedBadges()), mouseX, mouseY);
            }
            return;
        }
        List<Component> text = new ArrayList<>();
        text.add(Component.literal(e.name()));
        if (e.id().equals(data.lock())) text.add(Component.translatable("workshop.cobblemonalchemy.padlock.on").withColor(BRASS & 0xFFFFFF));
        if (e.id().equals("pokeball")) {
            for (int i = 0; i < Math.min(3, data.costs().size()); i++) {
                text.add(Component.translatable("workshop.cobblemonalchemy.cost." + i, data.costs().get(i)).withColor(RARITY_COLORS[i] & 0xFFFFFF));
            }
        }
        g.renderComponentTooltip(font, text, mouseX, mouseY);
    }

    private void centered(GuiGraphics g, Component text, int y, int color) {
        g.drawString(font, text, RING_X - font.width(text) / 2, y, color);
    }

    private void lines(GuiGraphics g, Component text, int y, int color) {
        for (var line : font.split(text, 200)) {
            g.drawString(font, line, RING_X - font.width(line) / 2, y, color);
            y += 11;
        }
    }

    private void burst(float x, float y, int count, int color) {
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.PI * 2, speed = 1 + random.nextDouble() * 2.2;
            sparks.add(new Spark(x, y, (float) (Math.cos(angle) * speed), (float) (Math.sin(angle) * speed), age, color));
        }
    }

    static ItemStack icon(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return new ItemStack(rl == null ? Items.PAPER : BuiltInRegistries.ITEM.getOptional(rl).orElse(Items.PAPER));
    }

    private void sound(SoundEvent event, float pitch) {
        if (minecraft != null) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(event, pitch, 0.5f));
    }

    // ---------------------------------------------------------------- souris et clavier

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double x = mouseX - left, y = mouseY - top;
        Token token = tokenAt(x, y);
        if (button == 1) {
            // Clic droit : on enlève l'élément visé, sinon celui du cercle.
            if (token != null && token != first) TABLE.remove(token);
            else first = null;
            return true;
        }
        WorkshopPayload.Entry e = token != null ? token.entry : drawerAt(x, y);
        if (e == null) e = teamAt(x, y);
        if (button == 0 && e == null && onJoker(x, y)) {
            sound(SoundEvents.ENDER_EYE_LAUNCH, data.steal() == StealJoker.ARMED ? 0.6f : 1.3f);
            ClientPlayNetworking.send(WorkshopActionPayload.of(WorkshopActionPayload.STEAL));
            return true;
        }
        if (e == null && onPadlock(x, y)) e = new WorkshopPayload.Entry(PADLOCK, "", "");
        if (button != 0 || e == null) return super.mouseClicked(mouseX, mouseY, button);
        setFocused(null);
        if (waiting) return true;
        held = e;
        heldToken = token;
        pressX = x;
        pressY = y;
        moved = false;
        sound(SoundEvents.ITEM_PICKUP, 1.5f);
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (held == null) return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        double x = mouseX - left, y = mouseY - top;
        if (!moved && Mth.square(x - pressX) + Mth.square(y - pressY) > 9) {
            moved = true;
            // On ne tient plus l'élément posé : il est dans la main.
            if (heldToken == first) first = null;
            TABLE.remove(heldToken);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (held == null || button != 0) return super.mouseReleased(mouseX, mouseY, button);
        double x = mouseX - left, y = mouseY - top;
        WorkshopPayload.Entry e = held;
        Token from = heldToken;
        held = null;
        heldToken = null;
        if (e.id().equals(PADLOCK)) padlock(x, y);
        else if (moved) release(e, x, y);
        else click(e, from);
        return true;
    }

    private void padlock(double x, double y) {
        WorkshopPayload.Entry pokemon = moved ? teamAt(x, y) : null;
        if (pokemon == null) return;
        sound(SoundEvents.CHEST_LOCKED, 1.3f);
        burst(TEAM_X + data.team().indexOf(pokemon) * TEAM_STEP + 9, TEAM_Y + 9, 14, BRASS);
        ClientPlayNetworking.send(new WorkshopActionPayload(WorkshopActionPayload.LOCK, pokemon.id(), ""));
    }

    /** L'élément tenu est lâché : sur un autre, sur un Pokémon de l'équipe, sur le bois, ou rangé dans le tiroir. */
    private void release(WorkshopPayload.Entry e, double x, double y) {
        Token target = touching(x, y);
        if (target != null) {
            TABLE.remove(target);
            combine(target.entry, e, target.x, target.y);
            return;
        }
        WorkshopPayload.Entry pokemon = teamAt(x, y);
        if (pokemon != null && pokemon != e) {
            combine(pokemon, e, RING_X - 8, RING_Y - 8);
        } else if (inRing(x, y) && first != null) {
            combine(first.entry, e, RING_X - 8, RING_Y - 8);
        } else if (onTable(x, y) && !e.id().startsWith(Workshop.POKEMON_PREFIX)) {
            drop(e, (float) x - 8, (float) y - 8);
            sound(SoundEvents.WOOD_PLACE, 1.4f);
        }
    }

    private void click(WorkshopPayload.Entry e, Token from) {
        if (from != null && from == first) return;
        if (from != null) TABLE.remove(from);
        if (first == null) {
            place(e);
        } else if (first.entry.id().equals(e.id()) && e.id().startsWith(Workshop.POKEMON_PREFIX)) {
            first = null;
        } else {
            combine(first.entry, e, RING_X - 8, RING_Y - 8);
        }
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
