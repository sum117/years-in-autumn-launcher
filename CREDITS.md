# Credits and distribution

Years in Autumn is a community launcher for [Project Zomboid](https://projectzomboid.com/) by The Indie Stone. The launcher is independent of The Indie Stone, Valve and the optimization projects. Their names identify the software this launcher works with.

## Client components

* [xD3I and the PZ Optimization contributors](https://github.com/xD3I/PZ_Optimization) provide the optimizer, Java agent, rendering paths and Lua precompiler. Setup uses [Build 42.23.0 at 25212dd7](https://github.com/xD3I/PZ_Optimization/releases/tag/b42.23.0-20261214-1517-25212dd7) or [Build 42.22.2 at 20f89d32](https://github.com/xD3I/PZ_Optimization/releases/tag/b42.22.2-20261120-2110-20f89d32). See the project's [benchmark guide](https://github.com/xD3I/PZ_Optimization/blob/master/docs/guide/benchmarks.md) for its own hardware and scenes.
* [MiniDoraCat and contributors](https://github.com/Minidoracat/MinidoracatJavaPatchFor42) provide client and texture fixes. Setup uses [0.3.15 for 42.23.0](https://github.com/Minidoracat/MinidoracatJavaPatchFor42/releases/tag/client-v0.3.15) and [0.3.9 for 42.22.2](https://github.com/Minidoracat/MinidoracatJavaPatchFor42/releases/tag/client-v0.3.9). YIA merges overlapping Standard methods with the optimizer locally. For 42.23 it also selects the low-memory texture wait loop on smaller systems.
* [ZombieBuddy by Zed](https://steamcommunity.com/sharedfiles/filedetails/?id=3619862853) supplies the optional Java mod loader. ZombieBuddy handles mod signatures and the player’s approval decisions.
* [Project Viewpoint by ellu and nrrk](https://steamcommunity.com/sharedfiles/filedetails/?id=3809306528) supplies the optional first-person camera. Install it and any compatible add-ons separately through Steam. YIA’s compatibility code is independent of the Viewpoint team. The launcher includes no copies of these mods.
* [OW2 ASM](https://asm.ow2.io/) provides the Java bytecode tools used to generate the local client. Setup uses ASM and ASM Tree 9.8. See the [ASM license](https://asm.ow2.io/license.html).
* The [Years in Autumn community](https://discord.gg/hCEdeJwNzq), [Horde Master](https://steamcommunity.com/sharedfiles/filedetails/?id=3838749657) and the authors of the [Workshop collection](https://steamcommunity.com/sharedfiles/filedetails/?id=3837825868) supply the server experience. Subscribe through Steam.

The launcher downloads the locked optimizer and ASM packages from their original hosts when you approve setup. The [42.23.0 package lock](https://github.com/sum117/years-in-autumn-launcher/blob/v0.2.0/resources/profiles/42.23.0/packages.lock) and [42.22.2 package lock](https://github.com/sum117/years-in-autumn-launcher/blob/v0.2.0/resources/profiles/packages.lock) give the exact URLs, sizes and SHA-256 digests. Each project retains its own terms. Your game, the downloaded packages, Workshop content and assembled client remain on your computer. Keep those files out of forks and redistributable builds.

## Design and tooling

* [Storm by guspuffygit](https://github.com/guspuffygit/project-zomboid-storm/blob/main/docs/launcher.md#join-timeline) informed how we separated launch and join stages. The [OneLife setup guide](https://onelifepz.com/guides/alternative-launcher-and-ram) informed the Steam entry point and memory guidance. Neither is required to run YIA.
* Years in Autumn supplied the banner and maple leaf badge. The name, community identity and artwork belong to Years in Autumn. The software license covers the launcher code. Please use your own branding for another server.
* [Barlow Condensed](https://github.com/jpt/barlow) by the Barlow Project Authors is included for the interface. [Jolly Lodger](https://fonts.google.com/specimen/Jolly+Lodger) by Font Diner appears in the banner. Font notices are in [third-party](third-party/).
* The standalone bootstrap uses the [Go](https://go.dev/) standard library and runtime. Player archives include the Go license and patent notice. The launcher uses the Java runtime supplied with your game.

## License

The original launcher, integration code and build scripts are available under the [MIT License](LICENSE). This license grants no rights to distribute the game or any other contributor's package.

## MiniDoraCat license notice

The upstream [0.3.15](https://github.com/Minidoracat/MinidoracatJavaPatchFor42/blob/client-v0.3.15/LICENSE) and [0.3.9](https://github.com/Minidoracat/MinidoracatJavaPatchFor42/blob/client-v0.3.9/LICENSE) packages use the following license.

```text
MIT License

Copyright (c) 2026 Minidoracat

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```
