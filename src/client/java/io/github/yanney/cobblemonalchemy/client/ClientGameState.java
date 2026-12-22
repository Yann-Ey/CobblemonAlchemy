package io.github.yanney.cobblemonalchemy.client;

import com.cobblemon.mod.common.client.CobblemonClient;
import io.github.yanney.cobblemonalchemy.CobblemonAlchemy;
import io.github.yanney.cobblemonalchemy.network.CancelPayload;
import io.github.yanney.cobblemonalchemy.network.HintPayload;
import io.github.yanney.cobblemonalchemy.network.HudPayload;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.toasts.Toast;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Ce que le client sait de la partie : dernier tableau reçu, et s'il est affiché. */
final class ClientGameState {
    /** Dernier tableau reçu (null : pas de partie). */
    static HudPayload hud;
    /** Dernier indice reçu, encore visible dans l'atelier (null : aucun). */
    static HintPayload hint;
    /** Ce fichier existe quand le tableau est caché : le choix de la touche H reste d'un lancement à l'autre. */
    private static final Path HUD_HIDDEN = FabricLoader.getInstance().getConfigDir().resolve("cobblemonalchemy-tableau-cache");
    static boolean hudVisible = !Files.exists(HUD_HIDDEN);

    private ClientGameState() {}

    static void toggleHud() {
        hudVisible = !hudVisible;
        try {
            if (hudVisible) Files.deleteIfExists(HUD_HIDDEN);
            else if (!Files.exists(HUD_HIDDEN)) Files.createFile(HUD_HIDDEN);
        } catch (IOException e) {
            CobblemonAlchemy.LOGGER.warn("Choix d'affichage du tableau non enregistré", e);
        }
    }

    static void onHud(HudPayload payload) {
        if (hud == null && payload.running()) hideStarterToast();
        hud = payload.running() ? payload : null;
        if (hud == null) hint = null;
    }

    /** Le rappel « Choisissez votre Pokémon » de Cobblemon peut déjà être affiché quand la partie commence. */
    private static void hideStarterToast() {
        CobblemonClient.INSTANCE.getOverlay().getStarterToast().setNextVisibility$common(Toast.Visibility.HIDE);
    }

    static void onHint(HintPayload payload) {
        hint = payload;
        Banner.hint(payload);
    }

    static void onCancel(CancelPayload payload) {
        // L'indice a servi : ce Pokémon n'existe plus.
        if (hint != null && hint.species().equals(payload.species())) hint = null;
        Banner.cancelled(payload);
    }

    static void disconnect() {
        hud = null;
        hint = null;
        Banner.clear();
        Scenes.clear();
        Notices.clear();
        PokeArt.clear();
    }
}
