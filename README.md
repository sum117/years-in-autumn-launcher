# Years in Autumn launcher

A community launcher for the [Years in Autumn](https://discord.gg/hCEdeJwNzq) Project Zomboid server. **Join YIA** opens the game's sign-in screen for `66.51.99.128:16261`. **Tuned menu** opens the same client without connecting. **Normal game** starts your regular Steam installation.

**Sign-in on 42.23.0** · With YIA loading fixes on, **Join YIA** goes straight to Project Zomboid’s sign-in screen. If the tuned profile already has an account for YIA, pick it and press **Connect**. For a fresh profile, enter your game credentials and leave **Server Password** blank. Steam still handles authentication. [Save the account in the tuned game](docs/workshop.md#save-your-login) to reuse it next time.

**Preview 0.2.5** for Windows and Linux x64. Check that your game, server and Workshop mods support the same build before joining. Steam handles game updates. Please keep your game up to date.

[Windows x64 ZIP](https://github.com/sum117/years-in-autumn-launcher/releases/download/v0.2.5/YIA-0.2.5-windows-x64.zip) · [Linux x64 tar.gz](https://github.com/sum117/years-in-autumn-launcher/releases/download/v0.2.5/YIA-0.2.5-linux-x64.tar.gz) · [SHA-256 checksums](https://github.com/sum117/years-in-autumn-launcher/releases/download/v0.2.5/SHA256SUMS) · [All releases](https://github.com/sum117/years-in-autumn-launcher/releases)

**“Wrong Steam application.” during setup** · Close the game and launcher. Let Steam finish updating the [Workshop item](https://steamcommunity.com/sharedfiles/filedetails/?id=3857735887), or extract the entire 0.2.5 portable archive into a fresh folder. Choose **Set up and join** again. Leave `steam_appid.txt` in your Steam installation alone. If YIA reports an invalid Steam ID in the separate copy, choose **Settings → Repair**. [Sign-in and manual join instructions](docs/workshop.md#joining-on-build-42230).

**Updating from 0.2.4** · YIA asks to set up once more, because its tuned copy changed. Allow 11 GB free. Your YIA player folder stays. When the new copy works, you can delete the older folder under `clients` in **Settings → Open folder**.

### Questions players ask

**How do I use Viewpoint and its add-ons with YIA?** Subscribe to [ZombieBuddy](https://steamcommunity.com/sharedfiles/filedetails/?id=3619862853), [Viewpoint](https://steamcommunity.com/sharedfiles/filedetails/?id=3809306528) and your add-ons in the Workshop. In YIA open **Settings**, tick **Load installed ZombieBuddy** and **Save**. Then choose **Tuned menu → Mods**, turn on ZombieBuddy, Viewpoint and your add-ons, and apply. Close the game and choose **Join YIA**. [More detail](#optional-client-mods).

**Do I still have to turn on ZombieBuddy in the game's Mods list?** Yes, once. The tick in YIA starts the loader. The Mods list tells it which mods to run. YIA has its own Mods list, so what you turned on in the normal game does not count here. “No active Java mods” means the tick is on and the list is still empty.

**YIA lost my keys, options or extra belt slots.** They are still in the normal game. YIA uses a separate player folder. Choose **Settings → Import settings** to copy them. [What is copied](#bring-over-your-settings).

**The normal game crashes while joining, or is back to 3 GB.** See [memory for the normal game](#memory-for-the-normal-game).

**Security** — Windows builds are unsigned. A player reported a Trapmine detection on the 0.2.1 executable. The file hash matches the published build. The detection is unresolved. Keep protection enabled and use regular Steam if a file is flagged. See [verification notes](docs/verification.md#windows-installer).

### Choose a client

| Installed Steam game | YIA options | What runs |
| --- | --- | --- |
| **42.23.0** `bda9fe80f6` | **Set up and join** or **Tuned menu** | PZ Optimization, MiniDoraCat 0.3.15 Standard and YIA loading and display fixes. |
| **42.23.0** `bda9fe80f6` | **Settings → Use installed Steam files without optimizers** | The installed game JAR, YIA memory limit and separate profile. No generated client or Java agents. |
| **42.22.2** `3d39148846` | Existing installations | The earlier PZ Optimization and MiniDoraCat Standard merge, with the YIA fixes. |
| Any other version | **Normal game** | Your usual Steam launch. Wait for a matching release before using a tuned client. |

YIA checks the game JAR by SHA-256. Each supported build uses its own verified optimizer packages and generated client. See [validation and limits](#validation-and-limits) before choosing a client. If the server is on a different build, check [Discord](https://discord.gg/hCEdeJwNzq) for the update schedule.

![Years in Autumn launcher with setup, tuned menu and normal game choices](docs/launcher.png)

## First visit

1. [Register in Discord](https://discord.gg/hCEdeJwNzq). Subscribe to the [Workshop collection](https://steamcommunity.com/sharedfiles/filedetails/?id=3837825868). Wait for Steam to finish downloading.
2. Run Project Zomboid normally once. Close the game and keep Steam signed in. The launcher uses the game's Java runtime.
3. Extract the **whole archive** to a separate folder outside Steam. Keep `YIA.jar` beside the executable. Use your regular account without administrator privileges.
4. On Windows, open `YIA.exe`. On Linux, run `./YIA`. If prompted, select the folder that Steam opens under **Manage → Browse local files**.
5. Choose **Set up and join**. Review the download prompt. The launcher verifies the game and packages, builds a separate local copy and tests it. Choose **Join YIA** on future visits. For the unmodified 42.23.0 game with a separate YIA profile, enable the Steam files option, choose **Save**, then **Join YIA** or **YIA menu**.
6. Sign in with your registered name **inside Project Zomboid**. On 42.23.0 leave **Server Password** blank and use your YIA game password under **Account Password**. [If the fields are blank or the server lookup fails, follow these steps](docs/workshop.md#joining-on-build-42230). Steam and the game handle authentication, downloads and server checks. Never enter a Steam password in a launcher.

The first tuned setup downloads about 39 MB on 42.23 or 37 MB on 42.22. Reserve at least 11 GB for the game copy, plus space for the Workshop collection, game caches and saves. Repair and upgrades need room for another copy while it is being verified.

### Avoid loading the server pack twice

For a fresh **Join YIA**, leave the server collection off in **Mods** at the main menu. Keep the Workshop items installed and subscribed. The game loads the server list during connection. You can still enable the client mods and dependencies you use, provided they support the installed build.

YIA uses a separate player folder. It [copies your settings](#bring-over-your-settings) but leaves your Steam mod preset alone. After you close a game started with **Join YIA**, you may see **mods listed twice**. That means names from the startup preset matched more than half of the login entries on a completed join. The launcher leaves those choices to you.

If you already enabled the whole collection in YIA, open **Tuned menu → Mods** or **YIA menu → Mods** in Steam files mode. Use **SAVE** to keep a copy of your current preset, check it appears in the list, then choose **Disable all**. Re-enable your client mods and their dependencies, apply the changes and restart. Restore the saved preset whenever you need it.

On a regular Steam launch, changes in **Mods** also affect your other visits. Save the active preset first and restore it before playing a save that needs those mods.

### Set game memory

Open **Settings** and move **Game memory** in half-GiB steps. Choose **Save** to remember the limit. **Auto** recalculates it on every launch. With enough system RAM it selects the YIA minimum of **6 GiB**. On a smaller machine it picks a lower starting point and warns that joining may stall or fail. A manual setting can go up to approximately half the detected system RAM, with a 32 GiB ceiling. On a 16 GiB PC, start with **Auto** at 6 GiB. Check the [loading report](#if-loading-is-slow) before increasing it.

For example, on a machine with 32 GiB of RAM you can choose **12 GiB**. The slider sets a Java heap limit. Higher limits leave less space for graphics, the operating system and other programs. Textures, Java’s native memory and mod caches can use additional RAM outside the heap. Zoom levels depend on your game and mod settings. [MiniDoraCat recommends 32 GB of system RAM for Standard](https://github.com/Minidoracat/MinidoracatJavaPatchFor42).

![Client settings with the memory slider, optional client mods, Import settings and Normal game memory](docs/settings.png)

### Memory for the normal game

YIA gives its own client the memory you chose on every launch. A game update cannot reset it. The normal Steam game is different. It reads its limit from `ProjectZomboid64.json`, and a game update or Steam's file check puts that file back to 3 GB. That is too little for this server.

A line in Steam's Launch Options stays. Choose **Settings → Normal game memory** in YIA for a line that fits your PC, or use this one for 6 GiB.

```text
-Xmx6g --
```

In Steam, right-click **Project Zomboid → Properties → General → Launch Options**.

* Box empty: paste the line.
* Box has `%command%`, for example the YIA shortcut: paste the line right after `%command%`.
* Box already has `--`: type only `-Xmx6g` just before those dashes.
* Anything else: paste the line in front of it.

The two dashes matter. Without them the game ignores the line. With two sets of dashes it does not start. To check the result, start the game and look near the top of `console.txt` in your Zomboid folder for `JVM (`. The number after `max` should be about 6144 Mb.

We ran the 42.23 Linux game launcher to check this. On Windows we rely on the [Project Zomboid wiki](https://pzwiki.net/wiki/Startup_Parameters), which gives the same form for `ProjectZomboid64.exe`. YIA never writes to your Steam folder.

### Optional client mods

**On 42.23.0**, use Viewpoint 0.1.7.1 or a newer release that lists your game version. Viewpoint 0.1.7 stops at 42.22. Check each add-on separately. Our copies of Near Vegetation 0.3.17, Shelves 0.4.9 and BloodFX 1.6.1 list 42.22 as their maximum, so leave those versions off.

For **Viewpoint 0.1.7.1** keep **Use YIA loading and display fixes** on. The building cursor in this version still calls an event that the game renamed. For the original 0.1.7.1 Lua file, the launcher makes the new keyboard event available under the old name. It leaves the controller event separate. This only applies to the tuned 42.23.0 client with ZombieBuddy enabled. Steam files mode and Normal game skip the fix. A different Lua file disables this workaround automatically.

On **Linux**, this exact Viewpoint JAR also tries to start Windows audio during initialization. When the game loads the approved 0.1.7.1 build, YIA skips that call and keeps Project Zomboid's audio. The Viewpoint audio takeover stays off. This applies only with the tuned 42.23.0 loading fixes and ZombieBuddy enabled. It leaves the Workshop file and your approval settings untouched. A different JAR, a changed class or an unknown source disables the workaround.

We tested the camera and inventory with ZombieBuddy and Viewpoint alone. Enable additional mods one at a time. An add-on can be missing or disabled even when Viewpoint itself loads. If ZombieBuddy reports an invalid signature, leave that add-on off and check its Workshop page.

1. Subscribe to [ZombieBuddy](https://steamcommunity.com/sharedfiles/filedetails/?id=3619862853) and any compatible add-ons through Steam. Let downloads finish.
2. Open **Settings**, enable **Load installed ZombieBuddy 2.3.4** and select **Save**. The launcher checks the installed JAR against its pinned digest and starts it last, after the agents for your build. Leave this off if you do not use Java mods.
3. The tick alone starts no mods. Choose **Tuned menu**, open **Mods**, and enable ZombieBuddy, a compatible [Viewpoint](https://steamcommunity.com/sharedfiles/filedetails/?id=3809306528) build if available, and any required dependencies. Apply the selection and restart the tuned client. Review any Java mod prompts yourself. Only approve code you trust. The launcher uses a separate home directory, so approvals may be requested again.
4. Try a session before enabling more add-ons. If an update breaks loading, turn off the affected mods from **Tuned menu**, disable ZombieBuddy in **Settings** and check for a matching launcher release. An unsupported ZombieBuddy build stops that optional launch.

On 42.22.2, Viewpoint may spend several minutes compiling shaders on a first visit, even after Lua finishes. Look for **Viewpoint: getting ready** in the game. The separate player folder keeps the shader cache across launches.

**“File doesn't exist on the server: media/lua/client/ZombieBuddy.lua”** · Two things cause this. Steam's file check fixes neither. (1) A guide told you to copy `ZombieBuddy.lua` into the game's own `media/lua` folder. Delete the copies in `client`, `shared` and `server`. (2) An enabled add-on has no `media` files of its own and requires ZombieBuddy. The game takes it for a translation and brings ZombieBuddy along to every server. With **Use YIA loading and display fixes** on, the tuned 42.23.0 client leaves such an add-on out. On regular Steam, turn off add-ons in **Mods** until you can join. The last line of the message shows which file the game used.

In our 42.22.2 test of [Viewpoint - Interface](https://steamcommunity.com/sharedfiles/filedetails/?id=3812616893), the Java add-on reported version 0.10.1 even though its metadata listed 0.14.0. It disabled itself with Viewpoint 0.1.7. The launcher shows a notice if that happens. Check for matching Workshop versions or leave this optional Interface add-on off. Viewpoint and ZombieBuddy can run without it.

The game and server decide which mods can run after joining. Client add-ons can affect loading, frame times and what is drawn. YIA does not automatically enable, approve or distribute them.

### Optional Steam shortcut

The optional [Years in Autumn Launcher Steam Workshop item (`3857735887`)](https://steamcommunity.com/sharedfiles/filedetails/?id=3857735887) delivers `YIA.jar` directly through Steam without extracting a separate executable. Subscribe to it (leave it **off** in **Mods**), wait for Steam to finish downloading, save any existing launch options, and paste the matching line into **Project Zomboid → Properties → General → Launch Options**. See [docs/workshop.md](docs/workshop.md) for full details and rollback steps.

**Steam Workshop launch option (Windows preview, adjust `C:\Windows` if needed):**

```text
"C:\Windows\System32\conhost.exe" --headless .\jre64\bin\java.exe -Xmx32m -jar ..\..\workshop\content\108600\3857735887\mods\YIALauncher\Start.jar %command%
```

**Steam Workshop launch option (Linux):**

```text
/usr/bin/env -u JAVA_TOOL_OPTIONS -u _JAVA_OPTIONS -u JDK_JAVA_OPTIONS -u CLASSPATH ./projectzomboid/jre64/bin/java -Xmx32m -jar ../../workshop/content/108600/3857735887/mods/YIALauncher/Start.jar %command%
```

If Project Zomboid and your Workshop folder are in different Steam libraries (or if you prefer the standalone portable archive), you can open YIA directly or point Steam Launch Options at your extracted executable instead. Replace the example path below with the absolute path to your extracted executable and keep `%command%` as written.

Windows example

```text
"C:\Games\YearsInAutumn\YIA.exe" --steam %command%
```

Linux example

```text
"/home/yourname/Games/YearsInAutumn/YIA" --steam %command%
```

Use Steam's normal launch choice. The launcher leaves Steam's settings alone. In this mode **Normal game** forwards Steam's original command. If a Steam sandbox cannot see the executable, restore your original launch options and run YIA directly.

## What changes

* The launcher builds a local client from your installed game and verified upstream packages. See the version-specific locks for [42.23.0](https://github.com/sum117/years-in-autumn-launcher/blob/v0.2.1/resources/profiles/42.23.0/packages.lock) and [42.22.2](https://github.com/sum117/years-in-autumn-launcher/blob/v0.2.1/resources/profiles/packages.lock). Both specify the PZ Optimization, MiniDoraCat and ASM files, including exact release URLs, sizes and SHA-256 digests.
* On 42.23.0 the launcher loads [MiniDoraCat 0.3.15](https://github.com/Minidoracat/MinidoracatJavaPatchFor42/releases/tag/client-v0.3.15) core and Standard, the YIA bridge, then [xD3I’s PZ Optimization](https://github.com/xD3I/PZ_Optimization). Setup merges the 12 classes they share on your PC. On 42.23, if the operating system reports less than 30 GiB of physical RAM, YIA uses MiniDoraCat’s 64 MiB texture wait threshold. Otherwise it uses 4 GiB. This allows room for hardware reservations on 32 GB PCs. This setting is independent of the heap slider. The 42.22.2 build uses MiniDoraCat 0.3.9 and merges 10 classes. Both builds preserve the game’s model selection, object synchronization and Lua checksums. Full Lua zombie updates let [Horde Master](https://steamcommunity.com/sharedfiles/filedetails/?id=3838749657) orders reach the simulation.
* Verification checks all runtime files against the [42.23.0 reference](https://github.com/sum117/years-in-autumn-launcher/blob/v0.2.1/resources/profiles/42.23.0/reference.properties) (2,018 files) or the [42.22.2 reference](https://github.com/sum117/years-in-autumn-launcher/blob/v0.2.1/resources/profiles/reference.properties) (1,876 files). It also checks the generated loading classes, agent order and 66 settings with both frame limits. On 42.23 it checks a 67th setting for texture memory and loads all 22 MiniDoraCat targets. The earlier build checks all 19 targets for that version.
* While the game loads, YIA avoids repeated item searches and resolves each nonempty Lua folder’s parent once. After the game resolves the installed files, up to three workers prepare the selected Lua scripts. One worker can also read ahead up to 64 MiB of item definitions. The game still reads the current files. The parser reuses small buffers and avoids creating one string for each line of a definition. Normal script execution, order, Workshop updates and checksums stay under game control. Eligible unmasked PNGs use the game's native decoder. Other formats use the original decoder.
* Setup shows transfer progress, the number of files found during the scan and the number copied. During play the launcher reports engine stages, mod entries and counts of processed definitions and Lua files. The YIA banner sits behind the game's loading messages. Login, Workshop prompts and error handling remain in the game. The display fix keeps the view cone aligned when you enlarge a small game window.
* Your saved FPS limit stays in effect unless you choose **Uncap FPS**. Uncapping can increase power use and temperatures. On the tested Linux Ryzen 9 9950X3D topology the game uses the cores sharing 96 MiB of L3 cache. Other layouts keep the system's CPU assignment.
* To use the original 42.22.2 FPS profile, clear **Use YIA loading and display fixes**, disable ZombieBuddy and select 8 GiB on a system with at least 30 GiB of usable RAM. This uses the original fixed heap and memory pre-touch. On both tuned builds, selecting 8 GiB on these larger systems reserves the full 8 GiB at launch. Other memory choices let the heap grow as needed.

## Profiles, updates and rollback

| Platform | Default data folder |
| --- | --- |
| Windows | `%LOCALAPPDATA%\YearsInAutumn` |
| Linux | `$XDG_DATA_HOME/YearsInAutumn` or `~/.local/share/YearsInAutumn` |

Use **Settings → Open folder** to find the data folder. Back up the player folder for the mode you use.

| Mode | Player folder under YIA data |
| --- | --- |
| 42.23.0 tuned | `profile-42.23/player` |
| 42.23.0 Steam files | `steam-42.23/player` |
| 42.22.2 tuned | `player` |

### Bring over your settings

A new YIA player folder starts with your settings from the normal game. If you used an older YIA, it asks once before the next launch. You can copy them again at any time with **Settings → Import settings**. Close the YIA game first.

YIA copies your game options, key bindings, window layout, saved outfits and builds, mod options, and the settings of the server's own mods, such as windows, chat, wardrobe outfits and building favourites. It replaces the ones in YIA and keeps those in a `settings-before-…` folder. It only reads your normal `Zomboid` folder. Mod lists, saved logins, Java mod approvals and saves are never copied.

### Which settings belong to which build

The first 42.23.0 launch carries over your RAM slider choice. Select your FPS and ZombieBuddy preferences again for this version. Switching to Steam files keeps the tuned preferences for your return. Each player folder has its own mod selection. Steam shares Workshop content. Normal game keeps its usual profile.

* **Workshop update** — Let Steam finish, then rejoin. Follow any update prompts inside the game. If the server is still on a different revision, check Discord before trying again.
* **Launcher update** — Close the game and launcher. Keep your current release, then extract the new release into a new folder. Start the new executable and approve setup if its build inputs changed. Each recipe has its own client directory. A new build becomes active after verification succeeds.
* **Game update** — Let Steam finish. Restart YIA to check the installed build. Choose **Set up and join** if there is a matching profile. For an unsupported game, use **Normal game** until a matching launcher is available. After a Steam repair that changes other assets, choose **Repair** in Settings in tuned mode.
* **Verification or repair** — **Verify** checks the tuned copy. In Steam files mode it checks the game version and required files. **Repair** rebuilds it with the locked packages and replaces the current copy for that recipe. If a cached package has an incorrect hash, remove that file from `packages` and retry. Never substitute a different build or edit the expected hashes to clear an error.
* **Rollback** — On 42.23.0 you can switch to the Steam files option without deleting the tuned client. Turn off **Use YIA loading and display fixes** in Settings or reopen your previous launcher with its matching game version. For regular Steam play, select **Normal game** and restore any launch options you changed. Back up each player folder before deleting launcher data. If power is lost during setup, a temporary folder named `staging-…` can remain. With the game and launcher closed, you can remove an unfinished staging folder or old generated copies under `clients`. Keep the active client and all player folders.

### If loading is slow

**Using the regular Steam game?** [Download YIA Join Tools 3](https://github.com/sum117/years-in-autumn-launcher/releases/download/v0.2.5/YIA-Join-Tools-3.zip) and open `YIA-Join-Report.html` locally. It can recover timings from an existing `_DebugLog.txt` without another visit. An optional Windows PowerShell script can sample memory and disk activity during your next join. Both tools work offline and are separate from the launcher. [Read the instructions](https://github.com/sum117/years-in-autumn-launcher/blob/v0.2.5/diagnostics/README.md) and review the output before sharing.

While the game loads, the launcher shows elapsed time from the launch request. After five seconds without a new progress update it also shows how long ago it saw one. A long gap can mean the game is still working, waiting for input or waiting on Steam. Check the game window for prompts.

Choose **Settings → Open folder** and look for `join-times.txt` after trying **Join YIA**. It records elapsed milliseconds from your launch request. It includes setup time if you needed a new build. When the game logs the start of sign-in, the last connection timer runs from there until the loading screen closes. The separate **Connection setup to loading screen exit** interval starts later, when the game enters its server connection state. Use it when the sign-in marker is missing. A closed loading screen can precede a responsive world.

The report identifies the launcher version, game profile, platform, memory selection, loading fixes, frame limit choice and whether you asked to load ZombieBuddy. Use these to compare two launches. A requested add-on can still disable itself during startup.

* **Game process to menu** excludes the launcher's own setup and file checks. **Startup Lua** covers the initial shared and client scripts before the menu.
* **Startup mod entries** counts mod loads before the first menu. **Distinct mod names seen at startup and during login** counts exact matches, once per name, on the latest attempt. The report saves only counts. A few shared dependencies can be normal. If you see hundreds of matches, check [your startup preset](#avoid-loading-the-server-pack-twice). A match alone tells you nothing about the time spent on that mod. The launcher omits the comparison if it cannot read complete names.
* **Checking Workshop items** and **Updating Workshop items** depend on Steam and the server’s current versions.
* **Reloading Lua** covers several jobs. Look under **Measured intervals** for the total server mod reload time and its individual steps. The report calculates each duration only when it sees both events. Indented times are already included in the corresponding stage. If a step is still running, use the timeline and the latest sample to see how long it has been waiting. **Server definitions** and **Server Lua** count files processed. Counts can include game files. They are independent of the number of Workshop items.
* **Connection setup to first mod** starts at the game's server connection step. It can include Workshop checks. **First mod to server scripts ready** overlaps the server mod reload. Avoid adding these times to the other rows.
* **World loading** breaks out the time before the map scan, Lua checksum, map zones, nearby streaming, world events and final asset wait when the game reports those stages. **Waiting for assets** means the game has reached its last asset wait. It can still be processing textures and models.

The last section samples the computer every two seconds during loading, for up to an hour. During a long wait the launcher refreshes the file roughly every 16 seconds. A dash in a sample means the reading was unavailable. Compare changes during the longest gap in the timeline.

Sampling stops when the loading screen closes. If you connect again in the same game, the launcher starts a fresh set of samples. The timestamps still count from launch. Game CPU time and the operating system's memory peak cover the entire game process, including any earlier visits. For a clean comparison, fully close the game between runs.

* **Peak texture pipeline memory** is the highest value reported by MiniDoraCat during loading, when available. It measures a specific texture allocation counter. Total RAM and GPU memory use can differ.
* **Game peak resident memory** covers the whole game process, including native memory outside the Java heap. `Game_peak_MiB` tracks the highest value the operating system has reported so far. The launcher reads the game's [peak working set on Windows](https://learn.microsoft.com/en-us/windows/win32/api/psapi/ns-psapi-process_memory_counters) or [VmHWM on Linux](https://docs.kernel.org/filesystems/proc.html) when available. Shared pages can count toward this number. Windows requires the packaged executable for this reading.
* **Lowest sampled available RAM** reports how much memory the whole PC had left at its lowest reading, and when that happened. Look up that time in the loading timeline. The game’s peak and the system’s lowest reading can happen at different times.
* **Both platforms** show the heap limit, installed or usable RAM, available system RAM and cumulative CPU time across all game threads. If the CPU time climbs by 2,000 ms in a two-second interval, that averages one full CPU core.
* **Windows** adds system-wide memory commitment as a percentage of the commit limit, memory pages read and written per second, disk read throughput in KiB/s and average disk read time in microseconds. High commitment alone cannot tell you if the game is waiting for memory. Look for sustained low available RAM alongside paging and slow reads. Other programs contribute to these readings.
* **Linux** adds cumulative KiB read by the game from storage and the system’s cumulative time in milliseconds with one or more tasks waiting for I/O. Compare two samples to see how much those counters changed.

The launcher keeps the report on your PC and never uploads it. It uses fixed labels, timings, counts and numeric measurements. It leaves out log lines, account names, passwords, machine names, paths and server addresses. For help, share the report if you wish, together with the platform, the screen that took longest, whether your Workshop library is on an SSD or a hard drive and whether the visit followed an install or update. Keep raw game logs private.

### If the loading screen closes but the world never opens

The loading screen can close before the server replies to your player connection. The launcher's local report now records that reply separately. Join Tools 3 can also read an existing debug log from the regular Steam game. Choose the affected attempt and check **Waiting for player reply**. A missing reply can also mean the log ended early.

A network shutdown occurs on normal exits too. If you disconnected unexpectedly, tell staff the approximate time, time zone, and what the game displayed. Share only the summary after reviewing it. Keep the original log private.

### Troubleshooting

* **Missing game** — Select Steam's game folder, including its bundled runtime. A folder picker on Linux uses Zenity or KDialog if available. You can always specify `--game`.
* **Linux permissions** — Extract on a filesystem that permits execution. Use `chmod +x YIA` if the executable bit was lost.
* **Steam server query fails** — Check server status, then use **Tuned menu → Multiplayer → Add Server**. Enter IP `66.51.99.128`, port `16261` and leave **Server Password** blank. [Add your existing YIA account and connect](docs/workshop.md#join-manually).
* **Startup error** — Check the `console.txt` in the [active player folder](#profiles-updates-and-rollback) or the verification error file named by the launcher. Remove usernames, account IDs, network details and paths before sharing an excerpt. Keep generated game files and logs private.

## Validation and limits

**42.23.0 preview.** On Linux the tuned client created a character, returned to the same world, walked and completed three Horde Master Hold and Release cycles with 32 selected zombies. We checked the first-person view and inventory with ZombieBuddy 2.3.4 and Viewpoint 0.1.7.1. Windows package checks used Wine. Native Windows gameplay and live Steam joins remain unverified. See [what we tested](docs/verification.md).

[Rapid travel and crowd checks](docs/verification.md#returning-to-a-crowd-on-42230) covered 13 completed two-player returns and a separate 500-zombie spawn on Linux. We saw temporary shadows. Waiting for outfits to load helped when the server already had a live crowd. On return to an unloaded street, staff had better results approaching from outside the crowd.

**Earlier 42.22.2 results.** In [six paired repeat joins](docs/verification.md#stock-game-and-yia-auto) with 300 server mods on a local Linux server, the median time from launch to a responsive world was **112 seconds on stock and 48 seconds with YIA**. Both clients used a 6 GiB heap limit and four CPU threads. YIA used more memory overall. Median peak resident memory rose from 7.1 to 9.5 GiB. The tests exclude installation, Steam and Workshop transfers. Your wait depends on which stages take longest on your PC.

In [six Horde Master comparisons](docs/verification.md#packaged-launcher-and-stock) with around 150 moving zombies at 1440p, the median was **135 FPS on stock and 335 FPS on YIA Auto**. Stock kept its 240 FPS limit. We enabled uncapped FPS on YIA for the test. The launcher keeps your saved limit by default. YIA used about 2.6 GiB more resident memory in this scene.

See [what we tested](docs/verification.md) for cold starts, mod updates, frame times, visibility and the differences between platforms.

Linux x64 is the primary test platform. Windows x64 is a preview. Windows gameplay and live Steam joins remain unverified. The launcher uses experimental optimizer features. FPS depends on the machine, graphics settings, camera and scene. The upstream benchmarks use different conditions.

The visibility checks cover a defined set of camera returns, character draws and Horde Master orders. The launcher cannot force a server to materialize zombies or change server-side player safety. Some sessions have shown a game object synchronization error on both the original and tuned clients. Report reproducible issues with the launcher version, game version and steps.

## Build from source

Use Python 3.10+, a full JDK 17, Go 1.23+ and LLVM windres with Clang or MinGW-w64 windres on a 64-bit Linux build host. The build downloads two hash-checked ASM JARs from Maven Central into `.cache`. The game, its mods and the optimizer packages are unnecessary for building the launcher.

```sh
git clone https://github.com/sum117/years-in-autumn-launcher.git
cd years-in-autumn-launcher
python3 scripts/build.py --test
python3 scripts/package.py --offline
```

Packaging runs the host tests, vets both launch targets, builds x64 executables, checks the JAR contents and checks the two player archives and the optional Join Tools ZIP. Look in `dist/` for the downloads and `SHA256SUMS`. Use `sha256sum -c SHA256SUMS` with all three archives present. If you downloaded one file, compare its SHA-256 hash with the matching entry. On Windows, compare `Get-FileHash .\YIA-0.2.5-windows-x64.zip -Algorithm SHA256` with the Windows entry.

Join Tools 3 is included in the release checksums. To build just the ZIP and checksum with Python, run `python3 scripts/package.py --diagnostics-only`. This step works offline.

The diagnostic tools have separate tests with synthetic data. Run `node tests/JoinReportTest.cjs` in Node.js 18+ and `pwsh -NoProfile -File tests/JoinSamplerTest.ps1` in PowerShell 7. The sampler uses simulated counters in these tests.

### Command line

```sh
./YIA --game "/path/to/ProjectZomboid" --prepare
./YIA --verify
./YIA --menu
./YIA --join
./YIA --normal
```

Substitute `YIA.exe` on Windows. Use `--game` on each command if detection fails. `--data` selects a separate data folder. Command-line play reads the saved settings for that game build.

* `--prepare` authorizes the tuned package downloads and local rebuild. `--offline --prepare` checks the files in the data folder’s `packages` directory. Each tuned profile needs four files. Prepare the client before launching a tuned session from the command line.
* `--plain --menu` or `--plain --join` uses installed 42.23.0 Steam files. No setup is needed. In this mode `--prepare` and `--verify` only check that the required game files are present and the game JAR matches.
* `--uncapped` requests uncapped FPS on a tuned client. `--reference` selects the 42.22.2 reference with the extra YIA loading and display changes and ZombieBuddy off. It requests the 8 GiB profile within your machine’s RAM limit.

## Credits and license

Thanks to xD3I, MiniDoraCat, the YIA community and the Workshop authors. [Storm's join timeline](https://github.com/guspuffygit/project-zomboid-storm/blob/main/docs/launcher.md#join-timeline) and [OneLife's setup guide](https://onelifepz.com/guides/alternative-launcher-and-ram) informed the design. See [credits and terms](CREDITS.md) for upstream releases, artwork, fonts and acknowledgments.

Original launcher code is [MIT licensed](LICENSE). The two game launcher downloads contain the launcher, its artwork, notices and documentation. Obtain Project Zomboid through Steam and keep your locally assembled client private.
