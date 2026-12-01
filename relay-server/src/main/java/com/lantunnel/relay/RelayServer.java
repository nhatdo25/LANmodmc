package com.lantunnel.relay;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.channel.*;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.LineBasedFrameDecoder;
import io.netty.handler.codec.string.StringDecoder;
import io.netty.handler.codec.string.StringEncoder;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class RelayServer {
    private final Properties config = new Properties();
    private final EventLoopGroup bossGroup = new NioEventLoopGroup(1);
    private final EventLoopGroup workerGroup = new NioEventLoopGroup();
    private final Map<String, Room> roomsById = new ConcurrentHashMap<>();
    private final Map<String, PendingSession> pendingSessions = new ConcurrentHashMap<>();
    private final Set<Integer> allocatedPorts = ConcurrentHashMap.newKeySet();

    private String publicIp;
    private int controlPort;
    private int portStart;
    private int portEnd;
    private int maxRooms;
    private int pendingTimeoutSeconds;
    private Channel controlListener;

    public static void main(String[] args) throws Exception {
        RelayServer server = new RelayServer();
        server.start();
    }

    private void start() throws Exception {
        loadConfig();
        ServerBootstrap bootstrap = new ServerBootstrap()
                .group(bossGroup, workerGroup)
                .channel(NioServerSocketChannel.class)
                .childOption(ChannelOption.TCP_NODELAY, true)
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.pipeline().addLast("lineFrame", new LineBasedFrameDecoder(4096));
                        ch.pipeline().addLast("stringDecoder", new StringDecoder(StandardCharsets.UTF_8));
                        ch.pipeline().addLast("stringEncoder", new StringEncoder(StandardCharsets.UTF_8));
                        ch.pipeline().addLast("control", new ControlHandler());
                    }
                });

        controlListener = bootstrap.bind(new InetSocketAddress("0.0.0.0", controlPort)).sync().channel();
        System.out.printf("LAN Tunnel Relay listening on 0.0.0.0:%d; public-ip=%s%n", controlPort, publicIp);
        Runtime.getRuntime().addShutdownHook(new Thread(this::shutdown));
        controlListener.closeFuture().sync();
    }

    private void loadConfig() throws IOException {
        Path path = Path.of("relay-config.properties");
        if (Files.notExists(path)) {
            try (InputStream in = RelayServer.class.getResourceAsStream("/relay-config.properties")) {
                if (in == null) throw new IOException("Missing default relay-config.properties");
                Files.copy(Path.of(RelayServer.class.getResource("/relay-config.properties").getPath()), path);
            } catch (Exception copyFailure) {
                Properties defaults = new Properties();
                defaults.setProperty("public-ip", "127.0.0.1");
                defaults.setProperty("control-port", "25575");
                defaults.setProperty("port-range-start", "30000");
                defaults.setProperty("port-range-end", "31000");
                defaults.setProperty("max-rooms", "50");
                defaults.setProperty("pending-timeout-seconds", "10");
                try (var out = Files.newOutputStream(path)) {
                    defaults.store(out, "LAN Tunnel Relay configuration");
                }
            }
        }
        try (InputStream in = Files.newInputStream(path)) {
            config.load(in);
        }
        publicIp = config.getProperty("public-ip", "127.0.0.1").trim();
        controlPort = integer("control-port", 25575);
        portStart = integer("port-range-start", 30000);
        portEnd = integer("port-range-end", 31000);
        maxRooms = integer("max-rooms", 50);
        pendingTimeoutSeconds = integer("pending-timeout-seconds", 10);
        if (controlPort < 1 || controlPort > 65535 || portStart < 1 || portEnd > 65535
                || portStart > portEnd || maxRooms < 1 || pendingTimeoutSeconds < 1) {
            throw new IllegalArgumentException("Invalid relay-config.properties values");
        }
    }

    private int integer(String key, int fallback) {
        return Integer.parseInt(config.getProperty(key, Integer.toString(fallback)).trim());
    }

    private synchronized int allocatePort() {
        for (int port = portStart; port <= portEnd; port++) {
            if (allocatedPorts.add(port)) return port;
        }
        return -1;
    }

    private synchronized void releasePort(int port) {
        allocatedPorts.remove(port);
    }

    private final class ControlHandler extends SimpleChannelInboundHandler<String> {
        @Override
        protected void channelRead0(ChannelHandlerContext ctx, String rawLine) {
            String line = rawLine.trim();
            if (line.isEmpty()) return;
            String[] parts = line.split("\\|", 3);
            switch (parts[0]) {
                case "HOST_REGISTER" -> {
                    if (parts.length < 2 || parts[1].isBlank()) {
                        sendLine(ctx, "ERROR|INVALID_HOSTNAME");
                        return;
                    }
                    registerHost(ctx, parts[1], parts.length == 3 ? parts[2] : "");
                }
                case "BIND_SESSION" -> {
                    if (parts.length != 2 || parts[1].isBlank()) {
                        sendLine(ctx, "ERROR|INVALID_SESSION");
                        return;
                    }
                    bindSession(ctx, parts[1]);
                }
                default -> sendLine(ctx, "ERROR|UNKNOWN_COMMAND");
            }
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
            Room room = findRoomByControl(ctx.channel());
            if (room != null) {
                System.out.println("Host disconnected; closing room " + room.id);
                closeRoom(room);
            }
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            System.err.println("Control connection error: " + cause.getMessage());
            ctx.close();
        }
    }

    private void registerHost(ChannelHandlerContext ctx, String username, String password) {
        if (roomsById.size() >= maxRooms) {
            sendLine(ctx, "ERROR|ROOM_LIMIT");
            ctx.close();
            return;
        }
        int port = allocatePort();
        if (port < 0) {
            sendLine(ctx, "ERROR|NO_PORTS_AVAILABLE");
            ctx.close();
            return;
        }

        Room room = new Room(UUID.randomUUID().toString(), username, password, ctx.channel(), port);
        ServerBootstrap playerBootstrap = new ServerBootstrap()
                .group(bossGroup, workerGroup)
                .channel(NioServerSocketChannel.class)
                .childOption(ChannelOption.TCP_NODELAY, true)
                .childOption(ChannelOption.AUTO_READ, true)
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.config().setAutoRead(false);
                        ch.pipeline().addLast("playerPipe", new PlayerPipeHandler());
                    }
                });

        try {
            room.playerListener = playerBootstrap.bind(new InetSocketAddress("0.0.0.0", port)).sync().channel();
            roomsById.put(room.id, room);
            sendLine(ctx, "ASSIGNED_ADDR|" + publicIp + ":" + port);
            System.out.printf("Room %s registered for %s on port %d%n", room.id, username, port);
        } catch (Exception e) {
            releasePort(port);
            sendLine(ctx, "ERROR|PORT_BIND_FAILED");
            ctx.close();
        }
    }

    private void bindSession(ChannelHandlerContext ctx, String sessionId) {
        PendingSession pending = pendingSessions.remove(sessionId);
        if (pending == null || !pending.room.hostChannel.isActive()) {
            sendLine(ctx, "ERROR|SESSION_NOT_FOUND");
            ctx.close();
            return;
        }
        if (!pending.bound.compareAndSet(false, true)) {
            sendLine(ctx, "ERROR|SESSION_ALREADY_BOUND");
            ctx.close();
            return;
        }
        pending.timeout.cancel(false);
        Channel player = pending.playerChannel;
        Channel bridge = ctx.channel();
        pending.room.sessions.remove(pending);
        pending.room.sessions.add(pending);

        ChannelPipeline pipeline = bridge.pipeline();
        pipeline.remove("lineFrame");
        pipeline.remove("stringDecoder");
        pipeline.remove("stringEncoder");
        pipeline.addLast("rawBridge", new BridgePipeHandler(player));
        player.closeFuture().addListener(f -> bridge.close());
        bridge.closeFuture().addListener(f -> player.close());
        player.config().setAutoRead(true);
        System.out.println("Bound player session " + sessionId);
    }

    private void sendLine(ChannelHandlerContext ctx, String line) {
        if (ctx.channel().isActive()) ctx.writeAndFlush(line + "\n");
    }

    private Room findRoomByControl(Channel channel) {
        for (Room room : roomsById.values()) {
            if (room.hostChannel == channel) return room;
        }
        return null;
    }

    private void closeRoom(Room room) {
        if (!room.closed.compareAndSet(false, true)) return;
        roomsById.remove(room.id);
        if (room.playerListener != null) room.playerListener.close();
        releasePort(room.port);
        for (PendingSession session : room.sessions) {
            pendingSessions.remove(session.id, session);
            if (session.timeout != null) session.timeout.cancel(false);
            session.playerChannel.close();
            if (session.bridgeChannel != null) session.bridgeChannel.close();
        }
        room.sessions.clear();
    }

    private void shutdown() {
        for (Room room : roomsById.values()) closeRoom(room);
        if (controlListener != null) controlListener.close();
        bossGroup.shutdownGracefully();
        workerGroup.shutdownGracefully();
    }

    private final class PlayerPipeHandler extends ChannelInboundHandlerAdapter {
        private PendingSession session;

        @Override
        public void channelActive(ChannelHandlerContext ctx) {
            Room room = findRoomByPort(ctx.channel().localAddress());
            if (room == null || !room.hostChannel.isActive()) {
                ctx.close();
                return;
            }
            String id = UUID.randomUUID().toString();
            session = new PendingSession(id, room, ctx.channel());
            room.sessions.add(session);
            pendingSessions.put(id, session);
            session.timeout = ctx.executor().schedule(() -> {
                if (pendingSessions.remove(id, session)) {
                    room.sessions.remove(session);
                    ctx.close();
                    System.out.println("Expired unbound session " + id);
                }
            }, pendingTimeoutSeconds, TimeUnit.SECONDS);
            sendLine(room.hostChannel.pipeline().context("control"), "NEW_PLAYER|" + id);
            System.out.println("Pending player session " + id + " for room " + room.id);
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            if (session == null || session.bridgeChannel == null) {
                ((ByteBuf) msg).release();
                return;
            }
            session.bridgeChannel.writeAndFlush(msg).addListener(f -> {
                if (!f.isSuccess()) ctx.close();
            });
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
            if (session != null) {
                pendingSessions.remove(session.id, session);
                session.room.sessions.remove(session);
                if (session.bridgeChannel != null) session.bridgeChannel.close();
            }
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            ctx.close();
        }
    }

    private Room findRoomByPort(SocketAddressAddress address) { return null; }

    private Room findRoomByPort(java.net.SocketAddress address) {
        if (!(address instanceof InetSocketAddress inet)) return null;
        int port = inet.getPort();
        for (Room room : roomsById.values()) if (room.port == port) return room;
        return null;
    }

    private final class BridgePipeHandler extends ChannelInboundHandlerAdapter {
        private final Channel player;

        private BridgePipeHandler(Channel player) {
            this.player = player;
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            player.writeAndFlush(msg).addListener(f -> {
                if (!f.isSuccess()) ctx.close();
            });
        }

        @Override
        public void channelInactive(ChannelHandlerContext ctx) {
            player.close();
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            ctx.close();
            player.close();
        }
    }

    private static final class Room {
        final String id;
        final String username;
        @SuppressWarnings("unused") final String password;
        final Channel hostChannel;
        final int port;
        final Set<PendingSession> sessions = ConcurrentHashMap.newKeySet();
        final AtomicBoolean closed = new AtomicBoolean();
        volatile Channel playerListener;

        Room(String id, String username, String password, Channel hostChannel, int port) {
            this.id = id;
            this.username = username;
            this.password = password;
            this.hostChannel = hostChannel;
            this.port = port;
        }
    }

    private static final class PendingSession {
        final String id;
        final Room room;
        final Channel playerChannel;
        final AtomicBoolean bound = new AtomicBoolean();
        volatile java.util.concurrent.ScheduledFuture<?> timeout;
        volatile Channel bridgeChannel;

        PendingSession(String id, Room room, Channel playerChannel) {
            this.id = id;
            this.room = room;
            this.playerChannel = playerChannel;
        }
    }
}
