# Plag Núcleo — Fabric 26.2

Client-side Fabric mod. This module is isolated from the Android Plag Launcher project.

## Build
Requires JDK 25 and Gradle 9.x. Run:

```sh
gradle build
```

The output JAR is written to `build/libs/`.

## Current implementation
- Adds the text **Minecraft Plag Edition** to the Minecraft in-game title menu.
- Adds a Plag Núcleo button to that same menu.
- Targets Minecraft 26.2 and Fabric Loader 0.20.1+.

## Important limitation
This first source build does not yet identify remote players' launchers or draw their launcher icons. That requires a shared client/server custom-payload protocol; a client cannot reliably infer another player's launcher from their nickname. The launcher catalog must also use verified, redistributable icon assets. Unknown or unsupported clients must remain neutral rather than being guessed.
