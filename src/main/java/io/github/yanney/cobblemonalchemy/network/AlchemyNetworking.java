package io.github.yanney.cobblemonalchemy.network;

import io.github.yanney.cobblemonalchemy.alchemy.Workshop;
import io.github.yanney.cobblemonalchemy.game.GameSetup;
import io.github.yanney.cobblemonalchemy.game.TeamChoice;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

/** Paquets : menu de début de partie, tableau de partie, atelier. */
public final class AlchemyNetworking {
    private AlchemyNetworking() {}

    public static void register() {
        PayloadTypeRegistry.playS2C().register(OpenSetupPayload.TYPE, OpenSetupPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(HudPayload.TYPE, HudPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(WorkshopPayload.TYPE, WorkshopPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(CancelPayload.TYPE, CancelPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(HintPayload.TYPE, HintPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ScenePayload.TYPE, ScenePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(NoticePayload.TYPE, NoticePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ChoicePayload.TYPE, ChoicePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ChoiceActionPayload.TYPE, ChoiceActionPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(StartGamePayload.TYPE, StartGamePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(WorkshopActionPayload.TYPE, WorkshopActionPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(StartGamePayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            player.getServer().execute(() -> GameSetup.receive(player, payload));
        });
        ServerPlayNetworking.registerGlobalReceiver(ChoiceActionPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            player.getServer().execute(() -> TeamChoice.receive(player, payload));
        });
        ServerPlayNetworking.registerGlobalReceiver(WorkshopActionPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            player.getServer().execute(() -> {
                switch (payload.action()) {
                    case WorkshopActionPayload.OPEN -> Workshop.open(player);
                    case WorkshopActionPayload.COMBINE -> Workshop.handleCombine(player, payload.a(), payload.b());
                    case WorkshopActionPayload.SCAN -> Workshop.scan(player);
                    case WorkshopActionPayload.LOCK -> Workshop.lock(player, payload.a());
                    case WorkshopActionPayload.STEAL -> Workshop.steal(player);
                    default -> {}
                }
            });
        });
    }
}
