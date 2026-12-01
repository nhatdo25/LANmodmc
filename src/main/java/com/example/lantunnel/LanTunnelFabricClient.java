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

import java.util.ArrayList;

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

    @Override
    public void onInitializeClient() {
        config = TunnelConfig.load();
        allowCrackedPlayers = config.defaultAllowCracked;

        ClientTickEvents.END_CLIENT_TICK.register(this::onEndClientTick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> stopTunnel());

        LOGGER.info("LAN Tunnel Relay v2.1 (Fabric 1.20.1) initialized!");
    }

    private void onEndClientTick(MinecraftClient client) {
        IntegratedServer server = client.getServer();

        if (server != null && server.isRemote() && !wasPublished) {
            wasPublished = true;
            int lanPort = server.getServerPort();
            hostName = client.getSession().getUsername();

            server.setOnlineMode(!allowCrackedPlayers);

            currentState = TunnelState.CONNECTING;
            publicAddress = "";

            RelayTunnelClient tunnel = new RelayTunnelClient(
                    config.relayHost,
                    config.relayPort,
                    lanPort,
                    hostName,
                    roomPassword
            );
            activeTunnel = tunnel;
            new Thread(tunnel::start, "LAN-Tunnel-Fabric-Worker").start();

        } else if (server == null || !server.isRemote()) {
            if (wasPublished) {
                stopTunnel();
            }
        }

        // Chạy việc kiểm tra trên server thread để không đọc/sửa player list từ render thread.
        if (server != null && server.isRemote()) {
            server.execute(() -> {
                // Snapshot được tạo ngay trên server thread; disconnect không làm lỗi iterator.
                for (ServerPlayerEntity player : new ArrayList<>(server.getPlayerManager().getPlayerList())) {
                    // Host của integrated server dùng LocalConnection, không dựa vào IP loopback.
                    boolean isLocalHostConnection = player.networkHandler.getConnection().isLocal();
                    if (!isLocalHostConnection
                            && player.getGameProfile().getName().equalsIgnoreCase(hostName)) {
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
