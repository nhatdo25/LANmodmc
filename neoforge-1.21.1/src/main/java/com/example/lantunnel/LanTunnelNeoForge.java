package com.example.lantunnel;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(value = LanTunnelNeoForge.MOD_ID, dist = Dist.CLIENT)
@EventBusSubscriber(modid = LanTunnelNeoForge.MOD_ID, value = Dist.CLIENT)
public class LanTunnelNeoForge {
    public static final String MOD_ID = "lantunnel";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static volatile boolean allowCrackedPlayers = true;
    public static volatile boolean isLanPublished = false;
    public static volatile int currentLanPort = -1;
    private static volatile String hostUsername = "";

    public LanTunnelNeoForge() {
        LOGGER.info("LAN Tunnel (Playit Edition) for NeoForge 1.21.1 initialized!");
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        IntegratedServer server = mc.getSingleplayerServer();

        if (server != null && server.isPublished() && !isLanPublished) {
            isLanPublished = true;
            currentLanPort = server.getPort();
            hostUsername = mc.getUser().getName();

            // Change authentication on the integrated server thread.
            server.execute(() -> {
                if (server.isPublished()) {
                    server.setUsesAuthentication(!allowCrackedPlayers);
                }
            });

            String portStr = String.valueOf(currentLanPort);
            mc.keyboardHandler.setClipboard(portStr);

            if (mc.player != null) {
                MutableComponent clickablePort = Component.literal("§e§n" + portStr)
                        .withStyle(style -> style
                                .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, portStr))
                                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                        Component.literal("§aNhấn để sao chép Port cho Playit.gg"))));

                mc.player.sendSystemMessage(
                        Component.literal("§a[LAN Tunnel] Đã mở LAN (Crack: "
                                + (allowCrackedPlayers ? "§aBẬT" : "§cTẮT")
                                + "§a)! Port đã copy: ")
                                .append(clickablePort));
            }
        } else if (server == null || !server.isPublished()) {
            resetState();
        }
    }

    /**
     * Runs on the logical server thread. Iterating a snapshot means disconnecting
     * a player cannot modify the collection currently being traversed.
     */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (!isLanPublished || hostUsername.isBlank()) {
            return;
        }

        List<ServerPlayer> players = List.copyOf(event.getServer().getPlayerList().getPlayers());
        for (ServerPlayer player : players) {
            boolean isOwner = event.getServer().isSingleplayerOwner(player.getGameProfile());
            if (!isOwner && player.getGameProfile().getName().equalsIgnoreCase(hostUsername)) {
                player.connection.disconnect(Component.literal(
                        "§c[LAN Tunnel] Tên nhân vật trùng với chủ phòng (Host)! Vui lòng đổi tên khác."));
            }
        }
    }

    @SubscribeEvent
    public static void onClientDisconnect(ClientPlayerNetworkEvent.LoggingOut event) {
        resetState();
    }

    private static void resetState() {
        isLanPublished = false;
        currentLanPort = -1;
        hostUsername = "";
    }
}
