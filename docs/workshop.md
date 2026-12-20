# Steam Workshop launcher

**Steam Workshop** · [Years in Autumn Launcher (Workshop ID `3857735887`)](https://steamcommunity.com/sharedfiles/filedetails/?id=3857735887) for Windows and native Linux x64 (launcher `0.2.4`, Steam manifest `2650912511400798384`). The [portable launcher](../README.md#optional-steam-shortcut) also remains available for split Steam libraries or sandboxed installs.

1. [Register in Discord](https://discord.gg/hCEdeJwNzq) if you're new. Subscribe to the [launcher](https://steamcommunity.com/sharedfiles/filedetails/?id=3857735887) and the [YIA collection](https://steamcommunity.com/sharedfiles/filedetails/?id=3837825868). Wait for Steam to finish downloading.
2. Run Project Zomboid 42.23.0 normally once. Leave `YIALauncher` and the server pack off in **Mods**. Close the game and keep Steam signed in. Allow 11 GB free on the drive with your user profile (usually C: on Windows).
3. In Steam, right-click **Project Zomboid → Properties → General → Launch Options**. Save your previous options and replace them with the full line below for your system. Keep `%command%` exactly as written.
4. Press **Play** and choose the default launch option (**64 Bit** on Windows).

**Windows** *(native Steam preview — adjust `C:\Windows` if Windows is installed elsewhere)*:

```text
"C:\Windows\System32\conhost.exe" --headless .\jre64\bin\java.exe -Xmx32m -jar ..\..\workshop\content\108600\3857735887\mods\YIALauncher\Start.jar %command%
```

**Linux**:

```text
/usr/bin/env -u JAVA_TOOL_OPTIONS -u _JAVA_OPTIONS -u JDK_JAVA_OPTIONS -u CLASSPATH ./projectzomboid/jre64/bin/java -Xmx32m -jar ../../workshop/content/108600/3857735887/mods/YIALauncher/Start.jar %command%
```

The launch option runs Java code from the item with your user account. Steam can update that code when you are subscribed. Only use a launcher you trust. To go back, restore or clear the launch options **before** unsubscribing. If Play closes immediately, restore your options first, check that Steam finished downloading the item, then check the installation layout.

## Joining on Build 42.23.0

**Updating to 0.2.4** · Close the game and YIA. Keep your subscription and Launch Options. Wait for Steam to finish downloading. If setup stopped with **Wrong Steam application.**, choose **Set up and join** again. Leave the Steam files and Workshop cache alone. If 0.2.3 already worked, choose **Join YIA** as usual. Your YIA player folder stays in place.

Leave **Game memory** on **Auto** to start. Choose **Set up and join** and review the download prompt. On later visits choose **Join YIA**. When the launcher says **Continue in the game**, switch to Project Zomboid (Alt+Tab on Windows).

* **Connect to Years in Autumn** in 0.2.3 and later lets you choose an account saved in the tuned profile. Select it and press **Connect**. With the YIA loading fixes on, new profiles go directly to the sign-in screen.
* **Server Invite** → **Contacting server...** means the game is asking Steam for server details. Wait for the sign-in screen.
* **You are about to connect to** is the normal sign-in screen. Check `66.51.99.128:16261`. Leave **Server Password** blank. Enter your registered YIA name under **Account Username** and your existing game password under **Account Password**. Leave **Use Steam Relay** off and press **Connect**. Only first-time players choose a new game password. Never enter your Steam password.
* **Blank fields or missing favourites** can happen even if you played before. YIA has a separate player folder and Build 42.23.0 can miss saved details on this screen. Use your existing account. You don't need to register again.

### Save your login

Open **Tuned menu → Multiplayer** once. Select Years in Autumn and edit your account, or add the server and account using the steps below. On a private PC, tick **Remember password** in the account editor, save and connect once. With YIA loading fixes enabled, next time choose **Join YIA**, pick your saved account and press **Connect**. Project Zomboid handles the password. The direct invite form is for a single connection.

### Join manually

If you see **The server failed to respond**, **steamRequestServerDetails() returned false**, or never reach sign-in, check that Steam is online and the server is up. Use **Back** when available. Otherwise close the game and choose **Tuned menu** in YIA. This keeps the optimizers and skips the automatic invite. You can also use **Tuned menu** on the first launch and accept the same setup prompt.

1. In Project Zomboid choose **Multiplayer** (or **Join**). If your server and account are listed, select **Connect** beside the account.
2. Otherwise choose **Add Server**. Name it **Years in Autumn**. Enter IP `66.51.99.128` and port `16261` in separate fields. Leave **Server Password** blank and choose **Save**.
3. Under that server choose **Add New Account**. Enter your registered YIA username and game password. Leave **Use Steam Relay** off. Choose **Save** and then **Connect**. This adds a local entry for your existing account.

If manual join also fails, try **Normal game** and connect to the same server. Tell staff which step stopped, the exact message, time and time zone, and whether either route worked. Hide account details in screenshots. Keep passwords and raw logs private.

### Bring over keybinds and windows

The tuned game has its own settings. If you've already arranged your windows or changed keys there, you can keep those settings. To restore any of your regular game settings, close the game first and back up the [active player folder](../README.md#profiles-updates-and-rollback).

In **Settings → Open folder**, open `profile-42.23/player/Lua` for the tuned game. Copy only the files you want from `%USERPROFILE%\Zomboid\Lua` on Windows or `~/Zomboid/Lua` on Linux. Replacing a file discards the corresponding changes in the tuned game.

* `keysB42.ini` holds Build 42 keybinds.
* `layout.ini` holds game window positions and tabs by resolution.
* `entityLayout.ini` holds crafting window layouts.

Individual mods may keep their own settings. Leave account data, saves and mod lists alone.

### If Play closes before YIA opens

Restore your previous Launch Options first. Confirm the regular game opens. In Steam choose **Manage → Browse local files**. On Windows check for `jre64\bin\java.exe` inside the game folder. Go up two folders to `steamapps`, then open `workshop\content\108600\3857735887\mods\YIALauncher`. Check for both `Start.jar` and `YIA.jar`. Wait for downloads to finish before retrying. For split libraries, leave the shortcut cleared and follow the [portable setup](../README.md). Keep antivirus protection enabled and use regular Steam if a file is flagged.

## What runs

* The shortcut assumes a native x64 game and the Workshop item in the same Steam library. The paths start in Project Zomboid's Steam launch directory. On Windows the line also assumes Windows is installed in `C:\Windows`. Use the portable version for split libraries or an incompatible Steam sandbox.
* The game's Java runtime runs [Start.jar](../bootstrap/workshop/Start.java). It checks that Steam supplied a Project Zomboid command and verifies the adjacent `YIA.jar` against its embedded SHA-256. This catches mixed or incomplete downloads. Both files arrive through Steam, so this check cannot authenticate the publisher.
* The launcher JAR is the same file as in the portable preview. It uses the existing YIA settings, memory slider, setup prompt, package checks and separate player folder. The Steam shortcut does not grant Java mod approvals. The optional Windows disk and paging counters need the portable executable.
* **Normal game** hands the original argument list back to the operating system once. Closing YIA cancels the launch. A setup error does not start a game. Restoring Steam's original launch options works even when the launcher is missing.

## Build and verify an item

Use a Linux build host with Python 3.10+ and a JDK supporting Java 17. Verify a matching [release archive](https://github.com/sum117/years-in-autumn-launcher/releases) against its published checksums and extract it. Run these commands from the repository root with `YearsInAutumn` pointing at the extracted folder.

```sh
python3 tests/WorkshopTest.py
python3 scripts/workshop.py --launcher YearsInAutumn/YIA.jar --output dist/workshop-seed
(cd dist/workshop-seed && sha256sum -c SHA256SUMS)
```

The stage contains a private item in `YIALauncher/` and a separate checksum file. The script never submits an item. It refuses an existing output directory and any JAR that differs from the pinned release. The upload contains the two JARs, mod metadata, licenses and credits. The preview uses the YIA badge. Keep the item out of the server's required mods.

1. For first publication, validate the seed in the game's uploader with an isolated profile. Create one private item and retain its assigned ID. For updates use the existing ID and keep the previous stage for rollback.
2. Stage again with `--id "$ITEM_ID"` and a fresh output directory. The script writes the exact Windows and Linux options to the page description and a separate `launch-options.txt`. Submit the update to the same private item. The command lines stay valid across releases as long as the ID and folder names stay fixed.
3. Subscribe from Steam. Check the real Play button, setup, normal launch, cancel and return to the launcher on each supported platform. Test clearing the option and starting the game normally. The offline fixtures exercise command handling and cannot establish Steam or native Windows compatibility.
4. After approval, set the intended visibility with `--visibility unlisted` or `--visibility public` and update that ID. Verify a clean download before linking it to the collection. With the same build inputs and JDK, run the command below. Point `DOWNLOAD` at the downloaded item directory containing `mods/`.

```sh
python3 scripts/workshop.py --launcher YearsInAutumn/YIA.jar --id "$ITEM_ID" \
    --output dist/workshop-verify --download "$DOWNLOAD"
```

The comparison checks every file in the downloaded content, including unexpected additions. Page text, preview and visibility need separate checks on Steam. For rollback, resubmit the last verified stage to the same item, check the download again and retain the same launch options.
