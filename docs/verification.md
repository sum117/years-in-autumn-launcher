# What we tested

We report the two game builds separately. The local tests used Linux x64, a Ryzen 9 9950X3D, 64 GB of RAM, an RTX 5070 Ti and NVMe storage. Steam downloads, network conditions and a different PC can change the results.

## Checks for 0.2.5

**Server file check.** We ran a full offline setup on Linux from the installed 42.23.0 game. All reference files and generated classes matched their pinned hashes, and all four agent and settings checks passed. In an earlier check of the same patched class on the real 42.23 file loader, an add-on without `media` files no longer brought ZombieBuddy into a join. We have not repeated the kick and the fix against a live server.

**Settings.** Tests cover a new folder, an older folder, a second import, unreadable, empty and linked files, and a YIA folder linked to the normal one. They compare the normal `Zomboid` folder before and after. We opened the launcher in a virtual Linux display and used the import, the one-time question and the memory window. We have not looked at the result inside the running game or on Windows.

**Memory for the normal game.** We ran the 42.23 Linux `ProjectZomboid64` with stand-ins for Steam and the game. It read `ProjectZomboid64.json` and gave Java 3072 MB. A bare `-Xmx8g` changed nothing. `-Xmx5g --` gave 5120 MB. A second set of dashes stopped it from starting. The launcher also prefers a file named `ProjectZomboid64.site.json`. YIA does not write one, because it has to be a complete copy and would go stale when an update changes the original. We have not run the Windows launcher.

## Returning to a crowd on 42.23.0

These observations used the 0.2.0 preview on Linux, a local NoSteam server with 299 modules and Community 0.8.10.16. The observer used the tuned client. The guest used the stock game. Version 0.2.1 adds connection reporting outside the game. These checks do not cover native Windows or live Steam multiplayer.

* **Rapid travel with a second player.** We checked the same guest's position, identity and rendered appearance across 13 completed returns over two visits. The guest was visible on every completed return. One additional trial ended when the guest died. On the final rapid return, the guest was visible after 1.15 seconds. At 3.16 seconds all 40 nearby server zombies matched ready client models.
* **Horde Master.** In a separate trial before the guest joined, five batches of 100 brought the nearby count to 523 including existing zombies. We saw shadows at first. Of 510 eligible models, 124 had ready data at 0.52 seconds and all 510 at 1.68 seconds. We checked outfits in the captured frames. Loading time varies by system.
* **Returning to an unloaded area.** Direct entry left 11 live zombies near the center after 19 seconds. After leaving and returning via a point 40 tiles south first, we counted 529 nearby on two visits. These are area counts. They cannot establish individual zombie identity. For staff using the RTS camera, bookmark a clear outer point, let the street load and approach the center in stages. The launcher leaves teleport destinations and player safety rules alone.

## Project Zomboid 42.23.0

The tuned build pairs [xD3I's 42.23 optimizer](https://github.com/xD3I/PZ_Optimization/releases/tag/b42.23.0-20261214-1517-25212dd7) with [MiniDoraCat 0.3.15](https://github.com/Minidoracat/MinidoracatJavaPatchFor42/releases/tag/client-v0.3.15). The installer accepts revision `bda9fe80f6` by the game JAR's SHA-256. **Use installed Steam files without optimizers** starts the same game with a separate YIA profile and no Java agents.

### Scope of testing

The prepared 42.23.0 client matched all 2,018 files in the tuned reference. We also checked the loading classes, the YIA bridge, JVM switches and effective configuration with capped and uncapped profiles. The two game builds have different reference files. The sample results for 42.22.2 below belong only to that older build.

For client mods we exercised both supported Steam directory layouts with local and Workshop fixtures. The scanner examined enabled Workshop Java mod metadata when ZombieBuddy was selected. A disabled add-on or a local copy taking precedence kept the Workshop version out of the scan. These checks did not run add-on code. We checked the updated [Viewpoint](https://steamcommunity.com/sharedfiles/filedetails/?id=3809306528) metadata and internal build identifier. The 0.1.7.1 release lists 42.22 through 42.23. Near Vegetation 0.3.17, Shelves 0.4.9 and BloodFX 1.6.1 still list 42.22 as their maximum.

### How we combined the optimizers

In the original 42.23.0 optimizer profile, 508 game classes came from xD3I. The current build loads 496 of them directly and merges the 12 classes that both projects change. These include world streaming, character models, textures and room lookup. We compared the generated methods with the pinned input files. All 42 calls to MiniDoraCat helpers were present in the same order across 21 methods. Another 3,185 methods matched the optimizer after removing debug information and stack frames. The launcher keeps the game's zombie model selection, object synchronization and Lua checksum code.

With loading fixes on and off, the game runtime applied 22 MiniDoraCat classes with zero mismatches. The bridge checked the input of each shared class before installing the locally generated copy. The startup test included both saved and uncapped FPS settings.

We checked the two texture wait loops separately. We used the generated branch with the original loops, replacing the two allocation reads with counters that returned zero. At 64 MiB only the low-memory path ran. At 4 GiB only the Standard path ran. We reversed the order and got the same result.

### Changes since 42.22.2

We compared the earlier FPS reference with both profiles in this release. The 42.22.2 profile still uses the original hashes for all 1,876 runtime files. Both profiles retain the 36 base options, 66 optimizer overrides, six base JVM arguments and agent order. The 42.23 profile adds one texture setting. The memory slider and the frame cap can override the baseline at launch.

All ten previous shared classes are still merged. The new overlap includes `IsoGameCharacter` and `IsoGridSquare`. All ten loading and display classes remain in the optional set. Seven have new hashes for the updated game or fixes.

We compared the targets inside both pinned MiniDoraCat JARs. Seventeen of the original 19 are still present. [MiniDoraCat’s 0.3.15 release notes](https://github.com/Minidoracat/MinidoracatJavaPatchFor42/releases/tag/client-v0.3.15) explain why the patches for `VehiclePacket` and `VirtualVehicle` were retired. The game now handles the driver position and vehicle part fixes. The new set adds five targets covering character and inventory state, tile placement and map symbols. We did not independently road-test the two vehicle cases.

### The server pack

The stock 42.23.0 Linux client joined an isolated dedicated server with all 299 mod IDs in order. On the first visit we created a disposable character and walked. After a server restart the saved character returned at the same position with the same inventory count, and both endpoints agreed on the next movement. The Lua checksum completed on both visits. The host ran the curated server patches. These were local NoSteam checks with a diagnostic observer. An interrupted reconnect during a temperature stop was excluded. Neither successful session logged a Lua stack trace or a buffer underflow. Both had a brief missing-player message during connection. Observing a single player cannot establish how well other characters remain visible.

The multiplayer checks used a fixed release snapshot with the same server mod files on the client and the dedicated server. It contained 299 mod IDs from 250 Workshop items. Later Workshop changes, including the separate Lifestyle update, fall outside this snapshot. Steam applies current updates during normal use.

The tuned client with the repaired index entered a new world on 42.23.0 through the launcher's generated command. It used a local address, an isolated player folder and a diagnostic observer. The menu loaded no mods. The server reload logged 299 mod IDs in order, 3,962 definitions, 1,862 shared Lua files and 2,944 client Lua files. The optimizer reported 5,153 compilations with no compiler failures. The YIA artwork appeared and the game completed the Lua checksum, loaded the character and responded after the fade. Neither endpoint logged a Lua stack trace, buffer underflow or packet exception. Both stock and YIA logged a brief missing-player message and an object mismatch. The host saved the character when we stopped for a competing game. This visit did not include a measured walk.

On this visit the cache held all 3,624 animation files. We checked the SHA-256 of every file against a complete cache from another 42.23.0 installation using the same optimizer. The content and duplicate counts matched across 659,477,253 bytes. The comparison uses the optimizer's file format. Stock has no such cache.

On a new client and server process, the saved character returned without character creation. Both endpoints started at the saved position, agreed on the 1.27-tile walk and reported the same final coordinates. The inventory count was ten before and after the walk. The game loaded the same 299 server mods in order. No cached animation files changed. The last in-game counters showed 2,188 hits and no misses, writes or errors. That counter is periodic and does not measure the size of the whole cache.

### Viewpoint and ZombieBuddy on Linux

A private test with ZombieBuddy 2.3.4 and Viewpoint 0.1.7.1 used the original Workshop JAR with isolated approval. We checked the keyboard cursor alias, the separate gamepad event and the building script's initialization. We used the O key to switch into first person and back, opened the inventory and checked all three views in screenshots. The session completed Lua verification and had no Lua stack trace, buffer underflow, packet exception or failed animation. We confirmed that the original approval file outside the test profile was unchanged. The check did not place a building.

We reproduced the Windows audio call failing on Linux independently of the game. We compared the changed class in memory with the approved input. All 14 other calls remained in place. Different source locations without a matching file, an altered class and a changed JAR of the same size all left the class alone. In the game test we routed audio to an isolated silent output. Successful initialization verifies that the engine started. It does not verify what a player hears.

### Horde Master and the first visible zombies

The 42.23.0 stock client and YIA each completed three Hold and Release cycles with the same selection size. All 32 selected zombies stopped and resumed on each cycle. Both clients used a 60 FPS limit, 2560 × 1440 and 1× zoom. Both logged the same object synchronization warning and a missing-player message. No Lua stack trace, packet exception or buffer underflow appeared in either run.

We also used two groups of 75, with the second spawn request 1.5 seconds after the first. On a fresh visit to the street, we checked eight times from half a second through 32 seconds after the first request. For each sample we counted zombies with an active model, in-frame foot position, opacity over 90% and no scene culling. We recorded whether each had a nonempty ready list, then took a screenshot. The two visits had different outfits, placement and ambient zombies.

| Time after first request | Stock with ready data | YIA with ready data |
| --- | ---: | ---: |
| Around 0.5 s | 22 of 75 | 74 of 75 |
| Around 2.25 s | 150 of 150 | 151 of 151 |
| Around 6 s | 151 of 151 | 152 of 152 |
| Around 32 s | 150 of 150 | 152 of 152 |

The first stock picture showed several shadows without bodies. Many bodies and outfits were already visible in the first YIA picture. The crowds on both clients had visible clothing by the next sample. Active model counts alone would have missed the difference. These are single visits. Screenshots follow the readings and people overlap, so a ready count cannot establish exactly how many outfits appeared in a particular frame. We did not reproduce the original persistent all-shadow report here.

### Zombie drawing and the screen edge

In a separate moving crowd we compared the optimized and reference rendering paths on the same draws. Across 85 batches, one was empty. The remaining 84 produced 2,016,169 drawn pixels. The comparison found zero differences in color or depth and zero mismatches across 1,373,039 palette checks. We inspected the screen at the beginning and end. This checks drawing after model data is ready.

We also compared the changed-pixel masks of the tuned and original vision effects. There were 26 paired captures across four facing directions, zooms of 0.5×, 1× and 2× and repeated window changes between 626 × 688, 1,231 × 1,390 and 2,560 × 1,440. The lowest ratio of overlapping to combined pixels was 99.979%. A normal vision cone moved with the player’s facing. We did not see the fixed left-edge cutoff in the inspected pairs.

### Teleports on 42.23.0

Rapid teleports with a second player and direct returns into a large horde remain unverified. The test machine stopped those trials under competing load. A successful reconnect and the initial horde checks do not establish visibility after repeated teleports.

### Animation loading during a join

We found a race on Linux when the game was still loading animations as the server mod list arrived. The file index briefly lost the original spelling of a path. Five mixed-case animation files that existed on disk failed to load. Our first check had counted 3,624 tasks as finished, but the cache was five entries short.

In a small reproduction we stopped the index rebuild just after the map cleared. The stock lookup missed all five test paths in each of three attempts. With the 42.23.0 loading fix, the same reader waited on the file system lock. All five paths resolved in each of five attempts. We also checked that a deleted file stayed missing and that another thread could rebuild after a simulated error. This test exercised lookup of empty test files. We checked the actual animation data separately in the game.

The fix holds the existing reader lock across the original reset, media scan and ordered mod scan. The game still selects the winning file for each path. The change adds one method to the file system and changes the call site in the Lua reset. The other eight loading classes kept their previous hashes.

### Item lookup and launch settings

We ran 4,028 item queries against the signed 42.23.0 game JAR in a separate JVM with MiniDoraCat 0.3.15, YIA and PZ Optimization in that order. With the same in-memory definitions, the normal lookup and game-loading path returned the same object, or both returned no match. The queries covered missing names, imported items, disabled modules, mutations and fallback selection.

We also rebuilt the launcher from the files tracked for publication. Both the launcher JAR and its nested YIA bridge matched the test build byte for byte.

### How the RAM setting behaves

We ran the game's Java runtime on Linux with actual memory limits for the launcher. We read the amount the JVM reported, saved the choice through the same preferences used in Settings and checked the generated game arguments and the client verification step. The test covered 67 optimizer settings, the order of the three agents and all 22 patch targets.

| RAM visible to Java | Choice | Game heap limit | Texture queue limit |
| ---: | --- | ---: | ---: |
| 8 GiB | Auto | 3 GiB | 64 MiB |
| 16 GiB | Auto | 6 GiB | 64 MiB |
| 32 GiB | Manual 12 GiB | 12 GiB | 4 GiB |

The launcher warns when the heap is below YIA’s 6 GiB target. The 8 GiB case verifies that the launcher picks a smaller limit. A successful join on a PC with that little RAM remains uncertain. These checks launched the verifier only. They do not measure gameplay on a small PC or simulate a slower disk.

### Texture cleanup in 42.23.0

On 42.23.0 we combined the current MiniDoraCat Standard texture fixes with the optimized ImageData and TextureID classes. The shared TextureIDAssetManager uses the 0.3.15 Standard wait loop at 4 GiB and the 0.3.15 LowMem loop at 64 MiB. Setup checks that both variants use the same texture guard.

We ran five isolated processes using the game’s direct buffer allocator. All used the same installed game JAR and bundled runtime. The middle column uses the YIA settings with MiniDoraCat off. Both optimizer paths ran with the 64 MiB and 4 GiB queue limits. The stock process used the original game JAR alone.

| Allocation check | Stock | Optimizer without cleanup | YIA with cleanup |
| --- | ---: | ---: | ---: |
| Left over after 4,096 disposals of a 32 × 32 image with one extra frame | 16 MiB | 16 MiB | 0 B |
| Left over after 128 cancelled loads of a 16 × 16 image with one extra frame | 256 KiB | 256 KiB | 0 B |
| Allocation to recover an 8 × 8 texture from the first frame | 64 MiB | 64 MiB | 256 B |
| Recovered the expected pixels | No | No | Yes |
| Reported mipmap levels for that texture | 0 | 0 | 4 |

Each row reported the same result at both optimizer limits. The test disposed each image twice to check for a double free. We checked a missing base image once in each control and 64 times at each limit with the fix. All 128 patched images matched the original frame byte for byte. The game’s tracked buffer usage returned to its starting value.

The limit controls when texture loading waits for free memory. It does not reserve that amount. Increasing the limit alone left the leak in place. This test measures retained memory and image contents. It cannot establish why a particular model disappeared. Network ownership, streaming, camera effects and server population rules need separate checks in game.

### Platform checks for 42.23.0

* **Linux x64.** From the files intended for release we generated and verified a local client, then exercised multiplayer with an isolated profile, the generated launch options and a private observer. The game and Workshop files were already installed.
* **Steam on Linux.** An earlier 42.23.0 candidate initialized Steam, reached the menu and exited normally in a separate profile. This check stopped before connecting. The multiplayer checks used an isolated server without Steam.
* **Windows x64 under Wine.** The Windows package passed setup, verification, command parsing, memory selection and changed Lua file checks with a Windows Java 25 runtime and cached upstream packages. Wine supplied working set data but lacked some system activity counters.
* **Limits.** We have no native Windows gameplay result, live Steam server join with this release or matched measurements on a 16 GB Windows PC. No new FPS or join speedup is claimed for 42.23.0.

### Lua updates on both builds

In a separate JVM we compiled a synthetic Lua file with the same generated classes used for joining. We replaced its contents while keeping the name, file size and modification time unchanged. The next lookup missed the old value. Preloading the new file returned the new value, and restoring the old file recovered its original compiled result. Three workers also compiled 64 different files with the same name. All 64 lookups returned the expected values. On 42.23 we also checked that a different mod providing the same source could not inherit the old mod's identity.

This test checks the optimizer's in-memory cache in isolation. It does not exercise Steam downloads. To repeat it after running the build tests, set `CLIENT` to the generated client directory containing `bridge.jar` and `GAME` to your installed game folder. Run from the source checkout.

Linux

```bash
"$GAME/jre64/bin/java" -cp "build/tests:$CLIENT/projectzomboid.jar:$CLIENT/join:$CLIENT:$CLIENT/bridge.jar" GameLuaUpdates
```

Windows PowerShell

```powershell
& "$GAME\jre64\bin\java.exe" -cp "build\tests;$CLIENT\projectzomboid.jar;$CLIENT\join;$CLIENT;$CLIENT\bridge.jar" GameLuaUpdates
```

Keep the game JAR first among game sources so the signed game classes load together. The test uses synthetic files in a temporary directory and does not launch the game.

## Earlier results for 42.22.2

These results belong to the previous game version. Use them only to compare the two tested 42.22.2 configurations.

### Getting into the game

First setup builds a private game copy. On one clean Linux setup the extracted launcher found Steam, downloaded the four pinned packages, verified and assembled the client in **23 seconds**. Steam, the game and the mods were already installed. Give the Workshop time to finish on a new PC. We have no measurement for installing the entire collection from scratch.

The signed-in Steam test on Linux used an isolated player folder and four CPU threads. It used the same game code as the earlier preview, before the launcher added the optional Interface warning and interval summaries. Steam initialized in 4 seconds and the game reached the menu in 19 seconds from launch. It closed normally without connecting. An earlier Linux preview also reached the live world in a player test. Its successful connection took 27 seconds from the game's login request to the loading screen closing. This excludes a previous login retry, time spent entering account details and the final fade. The preview used 299 active mods. These single observations have different starting and ending points.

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

## Frame rates and visibility in 42.22.2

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

### Earlier platform checks

* **Linux x64** passed installation from the official packages, the launcher controls, a real Steam menu visit and the local game tests above.
* **Windows x64** passed setup and verification of the extracted executable in Wine with a Windows Java 25 runtime, paths with spaces and a copy of Linux game data. We opened the interface at 1280 × 720, tested Steam argument parsing and verification with a simulated app ID and checked the memory controls. Wine supplied a commit reading but left several disk and paging counters unavailable.
* **Still needed** are native Windows installation, Windows gameplay, a Windows Steam login and timings on a 16 GB Windows machine during a long join. The earlier release had not been used to log into the live server. Please report the screen that took longest together with the local timing file if you want to help.

## Reproducing the checks

Build the launcher and run the tests as described in the [README](../README.md#build-from-source). Setup verifies the game and four pinned packages, the generated classes and both frame-limit profiles. **Settings → Verify** repeats the checks on an installed client. The public tests use synthetic inputs and the build has no dependency on a private server.

For a personal comparison, keep the game, mod order, Workshop state, memory limit and frame cap unchanged. Alternate runs with **Use YIA loading and display fixes** enabled and disabled. Avoid changing the game window size with that setting off. Save each local timing report separately as the next visit replaces it. Compare the same stages, including the full launch time. With the extra fixes off, several intermediate stages have no markers. Report Workshop transfers separately. For FPS, use the same position, camera, zoom, graphics settings and nearby crowd. Record frame times as well as averages.


## Windows installer

Build 42.23.0 on Windows places its native libraries next to `ProjectZomboid64.exe`. Confirmed against the [Windows depot](https://steamdb.info/depot/108604/) and a player’s file listing. The 0.2.1 installer expected a Linux-style `natives` folder. On a Linux test host with the matching 42.23.0 JAR, both Lua files and 17 stand-in DLLs, the released installer copied only `steam_api64.dll` before reporting missing game files.

The corrected copy step reproduced the 17 files exactly and excluded unrelated DLLs, logs, configuration, the original game executable and ZombieBuddy files. The test uses placeholder libraries. It cannot demonstrate loading them, Steam authentication, or gameplay on Windows. The game JAR hash, optimizer inputs, agent order and server checksum policy are unchanged.

### Windows 11 setup regression in 0.2.4

On Windows 11 x64, the published 0.2.3 launcher stopped with **Wrong Steam application.** when the test installation's `steam_appid.txt` contained a UTF-8 byte order mark before the correct ID. The screenshot alone cannot establish the contents on a player's PC. Ordinary Windows line endings worked in the old check.

With the same input, 0.2.4 completed offline setup and a separate verification. Both runs matched all 2,018 reference files and passed all four agent and settings checks. The original file kept its SHA-256. The generated client received a new plain-text app ID of `108600`. We used the 42.23.0 Windows dedicated server's Java runtime, matching game JAR, client scripts and shaders, cached optimizer packages, and placeholders for four client-only libraries. This checks the installer. Windows gameplay and Steam sign-in remain unverified.

The copy tests cover missing, empty, differently encoded, NUL-padded and mismatched source IDs. The launcher still checks the supported game JAR and required libraries. Verification checks the ID in the generated client and directs players to **Repair** if it is damaged. A Linux installation test also verified compatibility with a previous copy using Windows line endings.

### Windows 11 setup and sign-in checks for 0.2.2

We ran the published Workshop JARs in a Windows 11 x64 VM with the 42.23.0 Windows dedicated server's Java 25 runtime and matching game JAR, client Lua and shaders, and a partial native library set. The game executable and four client-only DLLs were file placeholders. The documented command reached YIA with a simulated Steam app ID and default command in a library path containing spaces. The VM session had no desktop access, so Swing could not open a window.

Command-line setup downloaded all four locked packages. All 2,018 reference files matched and all four agent checks passed. A separate offline verification passed. Setup also passed with cached packages and an accented character and space in the Windows profile path.

We ran the 42.23.0 Lua connection functions in the game's Lua runtime with and without the optimizer agents, using simulated Steam replies, controls and an account. A failed details query stopped the automatic invite before login. Connecting from the saved account reached the game's connection function independently. A successful query opened the login form, but the saved account did not fill in. `BootstrapConnectPopup` passes the port as text to `ServerConnectPopup:setServer`, which compares it with a numeric `Server:getPort()`. The same fixture filled the fields when given a numeric port.

The VM restricts outbound game traffic. These checks cover setup and menu logic only. They cannot establish why a particular player's lookup failed, whether Steam's Play button opened the window, or whether a Windows client joined the world.

### Dedicated server sign-in in 0.2.3

The tuned 42.23.0 launcher selects this path only for **Join YIA** with the loading fixes enabled. It checks the original invite script and handles the first matching startup invite. YIA is a dedicated server, so the game can show the login form without waiting for Steam to identify the host type. Saved accounts go through the game’s account picker. The launcher never copies a stored password into the form. Players still confirm the connection in the game.

We ran an isolated Linux client with a simulated Steam invite and a failing details query. The fresh profile showed the correct address. A saved test account opened the picker, then the password prompt when we clicked **Connect** with password saving disabled. Cancel returned to the server list. Neither route requested invite details. We did not test Steam authentication or a live server join.

To repeat the routing checks, run the build tests first. Set `CLIENT` to the generated 42.23.0 client directory. Run from the source checkout with Java 25. The game’s Lua runtime reads `stdlib.lua` from the working directory. The test uses simulated screens.

```bash
TESTS="$PWD/build/tests"
(cd "$CLIENT" && java -cp "$TESTS:projectzomboid.jar:bridge.jar" yia.GameJoinServer)
```

### Windows 0.2.1 report

A player reported a VirusTotal detection from Trapmine on the unsigned Windows 0.2.1 bootstrap. The [file report](https://www.virustotal.com/gui/file/952bfce6cafddb004178bca696ea197a1247498d7e5861c273babff37f37c66b/detection) refers to the extracted executable. We checked it against a fresh download from GitHub.

| 0.2.1 file | SHA-256 |
| --- | --- |
| Windows x64 ZIP | `983178ddbbf79180ac88a591c9edd723a93267754fcddb4a3edb89f638f64a2d` |
| YIA.exe | `952bfce6cafddb004178bca696ea197a1247498d7e5861c273babff37f37c66b` |

A matching digest identifies the release file. It cannot establish safety. We have no vendor verdict resolving the report. Leave antivirus protection enabled. If there is a warning, stop and use the normal Steam game while it is investigated. The installer fix addresses missing game files only.
