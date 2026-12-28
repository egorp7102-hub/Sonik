# Aura Client version ports

The root project currently builds the full feature sets for Minecraft 1.21.11 and 1.21.4.

The isolated profiles in `versions/1.16.5` and `versions/26.3` establish independent toolchains and entrypoints:
- Minecraft 1.16.5: Fabric API 0.42.0+1.16, Yarn 1.16.5+build.10, Java 8 bytecode.
- Minecraft 26.3: Fabric API 0.170.0+26.3, unobfuscated Mojang names, Java 25 bytecode.

These two profiles are **compatibility foundations**, not feature-complete ports yet. Their build artifacts prove that the target-specific source and toolchain compile; they do not yet contain the full Aura HUD, menus, cosmetics, effects, cloud sync, and other features from the 1.21.x client. Do not advertise them as full releases until feature parity and in-game smoke tests are completed.

Build locally from the repository root:
- `gradle -p versions/1.16.5 build` (run Gradle on JDK 21+, output bytecode targets Java 8).
- `gradle -p versions/26.3 build` (requires JDK 25).

Minecraft 26.3 requires Java 25. The launcher must select a Java 25 runtime for 26.3.
