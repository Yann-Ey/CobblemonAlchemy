package io.github.yanney.cobblemonalchemy.gametest;

import com.mojang.authlib.GameProfile;
import io.github.yanney.cobblemonalchemy.game.GameManager;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/** Joueurs simulés, connectés au serveur de test comme de vrais joueurs. */
final class TestPlayers {
    private TestPlayers() {}

    /** Un serveur propre, même si le test d'avant a échoué en laissant sa partie et ses joueurs. */
    static void clean(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        GameManager.stop(server, false);
        List.copyOf(server.getPlayerList().getPlayers()).forEach(TestPlayers::leave);
    }

    static ServerPlayer join(GameTestHelper helper, String name, int index) {
        MinecraftServer server = helper.getLevel().getServer();
        GameProfile profile = new GameProfile(UUID.randomUUID(), name);
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(), profile, ClientInformation.createDefault());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, CommonListenerCookie.createInitial(profile, false));
        player.setGameMode(GameType.SURVIVAL);
        Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1 + index * 2 % 6, 1, 2 + index)));
        player.teleportTo(helper.getLevel(), at.x, at.y, at.z, 0f, 0f);
        player.setInvulnerable(true);
        return player;
    }

    static void leave(ServerPlayer player) {
        player.getServer().getPlayerList().remove(player);
    }
}
