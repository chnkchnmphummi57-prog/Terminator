# TERMINATOR 0.3.0 — development build

Fabric mod source for Minecraft Java 1.21.11 / Java 21. Single-player and LAN use the integrated server.

## Included in this development package

- Registered persistent Terminator entity with 200 HP and zero armor.
- Server-side commands for spawning configurable bot counts, starting/stopping the hunt, selecting all players or one player, timer configuration, movement multiplier and chunk radius.
- Default 15-minute survival timer, Ender Dragon victory detection, and Terminator death victory detection.
- Manual respawn through `/terminator respawn`; dead bots do not automatically return.
- Long-distance waypoint pursuit with forced chunks around each bot (default radius 1 chunk).
- Rough dimension-switch behavior: constructs a Nether portal when it detects a target in the other conventional dimension, and uses a direct End-portal-block approximation for End travel.
- Flight-style vertical pursuit using no-gravity movement when the target is fall-flying or far above/below (visual Elytra equipment is not included).
- Configurable movement multiplier (default 3x) and close-range circling/jump movement.
- Basic obstacle mining that clears one breakable block at a time. It avoids bedrock, portal blocks and block-entity containers.
- 100 seconds of active pursuit followed by a 10-second stun/cooldown.
- Three randomized Terminator texture variants selected per entity.
- `/terminator radar` prints nearest loaded Terminator distance, direction, coordinates, heat and stun state.

## Commands

```text
/terminator spawn [count]
/terminator start [delaySeconds]
/terminator stop
/terminator target all
/terminator target <onlinePlayer>
/terminator timer <seconds>
/terminator timer off
/terminator speed <0.5..8.0>
/terminator chunks <0..2>
/terminator radar
/terminator respawn [count]
/terminator remove
/terminator status
```

Commands require permission level 2 (cheats/operator permissions).

## Build

- Install a Java 21 JDK.
- Install Gradle 9.2.1 or newer.
- From this directory run `gradle build`.
- The remapped mod JAR should be in `build/libs/`.

## Important limitations / not implemented yet

This is an intentionally rough feature pass, not a verified complete release. It has not been compiled or launched in Minecraft in this environment. Check mappings/API compatibility and fix compile errors before use.

- The entity currently uses a zombie renderer/model with randomized custom textures, not a true player renderer/skin system.
- The radar is a chat-based directional tracker, not a filled-map/map-art HUD yet.
- Chunk loading is local to each Terminator; waypoint navigation is limited by vanilla navigation and does not guarantee truly infinite-world routing.
- Mining is a simple obstruction-clearing approximation, not full pickaxe mining simulation.
- End portal travel is a rough direct-block approximation; it does not search for the nearest stronghold or locate existing portal rooms. The Nether portal builder also needs in-game testing.
- Flight pursuit is a no-gravity movement approximation, not a real Elytra gliding controller. Teleport interception and full underwater/vehicle navigation are not implemented in this pass.
- The Terminator does not yet have its requested equipment-based combat/attack automation. Its attack-damage attribute is zero in this build.
- The 100-second heat clock currently counts active target pursuit, not confirmed successful hits.
- Challenge state is held in runtime memory and may reset when the world/server is restarted.

This project is a source package. No compiled JAR is included or claimed to be tested.
