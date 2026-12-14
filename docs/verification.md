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

The tables use six independent pairs per condition, alternating which build went first. Times in each build column are medians. We also subtracted times within each pair and took the median of those differences. A negative saving means a longer wait. The stock test accepts **Click to Start** on the private display when the game reports it is ready. The tuned client advances automatically. We also check the time to the game's own loaded marker, before that prompt.

### Stock game and YIA Auto

Both clients started with an empty main menu preset, a 6 GiB Java heap limit and the same display settings at 2560 × 1440. We used the stock game engine with G1 and the server's required heap limit. The YIA runs used the published launcher’s game configuration. For both clients the test harness connected to the local server and checked when the game responded.

| Test | Stock | YIA Auto | YIA faster | Paired time saved |
| --- | ---: | ---: | ---: | ---: |
| Repeat from Join | 96.18 s | 35.55 s | 6/6 | 59.56 s |
| Repeat from launch | 112.14 s | 48.00 s | 6/6 | 62.46 s |
| Installed, cold from Join | 101.03 s | 43.04 s | 6/6 | 58.79 s |
| Installed, cold from launch | 117.22 s | 57.78 s | 6/6 | 58.67 s |
| Changed mod from Join | 96.38 s | 35.94 s | 6/6 | 57.06 s |
| Changed mod from launch | 112.48 s | 48.96 s | 6/6 | 61.10 s |

The launcher finished sooner in all 18 pairs from either starting point. All 36 launches kept the same mod order, completed Lua verification and had no Lua stack traces or buffer underflows. No run in this comparison hit the thermal cutoff.

**Where the time went on repeat joins**

| Interval | Stock | YIA Auto |
| --- | ---: | ---: |
| Launch to Join | 16.27 s | 12.90 s |
| Server mod reload | 12.17 s | 6.15 s |
| Queue exit to nearby streaming | 30.34 s | 12.19 s |
| Nearby streaming | 3.05 s | 2.90 s |
| Streaming complete to loading screen exit | 42.89 s | 5.98 s |
| Loading screen exit to responsive world | 4.72 s | 6.97 s |

The largest change came late in loading. Within the last part of the loading screen, the stock game waited about 34 seconds for outstanding assets. YIA waited about 1.2 seconds. A player who already gets through that step quickly has much less time to save there. As a check, we subtracted each run's own final asset wait and compared the remaining times from Join. The launcher was still ahead by about 26 seconds in the median pair. This calculation describes the recorded intervals. Actual loading work overlaps, and changing one stage can change another.

Some stages took longer on YIA. The startup Lua interval increased from 1.05 to 1.32 seconds. The delay between leaving the loading screen and seeing a responsive world also increased. The end-to-end timers include both costs. The rows show selected intervals. Adding their separate medians will give a different number from the overall median.

**Memory matters on smaller PCs.** With both heaps limited to 6 GiB, the median peak resident size of the whole game process went from 7.13 GiB on stock to 9.46 GiB on YIA for repeat joins. On cold joins it went from 7.14 to 10.17 GiB. Neither client used swap here. A PC with 16 GB and other applications running can behave differently. Start with Auto and leave room for the operating system.

### What the startup preset costs

We tested whether to enable the server pack in the regular game's main menu. In an initial check with all 300 enabled, the game put two translation mods first at login. We excluded that run because the order changed. For the matched test we kept those two out of the startup preset, then verified that all 300 server mods loaded in the same order on every connection. We left the subscriptions and game files alone.

| Stock game with a 6 GiB heap | 298 enabled at startup | Empty preset |
| --- | ---: | ---: |
| Launch to Join | 32.36 s | 16.07 s |
| Join to responsive world | 88.21 s | 95.48 s |
| Launch to responsive world | 120.49 s | 111.53 s |

The empty preset got into the world sooner in **all six pairs**, saving a median **10.34 s** overall. In every pair it spent longer after pressing Join. Timing just that screen would give the wrong recommendation. The largest startup saving was between the start of model loading and the menu. The launcher already uses a separate profile and does not copy your regular mod preset.

We repeated one pair after a thermal cutoff and another after detecting disk maintenance. Medians are calculated for each row separately. The median of paired differences can differ from the difference between medians.

### Compared with the earlier tuned client

This comparison covers the change players get when moving from our original 8 GiB setup to the launcher’s 6 GiB Auto profile. The launcher includes installation checks and additional loading changes. Changing both the loader and the heap in this comparison means we cannot credit a single patch for all of the difference.

| Test | Reference | YIA Auto | YIA faster | Paired time saved |
| --- | ---: | ---: | ---: | ---: |
| Repeat from Join | 39.85 s | 36.98 s | 6/6 | 2.39 s |
| Repeat from launch | 52.05 s | 49.55 s | 6/6 | 1.98 s |
| Installed, cold from Join | 48.41 s | 45.52 s | 4/6 | 2.52 s |
| Installed, cold from launch | 62.57 s | 60.46 s | 4/6 | 0.78 s |
| Changed mod from Join | 38.74 s | 36.20 s | 6/6 | 3.06 s |
| Changed mod from launch | 51.51 s | 49.42 s | 5/6 | 2.79 s |

On repeat joins the launcher used less resident memory. The median client peak fell from **12.57 GiB to 9.42 GiB**, including memory outside the Java heap. This PC had 64 GB of RAM and the clients used no swap. The launcher took a median **0.61 s longer** to reach Join in paired repeats. Most of the gain came during world setup before nearby map streaming. The wait from the end of streaming to the loading screen closing grew by a median **1.72 s** in the same pairs.

The cold result varied. A full launch could finish 1.81 s later or 6.62 s sooner than the reference. Heavy background disk activity affected the first cold and changed-mod pairs. The table includes those pairs. Omitting the first round still gives a lower median launch time for Auto in both cases. We excluded and repeated a separate block when drive maintenance ran during a test.

Setup and timing helpers ran only in the local test environment. We discarded and repeated pairs interrupted by thermal stops or disk maintenance. We kept slow completed runs. The local timing limit of four CPU threads can amplify the impact of concurrent asset loading. We cannot turn these results into a speedup estimate for a particular PC.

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

### Packaged launcher and stock

These six pairs used the public **0.1.0** launcher, the same eight physical cores and their SMT siblings, and a 6 GiB G1 heap on both sides. Stock kept its 240 FPS ceiling. We turned on the launcher's uncapped option for this test. Both clients loaded the same 300 server mods. We varied which client ran first.

| Rosewood | Stock | YIA Auto |
| --- | ---: | ---: |
| FPS | 134.67 | 334.76 |
| 1% low | 65.54 FPS | 137.26 FPS |
| p99 frame time | 12.19 ms | 6.13 ms |
| p99.9 frame time | 17.39 ms | 8.71 ms |
| Peak resident memory | 8.24 GiB | 10.85 GiB |

YIA had higher FPS and shorter p99 frame times in all six pairs. The median of the six FPS ratios was **2.49×**. The difference cost about **2.6 GiB** more resident memory across the two medians. The operating system reported no swap use for either client. A 16 GB PC with other programs running could run short of memory even with the same 6 GiB heap.

Each of the 12 fresh-character launches logged one `SyncIsoObject` packet error after the loading screen closed. All reached the crowd and completed the test. We saw zero of these errors in the 36 returning-character launches in the stock and Auto join comparison. The cause of the fresh-character error is still open.

In another run using a saved 180 FPS limit, the earlier tuned reference reached 179.97 FPS. The launcher's default setting respects the saved limit.

On the tuned reference, all 32 selected zombies followed three cycles of Horde Master Hold and Release. The second player appeared on 12 of 12 checked returns. Sampled zombie draws agreed with the unmodified drawing path. We could not reproduce every condition behind the original report of black silhouettes. Direct returns to an unloaded horde can still fail when server-side population rules keep nearby zombies from appearing.

The preview includes a display fix checked in 26 camera directions after resizing the window. With ZombieBuddy 2.3.4 and Viewpoint 0.1.7, a local test reached the game and switched into first person. The separately installed Viewpoint Interface disabled itself in our test. See [optional client mods](../README.md#optional-client-mods) for versions and limits.

## Platform coverage

* **Linux x64** passed installation from the official packages, the launcher controls, a real Steam menu visit and the local game tests above.
* **Windows x64** passed setup and verification of the extracted executable in Wine with a Windows Java 25 runtime, paths with spaces and a copy of Linux game data. We opened the interface at 1280 × 720, tested Steam argument parsing and verification with a simulated app ID and checked the memory controls. Wine supplied a commit reading but left several disk and paging counters unavailable.
* **Still needed** are native Windows installation, Windows gameplay, a Windows Steam login and timings on a 16 GB Windows machine during a long join. The exact release has not been used to log into the live server. Please report the screen that took longest together with the local timing file if you want to help.

## Reproducing the checks

Build the launcher and run the tests as described in the [README](../README.md#build-from-source). Setup verifies the game and four pinned packages, the generated classes and both frame-limit profiles. **Settings → Verify** repeats the checks on an installed client. The public tests use synthetic inputs and the build has no dependency on a private server.

For a personal comparison, keep the game, mod order, Workshop state, memory limit and frame cap unchanged. Alternate runs with **Use YIA loading and display fixes** enabled and disabled. Avoid changing the game window size with that setting off. Save each local timing report separately as the next visit replaces it. Compare the same stages, including the full launch time. With the extra fixes off, several intermediate stages have no markers. Report Workshop transfers separately. For FPS, use the same position, camera, zoom, graphics settings and nearby crowd. Record frame times as well as averages.
