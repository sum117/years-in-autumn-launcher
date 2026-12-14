# What we tested

This page describes the preview for Project Zomboid **42.22.2**. The performance tests used Linux x64, a Ryzen 9 9950X3D, 64 GB of RAM, an RTX 5070 Ti and NVMe storage. A slower drive, a different CPU or less available RAM can change which stage takes longest.

## Getting into the game

First setup builds a private game copy. On one clean Linux setup the extracted launcher found Steam, downloaded the four pinned packages, verified and assembled the client in **23 seconds**. Steam, the game and the mods were already installed. Give the Workshop time to finish on a new PC. We have no measurement for installing the entire collection from scratch.

The signed-in Steam test on Linux used an isolated player folder and four CPU threads. It used the same game code as this preview, before the launcher added the optional Interface warning and interval summaries. Steam initialized in 4 seconds and the game reached the menu in 19 seconds from launch. It closed normally without connecting. An earlier Linux preview also reached the live world in a player test. Its successful connection took 27 seconds from the game's login request to the loading screen closing. This excludes a previous login retry, time spent entering account details and the final fade. The preview used 299 active mods. These single observations have different starting and ending points.

### Matched joins

The remaining join tests used a private multiplayer server on the same computer. The local test set contained 300 active mods in the same order on both sides, with the game's Lua checksums enabled. Steam, real network latency, queueing on a public server and Workshop transfers are outside this measurement.

* **From launch** starts before the client command and includes the launcher’s checks on a prepared installation, where applicable. It includes the time to reach the menu and join. Each run started a new client and server. Server startup finished before we started the timer.
* **From Join** starts when the game received the command to connect from the main menu. Both timers stop after the player and map are available, the fade clears, the game draws another frame and it answers another request. The player's local report ends earlier at the loading screen exit.
* **Mod reload** runs from the first server mod entry to the server script initialization event. It includes file discovery, translations, item definitions, animation data and startup events. Only part of this interval is spent reading Lua.
* **Installed, cold** uses installed game and mod files, a returning character and no warmed optimizer cache. We evicted file data only for the isolated test copy and sampled page residency before launch. **Repeat** starts from a previously played profile with warm optimizer caches. **Changed mod** starts the same way, with one shared Lua source updated on both sides. We checked that the updated value ran on both the server and the client.

The join comparison gives both clients the same four hardware threads while reporting the normal 16-thread game CPU assignment to the VM. The separate server had its own CPU allocation. The clients run continuously during the measured interval. Background disk activity can still affect these numbers.

The 6 GiB Auto profile completed all three scenarios with the same ordered mod list as the 8 GiB tuned reference. We have seen a cold start where Auto finished later. A player with a long Windows wait should measure their own stages before drawing conclusions from Linux results.

### What changed in the loader

We isolated local file reading and parsing in six comparison runs. These numbers describe the test corpus on this machine. A join reads a subset of those files and may overlap other work. You cannot add these numbers to predict time saved on a join.

| Operation | Earlier path | YIA path | Check |
| --- | ---: | ---: | --- |
| Read Lua source | 164 ms | 74 ms | Identical text from 7,586 files |
| Parse Lua source | 2.18 s | 1.61 s | 90,643 matching compiled functions |
| Read definitions | 185 ms | 106 ms | Identical text from 9,426 files |

The median allocation for reading the Lua corpus fell from 730 MiB to 168 MiB. Definition reading fell from 393 MiB to 226 MiB. This counts temporary allocations across each test. It does not tell us how much RAM the whole game will need. A separate check against the game also found matching results on 4,028 item queries.

## Frame rates and visibility

The FPS scene places the Horde Master camera over a moving crowd of about 150 zombies in Rosewood at **2560 × 1440 and 1× zoom**. FPS is based on completed frame swaps. We give the median of the per-launch results after warming up for 45 seconds and recording three 12-second windows per launch. The 1% low uses the mean duration of the slowest 1% of frames. Lower p99 frame times indicate fewer long frames.

The earlier matched comparison gave the stock client and the tuned reference the same eight physical cores and their SMT siblings. Across six boots each, stock reached 135.92 FPS with a 12.39 ms p99 and the tuned reference reached 330.85 FPS with a 6.63 ms p99. We used the stock game engine with a 6 GiB heap to meet the server requirement. Stock kept its 240 FPS ceiling and the 8 GiB tuned reference ran uncapped. Both used G1 garbage collection. One tuned launch dropped to 65 FPS over its worst rolling second. Four additional runs stopped at the lab's thermal limit. This scene differs from the upstream driving, weather and city benchmarks. The launcher keeps the player's frame limit by default.

The reference uses a fixed 8 GiB heap and an uncapped game. With the player's saved 180 FPS limit, a separate launch measured 179.97 FPS. Auto uses a smaller initial heap and keeps the saved limit by default. These reference numbers do not predict FPS with Auto or with optional camera mods.

On the tuned reference, all 32 selected zombies followed three cycles of Horde Master Hold and Release. The second player appeared on 12 of 12 checked returns. Sampled zombie draws agreed with the unmodified drawing path. We could not reproduce every condition behind the original report of black silhouettes. Direct returns to an unloaded horde can still fail when server-side population rules keep nearby zombies from appearing.

The preview includes a display fix checked in 26 camera directions after resizing the window. With ZombieBuddy 2.3.4 and Viewpoint 0.1.7, a local test reached the game and switched into first person. The separately installed Viewpoint Interface disabled itself in our test. See [optional client mods](../README.md#optional-client-mods) for versions and limits.

## Platform coverage

* **Linux x64** passed installation from the official packages, the launcher controls, a real Steam menu visit and the local game tests above.
* **Windows x64** passed setup and verification of the extracted executable in Wine with a Windows Java 25 runtime, paths with spaces and a copy of Linux game data. We opened the interface at 1280 × 720, tested Steam argument parsing and verification with a simulated app ID and checked the memory controls. Wine supplied a commit reading but left several disk and paging counters unavailable.
* **Still needed** are native Windows installation, Windows gameplay, a Windows Steam login and timings on a 16 GB Windows machine during a long join. The exact release has not been used to log into the live server. Please report the screen that took longest together with the local timing file if you want to help.

## Reproducing the checks

Build the launcher and run the tests as described in the [README](../README.md#build-from-source). Setup verifies the game and four pinned packages, the generated classes and both frame-limit profiles. **Settings → Verify** repeats the checks on an installed client. The public tests use synthetic inputs and the build has no dependency on a private server.

For a personal comparison, keep the game, mod order, Workshop state, memory limit and frame cap unchanged. Alternate runs with **Use YIA loading and display fixes** enabled and disabled. Avoid changing the game window size with that setting off. Save each local timing report separately as the next visit replaces it. Compare the same stages, including the full launch time. With the extra fixes off, several intermediate stages have no markers. Report Workshop transfers separately. For FPS, use the same position, camera, zoom, graphics settings and nearby crowd. Record frame times as well as averages.
