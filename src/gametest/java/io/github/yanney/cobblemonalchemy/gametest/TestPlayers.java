package io.github.yanney.cobblemonalchemy.gametest;

import com.mojang.authlib.GameProfile;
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

import java.util.UUID;

/** Joueurs simulés, connectés au serveur de test comme de vrais joueurs. */
final class TestPlayers {
    private TestPlayers() {}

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
