package io.github.yanney.cobblemonalchemy.client;

import io.github.yanney.cobblemonalchemy.network.NoticePayload;
import io.github.yanney.cobblemonalchemy.network.ScenePayload;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.util.function.BiConsumer;

/** Annonce les grands moments de la partie au mod B-roll, qui les marque pour le montage. Sans lui, il ne se passe rien. */
final class BrollMarks {
    private BrollMarks() {}

    static void scene(ScenePayload scene) {
        switch (scene.kind()) {
            // « Au voleur ! » ne dit pas quoi : le sous-titre, si.
            case ScenePayload.SIGN -> mark(key(scene.title()).startsWith("steal.") ? scene.subtitle() : scene.title(), true);
            case ScenePayload.HALL -> mark(scene.title(), true);
            case ScenePayload.VERSUS -> mark(scene.subtitle(), false);
            default -> {}
        }
    }

    /** Seule l'issue d'un vol se monte ; le reste annonce la suite de la partie. */
    static void notice(NoticePayload notice) {
        switch (key(notice.text())) {
            case "steal.cobblemonalchemy.stolen", "steal.cobblemonalchemy.saved" ->
                    mark(notice.player() + " : " + notice.text().getString(), false);
            case "steal.cobblemonalchemy.nobody" -> mark(notice.text(), false);
            default -> {}
        }
    }

    /** Un Pokémon vient d'apparaître à l'atelier, sous les yeux du joueur. */
    static void created(Component pokemon) {
        mark(Component.translatable("broll.cobblemonalchemy.created", pokemon), false);
    }

    private static String key(Component text) {
        return text.getContents() instanceof TranslatableContents t ? t.getKey() : "";
    }

    private static void mark(Component name, boolean big) {
        mark(name.getString(), big);
    }

    @SuppressWarnings("unchecked")
    private static void mark(String name, boolean big) {
        if (FabricLoader.getInstance().getObjectShare().get("brollstudio:moment") instanceof BiConsumer<?, ?> moment) {
            ((BiConsumer<String, Boolean>) moment).accept(name, big);
        }
    }
}
