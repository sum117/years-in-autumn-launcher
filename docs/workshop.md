# Steam Workshop launcher

**Published:** [Years in Autumn Launcher (Workshop ID `3857735887`)](https://steamcommunity.com/sharedfiles/filedetails/?id=3857735887) for Windows and native Linux x64 (launcher `0.2.2`, Steam manifest `6128460583434417560`). The [portable launcher](../README.md#optional-steam-shortcut) also remains available for split Steam libraries or sandboxed installs.

Subscribe to the Workshop item and the [YIA collection](https://steamcommunity.com/sharedfiles/filedetails/?id=3837825868), wait for downloads to finish, and copy the line for your operating system into **Project Zomboid → Properties → General → Launch Options**. Save your previous options first. Use the default launch mode when you press **Play**. Leave `YIALauncher` and the server pack off in **Mods**. The item has no Lua scripts or server dependencies.

**Windows** *(native Steam preview — adjust `C:\Windows` if Windows is installed elsewhere)*:

```text
"C:\Windows\System32\conhost.exe" --headless .\jre64\bin\java.exe -Xmx32m -jar ..\..\workshop\content\108600\3857735887\mods\YIALauncher\Start.jar %command%
```

**Linux**:

```text
/usr/bin/env -u JAVA_TOOL_OPTIONS -u _JAVA_OPTIONS -u JDK_JAVA_OPTIONS -u CLASSPATH ./projectzomboid/jre64/bin/java -Xmx32m -jar ../../workshop/content/108600/3857735887/mods/YIALauncher/Start.jar %command%
```

The launch option runs Java code from the item with your user account. Steam can update that code when you are subscribed. Only use a launcher you trust. To go back, restore or clear the launch options **before** unsubscribing. If Play closes immediately, restore your options first, check that Steam finished downloading the item, then check the installation layout.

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
