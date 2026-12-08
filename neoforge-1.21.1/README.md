# LAN Tunnel — NeoForge 1.21.1

Standalone NeoForge 1.21.1 port of LAN Tunnel. This project is kept in its own directory so it does not overwrite the existing Fabric 1.20.1 project.

## Build

Requirements: JDK 21 and Gradle 8.8.

From this directory:

```bash
gradle --no-daemon clean build
```

The output JAR is written to `build/libs/`.

GitHub Actions builds this project on pushes to the `neoforge-1.21.1` branch and uploads the JAR as the `LanTunnel-NeoForge-1.21.1-v1.0` artifact.

## Notes

- The host authentication toggle is applied on the integrated-server thread.
- Host-name spoof checks run on the logical server tick and iterate over a snapshot of the player list to avoid concurrent modification when disconnecting a player.
- This source still needs an in-game test after a successful build, especially the two screen mixins and offline-mode join behavior.
