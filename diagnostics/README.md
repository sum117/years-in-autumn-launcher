# Years in Autumn | Find a slow join

Try the first step with an existing log. You can use these tools with the regular Steam game. You do not need the YIA launcher or an administrator account.

## 1. Use the slow visit you already made

1. Extract the ZIP into a folder you can write to. Open YIA-Join-Report.html in a current web browser. It works offline.
2. On Windows, press Win + R, paste %USERPROFILE%\Zomboid\Logs and press Enter. For the YIA launcher, use %LOCALAPPDATA%\YearsInAutumn\player\Logs instead.
3. Drop the file ending in _DebugLog.txt for the slow visit onto the page. Older visits may be in dated subfolders. Use the original text file up to 64 MiB.
4. Choose the right attempt if you tried more than once. The page starts on the last completed visit it found.
5. Review the text and choose **Save report**. You can share YIA-Join-Report.txt with the team. Keep your original log private.

On Linux, the default folders are ~/Zomboid/Logs and ~/.local/share/YearsInAutumn/player/Logs. Use your actual game cache folder if you moved it.

In Join report 3, open **Show detailed timings** to see extra steps. Saving the report includes all steps. The report contains fixed labels, counts and time intervals. Some intervals overlap. A missing interval means the log does not have both markers. The timer stops when the loading screen closes. Let us know if the world stayed frozen after that. Loading Lua can include other work such as scanning mods and reading item definitions. The launcher records extra steps in its own join-times.txt.

* Startup mods through translations includes language files and fonts. Earlier reports called this entire interval Startup mod scan.
* The last texture pack and first Lua message are clues to where a wait occurred. A message does not tell us when an operation began. The gap after a mod entry can include disk access, file processing and other work.
* Game loaded to screen exit can include time waiting for Click to Start. Workshop checks and downloads are counted separately when the game logs those messages.
* Animation file warnings can include optional mod folders that do not exist. A high count alone does not mean the game is broken.

### If the loading screen closed but the world never opened

Check the affected attempt. **Player reply recorded** means the game logged a response to the player connection. The timer above it still ends at loading screen exit. An incomplete log can omit the reply. A network shutdown can also occur on a normal quit.

If Zone Director wrote a sample, the summary shows the last recorded queue length, the longest response time including retries, and how many replies reported a missing assignment. The last two counters can span visits. They cannot establish packet loss. Player lookup errors can appear on successful joins as well.

For a disconnect, include the approximate time with your time zone and what the game displayed. Never send a password, a connection ID, or the original log.

## 2. Optional Windows recording on a future join

If the old log leaves a long wait unexplained, try this once. Keep your usual settings, mods and memory limit.

1. Review YIA-Join-Sampler.ps1 in a text editor first. It samples numbers for the whole PC and the game every two seconds. It never sends a report or reads game logs.
2. Right-click the extracted script and select **Run with PowerShell**. Windows 11 may put this under **Show more options**. If your system blocks it, skip this step and keep your security settings unchanged.
3. Press Enter just before you start your game. Join as usual. Note which screen takes longest and roughly when you pressed Join.
4. When you can control your character, switch back to the PowerShell window and press Ctrl+C. Sampling stops by itself after 30 minutes.
5. Review the new YIA-Join-Samples-001.txt beside the script. Later recordings get a higher number. Share that file and the report from step 1 for the same visit if you are comfortable.

Disk activity, memory and paging cover the whole computer. CPU time counts all game threads since the process started. A dash means Windows did not provide a reading. Some counters depend on Windows language, permissions or the name of the game process.

Tell us whether you used Steam directly or the YIA launcher, whether the game and Workshop are on an SSD or hard drive, and whether Steam was downloading updates. Please leave out passwords, addresses, full logs, screenshots of your account and system reports.
