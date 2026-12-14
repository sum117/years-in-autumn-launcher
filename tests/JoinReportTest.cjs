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
console.log('Join report tests passed');
