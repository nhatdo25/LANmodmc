package com.example.lantunnel.network;

import com.example.lantunnel.LanTunnelFabricClient;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;

import java.nio.charset.StandardCharsets;

public class RelayTunnelClient {
    private final String relayHost;
    private final int relayPort;
    private final int localLanPort;
    private final String hostUsername;
    private final String password;
    private EventLoopGroup workerGroup;
    private Channel controlChannel;

    public RelayTunnelClient(String relayHost, int relayPort, int localLanPort, String hostUsername, String password) {
        this.relayHost = relayHost;
        this.relayPort = relayPort;
        this.localLanPort = localLanPort;
        this.hostUsername = hostUsername;
        this.password = password;
    }

    public void start() {
        workerGroup = new NioEventLoopGroup();
        try {
            Bootstrap b = new Bootstrap();
            b.group(workerGroup);
            b.channel(NioSocketChannel.class);
            b.option(ChannelOption.SO_KEEPALIVE, true);
            b.handler(new ChannelInitializer<SocketChannel>() {
                @Override
                public void initChannel(SocketChannel ch) {
                    ch.pipeline().addLast(new ControlChannelHandler());
                }
            });

            ChannelFuture f = b.connect(relayHost, relayPort).sync();
            controlChannel = f.channel();

            String handshake = "HOST_REGISTER|" + hostUsername + "|" + password + "\n";
            controlChannel.writeAndFlush(Unpooled.copiedBuffer(handshake, StandardCharsets.UTF_8));

        } catch (Exception e) {
            LanTunnelFabricClient.currentState = LanTunnelFabricClient.TunnelState.ERROR;
            sendChat(Text.literal("§c[LAN Tunnel] Không thể kết nối Relay Server: " + e.getMessage()));
            stop();
        }
    }

    public void stop() {
        if (controlChannel != null && controlChannel.isOpen()) controlChannel.close();
        if (workerGroup != null) workerGroup.shutdownGracefully();
    }

    private void sendChat(Text text) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.execute(() -> client.player.sendMessage(text, false));
        }
    }

    private class ControlChannelHandler extends ChannelInboundHandlerAdapter {
        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            ByteBuf in = (ByteBuf) msg;
            try {
                String response = in.toString(StandardCharsets.UTF_8).trim();
                for (String line : response.split("\n")) {
                    if (line.startsWith("ASSIGNED_ADDR|")) {
                        String publicAddr = line.substring("ASSIGNED_ADDR|".length());
                        LanTunnelFabricClient.publicAddress = publicAddr;
                        LanTunnelFabricClient.currentState = LanTunnelFabricClient.TunnelState.CONNECTED;

                        MinecraftClient client = MinecraftClient.getInstance();
                        if (LanTunnelFabricClient.config.autoCopyIpOnStart) {
                            client.execute(() -> client.keyboard.setClipboard(publicAddr));
                        }

                        // Tin nhắn chat có thể bấm để Copy IP
                        MutableText clickableIp = Text.literal("§e§n" + publicAddr)
                                .styled(style -> style
                                        .withClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD, publicAddr))
                                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Text.literal("§aNhấn để sao chép IP phòng"))));

                        sendChat(Text.literal("§a[LAN Tunnel] Phòng đã sẵn sàng! IP: ").append(clickableIp));
                    } else if (line.startsWith("NEW_PLAYER|")) {
                        String sessionId = line.substring("NEW_PLAYER|".length());
                        openDataBridge(sessionId);
                    }
                }
            } finally {
                in.release();
            }
        }
    }

    private void openDataBridge(String sessionId) {
        Bootstrap relayBootstrap = new Bootstrap();
        relayBootstrap.group(workerGroup)
                .channel(NioSocketChannel.class)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel relayCh) {
                        Bootstrap localBootstrap = new Bootstrap();
                        localBootstrap.group(workerGroup)
                                .channel(NioSocketChannel.class)
                                .handler(new ChannelInitializer<SocketChannel>() {
                                    @Override
                                    protected void initChannel(SocketChannel localCh) {
                                        localCh.pipeline().addLast(new ForwardHandler(relayCh));
                                    }
                                });

                        localBootstrap.connect("127.0.0.1", localLanPort).addListener((ChannelFuture future) -> {
                            if (future.isSuccess()) {
                                Channel localCh = future.channel();
                                relayCh.pipeline().addLast(new ForwardHandler(localCh));
                                String bindMsg = "BIND_SESSION|" + sessionId + "\n";
                                relayCh.writeAndFlush(Unpooled.copiedBuffer(bindMsg, StandardCharsets.UTF_8));
                            } else {
                                relayCh.close();
                            }
                        });
                    }
                });
        relayBootstrap.connect(relayHost, relayPort);
    }

    private static class ForwardHandler extends ChannelInboundHandlerAdapter {
        private final Channel outbound;
        public ForwardHandler(Channel outbound) { this.outbound = outbound; }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            if (outbound.isActive()) outbound.writeAndFlush(msg);
            else ((ByteBuf) msg).release();
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
            if (outbound.isActive()) outbound.close();
        }
    }
}
