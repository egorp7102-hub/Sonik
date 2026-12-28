# Aura Client version ports

The root project currently builds the full feature sets for Minecraft 1.21.11 and 1.21.4.

The isolated profiles in `versions/1.16.5` and `versions/26.3` establish independent toolchains and entrypoints:
- Minecraft 1.16.5: Fabric API 0.42.0+1.16, Yarn 1.16.5+build.10, Java 8 bytecode.
- Minecraft 26.3: Fabric API 0.170.0+26.3, unobfuscated Mojang names, Java 25 bytecode.

These two profiles are **preview compatibility ports**, not feature-complete releases. At this stage they show a small Aura version marker on the HUD and respond to the Right Shift key with a status message. They do not yet include the full Aura HUD, menus, cosmetics, effects, cloud sync, and other features from the 1.21.x client. Keep them marked as previews until feature parity and in-game smoke tests are completed.

Build locally from the repository root:
- `gradle -p versions/1.16.5 build` (run Gradle on JDK 21+, output bytecode targets Java 8).
- `gradle -p versions/26.3 build` (requires JDK 25).

Minecraft 26.3 requires Java 25. The launcher must select a Java 25 runtime for 26.3.
