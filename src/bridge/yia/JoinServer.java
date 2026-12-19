package yia;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** One startup invite to the known dedicated server. Runs on the game's Lua thread. */
public final class JoinServer {
    private JoinServer() {}

    private static final String SCRIPT = "BootstrapConnectPopup.lua";
    private static final String SHA256 = "32b0eaeb1f22cd6e4af8848ffb4faaa9602acff8a7dae4f8fd2ad52d0d666a3a";

    // The invite lookup distinguishes co-op hosts from dedicated servers. We already
    // know which YIA is. Let the game handle saved accounts, relay choices and login.
    // Passing a numeric port to the invite form would put a saved account's encoded
    // password into a field that expects player input.
    static final String ROUTE = """
            local target = ...
            local popup = BootstrapConnectPopup
            if not popup or not popup.connect then return false end
            local original = popup.connect
            local function first(self, host, port, password)
                if popup.connect == first then popup.connect = original end
                local screen = MainScreen and MainScreen.instance
                local ui = screen and screen.multiplayer
                if password or not ui or not ui.created or not ui.accountList or not screen.serverConnectPopup
                        or self ~= screen.bootstrapConnectPopup or not host or not port
                        or host .. ":" .. port ~= target or not getSteamModeActive() then
                    return original(self, host, port, password)
                end
                local saved
                for _, row in ipairs(ui.accountList.items) do
                    local item = row.item
                    if item.type == "server" and item.server:getIp() == host
                            and item.server:getPort() == tonumber(port) then
                        saved = item.server
                        break
                    end
                end
                local joypad = JoypadState.getMainMenuJoypad()
                if saved and not saved:getAccounts():isEmpty() then
                    ui:setVisible(true, joypad)
                    ui:selectInternetServer(saved)
                    ui:connectFromBrowser(saved)
                else
                    local login = screen.serverConnectPopup
                    login:setServer(host, tostring(port), nil)
                    login:setVisible(true, joypad)
                end
            end
            popup.connect = first
            return true
            """;

    static boolean install(Object env, Object thread, String target) throws ReflectiveOperationException {
        var table = Class.forName("se.krka.kahlua.vm.KahluaTable");
        var compiler = Class.forName("se.krka.kahlua.luaj.compiler.LuaCompiler");
        var closure = compiler.getMethod("loadstring", String.class, String.class, table)
                .invoke(null, ROUTE, "YIAJoin", env);
        var vm = Class.forName("se.krka.kahlua.vm.KahluaThread");
        var result = (Object[]) vm.getMethod("pcall", Object.class, Object[].class)
                .invoke(thread, closure, new Object[]{target});
        return result.length == 2 && Boolean.TRUE.equals(result[0]) && Boolean.TRUE.equals(result[1]);
    }

    public static void loaded(String file) {
        if (file == null || !file.endsWith("/" + SCRIPT) && !file.endsWith("\\" + SCRIPT)) return;
        String target = System.clearProperty("yia.joinServer");
        if (target == null) return;
        try {
            Path script = Path.of("media/lua/client/OptionScreens", SCRIPT).toAbsolutePath();
            if (script.equals(Path.of(file).toAbsolutePath().normalize()) &&
                    SHA256.equals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                            .digest(Files.readAllBytes(script))))) {
                var manager = Class.forName("zombie.Lua.LuaManager");
                if (install(manager.getField("env").get(null), manager.getField("thread").get(null), target)) {
                    System.out.println("[YIA] Dedicated server sign-in ready");
                    return;
                }
            }
        } catch (IOException | NoSuchAlgorithmException | ReflectiveOperationException | RuntimeException | LinkageError e) {
            System.err.println("[YIA] Sign-in setup failed (" + e.getClass().getSimpleName() + ")");
        }
        System.err.println("[YIA] Using regular Steam invite handling");
    }
}
