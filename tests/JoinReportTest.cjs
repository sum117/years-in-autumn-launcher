// Run with Node.js. No game logs or network are required.
const fs=require('node:fs');
const vm=require('node:vm');
const path=require('node:path');
const strict=require('node:assert/strict');
const html=fs.readFileSync(path.join(__dirname,'../diagnostics/YIA-Join-Report.html'),'utf8');
const analyze=vm.runInNewContext(html.split('<script>')[1].split('</script>')[0]+'\nanalyze');
strict.ok(html.includes("connect-src 'none'"));
strict.doesNotMatch(html,/\b(?:fetch|XMLHttpRequest|WebSocket|innerHTML|sendBeacon)\b/);
strict.equal(analyze('LOG  : Lua f:0> UDPConnecting').length,0);
const data=[
  'Loading Lua',
  'Loading models and animations',
  'LOG  : Lua f:1> UDPConnecting private-user',
  'WARN : Multiplayer f:2 at AccessDeniedPacket.processClientLoading> ReceiveAccessDenied: private-password',
  'LOG  : Lua f:0> UDPConnecting x',
  'ConnectToServerState: Start',
  'ConnectToServerState: WorkshopConfirm GetItemState()=private-item',
  'ConnectToServerState: CheckMods',
  '[YIA] Reset media',
  '[YIA] Reset mods',
  'LOG  : Mod f:0> loading private-mod',
  'LOG  : Mod f:0> mod "private-mod" overrides private-path',
  'LOG  : Mod f:0> loading private-addon',
  '[YIA] Reset packs',
  '[YIA] Reset lua',
  '[YIA] Reset events',
  '[PersistentSurvivalCommunity] private <script> (OnResetLua:ConnectedToServer)',
  'STATE: exit zombie.gameStates.LoadingQueueState',
  'client: DoLuaChecksum start',
  'client: DoLuaChecksum end',
  'STATE: exit zombie.gameStates.GameLoadingState',
  'ConnectToServerState: Start'
].map((line,i)=>{
  let stamp=i<10?'31-12-26 23:59:'+(50+i):'01-01-27 00:00:'+String(i-10).padStart(2,'0');
  return '['+stamp+'.004] '+(/^(?:LOG|WARN)/.test(line)?line:'LOG  : General  f:0 st:0> '+line)+'.';
}).join('\r\n');
const [failed,joined,partial]=analyze(data);
strict.equal(failed.total,null);
strict.equal(failed.status,'Connection stopped');
strict.equal(joined.mods,2);
strict.equal(joined.total,16000);
strict.match(joined.report,/Workshop item checks seen = 1/);
strict.match(joined.report,/Override notices = 1/);
strict.match(joined.report,/Finding and running Lua files = 1000/);
strict.match(joined.report,/Lua checksum = 1000/);
strict.match(joined.report,/Startup Lua = 1000/);
strict.match(joined.report,/Indexing server mods = 4000/);
strict.match(joined.report,/First mod to server scripts ready = 6000/);
strict.equal(partial.status,'Partial join');
strict.equal(partial.total,null);
strict.doesNotMatch(partial.report,/Indexing server mods/);
strict.doesNotMatch(JSON.stringify([failed,joined,partial]),/private|script>|31-12-26|01-01-27/);
// The ordinary Steam client records fewer steps than the launcher.
const stock=[
  'Loading Mods','Loading Translations','Loading UI texture pack','Loading Scripts',
  'Loading Clothing','Loading Lua','Loading models and animations',
  'STATE: exit zombie.gameStates.TISLogoState','STATE: exit zombie.gameStates.TermsOfServiceState',
  'ConnectToServerState: Start',
  'ConnectToServerState: onItemQueryCompleted handle=private-handle',
  'ConnectToServerState: WorkshopConfirm GetItemState()=private-item',
  'ConnectToServerState: item state CheckItemState -> DownloadPending ID=private-item',
  'ConnectToServerState: item state DownloadPending -> Ready ID=private-item',
  'LOG  : Mod f:0> loading private-first','LOG  : Mod f:0> loading private-last',
  'texturepack: loading private-pack',
  'ERROR: General f:0> AdvancedAnimator$1.visitFileFailed> Exception thrown',
  'ERROR: General f:0> AdvancedAnimator$2.visitFileFailed> Exception thrown',
  'WARN : Lua f:0> private-warning',
  '[PersistentSurvivalCommunity] (OnResetLua:ConnectedToServer)',
  'STATE: exit zombie.gameStates.LoadingQueueState',
  'IsoMetaGrid.Create: begin scanning directories',
  'IsoMetaGrid.Create: finished scanning directories in 1 seconds',
  'IsoMetaGrid.Create: begin loading','triggerEvent OnInitWorld','client: DoLuaChecksum start',
  'client: DoLuaChecksum end','LoadTileDefinitions end','IsoMetaGrid.Create: finished loading in 5 seconds',
  'triggerEvent OnLoadedMapZones','WorldStreamer.isBusy() loop start','WorldStreamer.isBusy() loop end',
  'Player data received from the server','triggerEvent OnGameTimeLoaded',
  'GlobalObjects.initSystems() start','GlobalObjects.initSystems() end',
  'bWaitForAssetLoadingToFinish2 start','bWaitForAssetLoadingToFinish2 end',
  'game loading took 18 seconds','STATE: exit zombie.gameStates.GameLoadingState'
].map((s,i)=>'[08-03-26 15:22:'+String(i).padStart(2,'0')+'.000] '+
  (/^(?:LOG|WARN|ERROR)/.test(s)?s:'LOG  : General f:0> '+s)+'.').join('\r\n');
const [basic]=analyze(stock);
strict.equal(basic.total,31000);
strict.equal(basic.rows.length,new Set(basic.rows.map(([name])=>name)).size);
strict.ok(basic.rows.length>basic.summary && basic.summary>0);
strict.match(basic.report,/^Years in Autumn \| Join report 3/);
strict.match(basic.report,/Workshop download requests seen = 1/);
strict.match(basic.report,/Workshop ready notices = 1/);
strict.match(basic.report,/Animation file warnings = 2/);
strict.match(basic.report,/Longest mod gap follows entry = 1/);
strict.match(basic.report,/Longest time between mod entries = 1000/);
strict.match(basic.report,/Startup mods to translations = 1000/);
strict.match(basic.report,/Translations and fonts to UI textures = 1000/);
strict.match(basic.report,/Connection to Workshop reply = 1000/);
strict.match(basic.report,/Last texture pack to first Lua message = 3000/);
strict.match(basic.report,/First Lua message to scripts ready = 1000/);
strict.match(basic.report,/Map data loading = 5000/);
strict.match(basic.report,/Map zones ready to streaming = 1000/);
strict.match(basic.report,/Streaming done to player data = 1000/);
strict.match(basic.report,/Streaming done to world events = 2000/);
strict.match(basic.report,/Connection to game loaded = 30000/);
strict.match(basic.report,/Game loaded to screen exit = 1000/);
strict.doesNotMatch(JSON.stringify(basic),/private|08-03-26|15:22|Startup mod scan/);
strict.equal(analyze(stock.split('game loading took')[0])[0].total,null);
const events=[
  'ConnectToServerState: Start',
  'STATE: exit zombie.gameStates.GameLoadingState',
  'Waiting for player-connect response from server',
  'ERROR: Multiplayer f:1 at Player.isConsistent   > player is not found',
  'WARN : General f:2 at ConnectedPacket.parse   > ReceivePlayerConnect: guid=8390445588990 mtu=1492',
  '[ZoneDirector]    [ZoneDirector][AssignmentDelivery] queuedUnique=7 oldestQueuedMs=3 requested=9 received=5 maxReplyMs=8136 missing=4 excluded=0',
  '[ZoneDirector][AssignmentDelivery] queuedUnique=0 oldestQueuedMs=0 requested=14 received=10 maxReplyMs=8234 missing=5 excluded=0',
  'STATE: yield zombie.gameStates.IngameState',
  'waiting for UdpEngine thread termination',
  'ERROR: Multiplayer f:6 at Player.isConsistent > player is not found',
  'ConnectToServerState: Start',
  'STATE: exit zombie.gameStates.GameLoadingState',
  'Waiting for player-connect response from server',
  'WARN : General f:2 at OtherMod.parse > ReceivePlayerConnect: guid=912345678901 mtu=1492',
  'LOG  : Lua f:0> [ZoneDirector][AssignmentDelivery] queuedUnique=7 oldestQueuedMs=2 requested=1 received=2 maxReplyMs=752 missing=8',
  'waiting for UdpEngine thread termination',
  'WARN : General f:2 at ConnectedPacket.parse > ReceivePlayerConnect: guid=912345678901 mtu=1492'
];
const simulate=list=>analyze(list.map((s,i)=>
  '[07-04-26 12:24:'+String(i).padStart(2,'0')+'.780] '+
  (/^(?:LOG|WARN|ERROR)/.test(s)?s:'LOG  : General f:0 st:0> '+s)+'.').join('\n'));
const [ok,unanswered]=simulate(events);
strict.equal(ok.status,'Player reply recorded');
strict.equal(ok.total,1000);
strict.match(ok.report,/Waiting for player reply = 2000/);
strict.match(ok.report,/Connection to player reply = 4000/);
strict.match(ok.report,/Player lookup errors after screen exit = 1\n/);
strict.match(ok.report,/Longest assignment response including retries \(ms\) = 8234/);
strict.match(ok.report,/Assignment replies marked missing = 5/);
strict.match(ok.report,/Player reply to network shutdown = 4000/);
strict.match(ok.report,/Last assignment sample to network shutdown = 2000/);
strict.doesNotMatch(JSON.stringify([ok,unanswered]),/839044|912345|guid|1492|12:24|OtherMod|8136/);
strict.equal(unanswered.status,'Network stopped before a recorded player reply');
strict.match(unanswered.report,/Player wait to network shutdown = 3000/);
strict.doesNotMatch(unanswered.report,/assignment|lookup|Connection to player reply/);
strict.equal(simulate(events.slice(0,3))[0].status,'Player reply absent from this log');
strict.equal(simulate(events.slice(0,2))[0].status,'Loading screen closed');
console.log('Join report tests passed');
