# LAN Tunnel Relay Server

Standalone Java 17 + Netty TCP relay for the LAN Tunnel Fabric client. This is an independent Gradle project inside the `LANmodmc` repository; it does not change the Fabric mod's root Gradle build.

## Build

Requires Java 17+ and Gradle 8.5+.

```bash
cd relay-server
gradle build --no-daemon
java -jar build/libs/relay-server.jar
```

The first startup creates `relay-config.properties` in the current working directory if it does not exist. Edit `public-ip` to the VPS public IPv4 address or DNS name before allowing players to connect.

## Configuration

```properties
public-ip=YOUR_VPS_PUBLIC_IP_OR_DOMAIN
control-port=25575
port-range-start=30000
port-range-end=31000
max-rooms=50
pending-timeout-seconds=10
```

The relay binds the control listener and allocated player listeners to `0.0.0.0`. The public address is only the address announced to the host client; it does not configure DNS or firewall rules for you.

## Firewall

On Ubuntu with UFW:

```bash
sudo ufw allow 25575/tcp
sudo ufw allow 30000:31000/tcp
sudo ufw status
```

Also open the same TCP ports in your VPS/cloud-provider firewall or security group. Point your DNS record (if using a domain) at the VPS public IP.

## Wire protocol

- Host control connection: `HOST_REGISTER|<hostUsername>|<roomPassword>\n`
- Relay response: `ASSIGNED_ADDR|<public-ip>:<assignedPort>\n`
- Player arrival notification: `NEW_PLAYER|<sessionId>\n`
- Host bridge connection: `BIND_SESSION|<sessionId>\n`
- Once bound, the bridge and player sockets carry unmodified raw TCP bytes in both directions.

The relay uses UUID session IDs, a 10-second pending-bind timeout, a configurable room cap, and releases the room's listener and sessions when the host control connection closes. A non-empty room password is currently accepted and retained as room metadata, but is **not enforced** by the relay; this implementation transparently forwards Minecraft traffic and does not inspect or modify Minecraft handshake/login packets.

## GitHub Actions

The `Build LAN Tunnel Relay Server` workflow runs when files under `relay-server/` change or when manually dispatched. It builds the fat JAR and uploads it as the `relay-server` artifact.

## Important deployment note

The Minecraft mod must use the same control hostname/IP and control port (`25575`) and must implement the exact `NEW_PLAYER` / `BIND_SESSION` flow above. The relay cannot fix an invalid hostname configured in the client. If the client reports `No such host is known`, check DNS and the mod's relay address first.
