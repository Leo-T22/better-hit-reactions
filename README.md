# Better Hit Reactions

A simple client-side mod that makes mobs and players lean and recoil when hit.

![A sword duel, an elephant taking two hits, and a creeper caught in a snowball fight](docs/better-hit-reactions.gif)

Land another hit mid-recoil and the next swing picks up the momentum of the last one. Damage, knockback and hitboxes stay the same.

## Installation

Choose the JAR for your Minecraft Java version and loader, then drop it into your client’s `mods` folder. Both **26.2** and **1.21.1** support **Fabric** and **NeoForge**. No server installation or Fabric API required.

## Compatibility

Better Hit Reactions supports **Entity Model Features (EMF)**, **GeckoLib** and **Citadel**, including the version bundled with Alex’s Mobs Continued. All three are optional.

When the mod can identify a mob’s torso and legs, the upper body can recoil while the legs keep walking. Some mobs lean as a whole. Custom renderers may need an adapter.

Found a mob that bends in the wrong place? A short side-view clip helps. [Report a compatibility issue or contribute a fix](CONTRIBUTING.md).

## Development

| Minecraft | Branch | Gradle JDK | Minecraft JDK |
| --- | --- | --- | --- |
| 26.2 | [`main`](https://github.com/Leo-T22/better-hit-reactions/tree/main) | 25 | 25 |
| 1.21.1 | [`1.21.1`](https://github.com/Leo-T22/better-hit-reactions/tree/1.21.1) | 25 | 21 |

Set `JAVA_HOME` to JDK 25. If Gradle can’t find JDK 21 on the 1.21.1 branch, set `org.gradle.java.installations.paths` to its location in your user Gradle properties.

Run these commands from the project root. On Windows, use `gradlew.bat` in place of `./gradlew`.

```sh
./gradlew build
./gradlew :fabric:runClient
./gradlew :neoforge:runClient
```

The build runs the shared animation tests through Fabric and writes the JARs to `fabric/build/libs` and `neoforge/build/libs`. The development clients keep separate worlds.

Both loaders share the [animation code](common/src/main/java/dev/hitsparks). The internal mod ID is `hitsparks`.

## License

All rights reserved. Modpacks may reference the mod only if each user downloads it directly from a platform where the author published that release. No bundled JARs, reuploads, or mirrors. See the [license](LICENSE) for details. Game assets shown in the icon and gameplay footage belong to their respective owners.
