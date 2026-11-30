package com.example.lantunnel;

import com.example.lantunnel.config.TunnelConfig;
import com.example.lantunnel.network.RelayTunnelClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.UUID;

public class LanTunnelFabricClient implements ClientModInitializer {
    public static final String MOD_ID = "lantunnel";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public enum TunnelState {
        OFFLINE("§7● Chưa mở LAN"),
        CONNECTING("§e◐ Đang tạo đường hầm..."),
        CONNECTED("§a● Đang trực tuyến"),
        ERROR("§c✖ Lỗi kết nối Relay");

        public final String display;
        TunnelState(String display) { this.display = display; }
    }

    public static TunnelConfig config;
    public static RelayTunnelClient activeTunnel;
    public static TunnelState currentState = TunnelState.OFFLINE;
    public static String publicAddress = "";
    public static boolean allowCrackedPlayers = true;
    public static String roomPassword = "";
    private static boolean wasPublished = false;
    private static String hostName = "";
    private static UUID hostUuid;

    @Override
    public void onInitializeClient() {
        config = TunnelConfig.load();
        allowCrackedPlayers = config.defaultAllowCracked;

        ClientTickEvents.END_CLIENT_TICK.register(this::onEndClientTick);

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            stopTunnel();
        });

        LOGGER.info("LAN Tunnel Relay (Fabric 1.20.1) initialized with Pro UI/UX!");
    }

    private void onEndClientTick(MinecraftClient client) {
        IntegratedServer server = client.getServer();

        if (server != null && server.isRemote() && !wasPublished) {
            wasPublished = true;
            int lanPort = server.getServerPort();
            hostName = client.getSession().getUsername();
            hostUuid = client.player != null ? client.player.getUuid() : client.getSession().getUuidOrNull();

            // Bật/tắt xác thực Mojang theo thiết lập trên UI
            server.setOnlineMode(!allowCrackedPlayers);

            currentState = TunnelState.CONNECTING;
            publicAddress = "";

            activeTunnel = new RelayTunnelClient(
                    config.relayHost,
                    config.relayPort,
                    lanPort,
                    hostName,
                    roomPassword
            );
            new Thread(() -> activeTunnel.start(), "LAN-Tunnel-Fabric-Worker").start();

        } else if (server == null || !server.isRemote()) {
            if (wasPublished) {
                stopTunnel();
            }
        }

        // Kiểm tra và ngắt kết nối trên server thread để tránh tranh chấp danh sách người chơi.
        if (server != null && server.isRemote() && server.getPlayerManager() != null) {
            server.execute(() -> {
                // Tạo snapshot độc lập vì disconnect() sẽ làm thay đổi player list gốc.
                for (ServerPlayerEntity player : List.copyOf(server.getPlayerManager().getPlayerList())) {
                    String ip = player.getIp();
                    boolean isLocal = "127.0.0.1".equals(ip)
                            || "localhost".equals(ip)
                            || "0:0:0:0:0:0:0:1".equals(ip);
                    if (!isLocal && player.getGameProfile().getName().equalsIgnoreCase(hostName)) {
                        player.networkHandler.disconnect(Text.literal(
                                "§c[LAN Tunnel] Tên nhân vật trùng với chủ phòng (Host)! Vui lòng đổi tên khác."
                        ));
                    }
                }
            });
        }
    }

    public static void stopTunnel() {
        wasPublished = false;
        currentState = TunnelState.OFFLINE;
        publicAddress = "";
        if (activeTunnel != null) {
            activeTunnel.stop();
            activeTunnel = null;
        }
    }
}
