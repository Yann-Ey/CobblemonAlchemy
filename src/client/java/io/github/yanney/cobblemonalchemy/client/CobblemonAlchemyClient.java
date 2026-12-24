package io.github.yanney.cobblemonalchemy.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.yanney.cobblemonalchemy.CobblemonAlchemy;
import io.github.yanney.cobblemonalchemy.network.CancelPayload;
import io.github.yanney.cobblemonalchemy.network.ChoicePayload;
import io.github.yanney.cobblemonalchemy.network.HintPayload;
import io.github.yanney.cobblemonalchemy.network.HudPayload;
import io.github.yanney.cobblemonalchemy.network.NoticePayload;
import io.github.yanney.cobblemonalchemy.network.OpenSetupPayload;
import io.github.yanney.cobblemonalchemy.network.ScenePayload;
import io.github.yanney.cobblemonalchemy.network.WorkshopActionPayload;
import io.github.yanney.cobblemonalchemy.network.WorkshopPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.ResourcePackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public class CobblemonAlchemyClient implements ClientModInitializer {
    static final KeyMapping WORKSHOP_KEY = key("workshop", GLFW.GLFW_KEY_G);
    static final KeyMapping SCAN_KEY = key("scan", GLFW.GLFW_KEY_B);
    static final KeyMapping HUD_KEY = key("hud", GLFW.GLFW_KEY_H);

    private static KeyMapping key(String id, int code) {
        return new KeyMapping("key.cobblemonalchemy." + id, InputConstants.Type.KEYSYM, code, "key.categories.cobblemonalchemy");
    }

    @Override
    public void onInitializeClient() {
        BattleKey.register();
        fixAddonTextures();
        ClientPlayNetworking.registerGlobalReceiver(OpenSetupPayload.TYPE, (payload, context) ->
                context.client().execute(() -> context.client().setScreen(new SetupScreen(payload))));
        ClientPlayNetworking.registerGlobalReceiver(HudPayload.TYPE, (payload, context) ->
                context.client().execute(() -> ClientGameState.onHud(payload)));
        ClientPlayNetworking.registerGlobalReceiver(WorkshopPayload.TYPE, (payload, context) ->
                context.client().execute(() -> onWorkshop(context.client(), payload)));
        ClientPlayNetworking.registerGlobalReceiver(CancelPayload.TYPE, (payload, context) ->
                context.client().execute(() -> ClientGameState.onCancel(payload)));
        ClientPlayNetworking.registerGlobalReceiver(HintPayload.TYPE, (payload, context) ->
                context.client().execute(() -> ClientGameState.onHint(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ScenePayload.TYPE, (payload, context) ->
                context.client().execute(() -> {
                    Scenes.play(payload);
                    BrollMarks.scene(payload);
                }));
        ClientPlayNetworking.registerGlobalReceiver(NoticePayload.TYPE, (payload, context) ->
                context.client().execute(() -> {
                    Notices.add(payload);
                    BrollMarks.notice(payload);
                }));
        ClientPlayNetworking.registerGlobalReceiver(ChoicePayload.TYPE, (payload, context) ->
                context.client().execute(() -> TeamScreen.onPayload(context.client(), payload)));
        KeyBindingHelper.registerKeyBinding(WORKSHOP_KEY);
        KeyBindingHelper.registerKeyBinding(SCAN_KEY);
        KeyBindingHelper.registerKeyBinding(HUD_KEY);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (WORKSHOP_KEY.consumeClick()) request(client, WorkshopActionPayload.OPEN);
            while (SCAN_KEY.consumeClick()) request(client, WorkshopActionPayload.SCAN);
            while (HUD_KEY.consumeClick()) ClientGameState.toggleHud();
            Banner.tick();
        });
        HudRenderCallback.EVENT.register(GameHud::render);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientGameState.disconnect());
    }

    /** Complete Cobblemon Collection 1.8.4 cherche les textures d'Arceus au mauvais endroit : il s'affichait en rose et noir. */
    private static void fixAddonTextures() {
        FabricLoader loader = FabricLoader.getInstance();
        if (!loader.isModLoaded("modccc")) return;
        loader.getModContainer(CobblemonAlchemy.MOD_ID).ifPresent(mod -> ResourceManagerHelper.registerBuiltinResourcePack(
                CobblemonAlchemy.id("ccc_textures"), mod, ResourcePackActivationType.ALWAYS_ENABLED));
    }

    private static void request(Minecraft client, int action) {
        if (client.screen == null && ClientPlayNetworking.canSend(WorkshopActionPayload.TYPE)) {
            ClientPlayNetworking.send(WorkshopActionPayload.of(action));
        }
    }

    private static void onWorkshop(Minecraft client, WorkshopPayload payload) {
        if (client.screen instanceof WorkshopScreen screen) {
            if (payload.outcome().kind() == WorkshopPayload.Outcome.CLOSE.kind()) screen.onClose();
            else screen.update(payload);
        }
        // Réponse arrivée après la fermeture de l'atelier : on ne le rouvre pas.
        else if (payload.outcome().kind() == WorkshopPayload.Outcome.NONE.kind() && client.screen == null) client.setScreen(new WorkshopScreen(payload));
    }
}
