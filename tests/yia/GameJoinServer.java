package yia;

import java.lang.reflect.Method;

/** Optional integration test. Run with the 42.23.0 game JAR on the classpath. */
public final class GameJoinServer {
    private static final String FIXTURE = """
            local function original(self, host, port, password)
                self.original = true
                return password
            end
            BootstrapConnectPopup = {connect=original}
            getSteamModeActive = function() return steam end
            JoypadState = {getMainMenuJoypad=function() return nil end}
            local function visible(self, value) self.shown = value end
            local ui = {created=true, accountList={items={}}, setVisible=visible}
            function ui:selectInternetServer(s) self.selected = s end
            function ui:connectFromBrowser(s) self.picker = s end
            local login = {setVisible=visible}
            function login:setServer(h, p) self.host=h self.port=p end
            MainScreen = {instance={bootstrapConnectPopup=BootstrapConnectPopup,
                                    serverConnectPopup=login, multiplayer=ui}}
            local saved = {}
            function saved:getIp() return savedHost end
            function saved:getPort() return savedPort end
            function saved:getAccounts() return self end
            function saved:isEmpty() return empty end
            ui.accountList.items = {{item={type="account"}}, {item={type="server", server=saved}}}

            function check(host, port, password, expected)
                local popup = BootstrapConnectPopup
                ui.selected, ui.picker, ui.shown, login.shown, popup.original = nil,nil,false,false,false
                local result = popup:connect(host, port, password)
                if popup.connect ~= original then return "not restored" end
                if expected == "original" then
                    return popup.original and result == password and not ui.shown and not login.shown
                end
                if popup.original then return "unexpected lookup" end
                if expected == "picker" then
                    return ui.shown and ui.selected == saved and ui.picker == saved and not login.shown
                end
                return not ui.shown and login.shown and login.host == host and login.port == "16261"
            end
            """;

    public static void main(String[] args) throws Exception {
        var platform = Class.forName("se.krka.kahlua.j2se.J2SEPlatform");
        var instance = platform.getMethod("getInstance").invoke(null);
        var env = platform.getMethod("newEnvironment").invoke(instance);
        var vm = Class.forName("se.krka.kahlua.vm.KahluaThread");
        var thread = vm.getConstructor(Class.forName("se.krka.kahlua.vm.Platform"),
                Class.forName("se.krka.kahlua.vm.KahluaTable")).newInstance(instance, env);
        Method compile = Class.forName("se.krka.kahlua.luaj.compiler.LuaCompiler").getMethod(
                "loadstring", String.class, String.class, Class.forName("se.krka.kahlua.vm.KahluaTable"));
        Method call = vm.getMethod("pcall", Object.class, Object[].class);
        call.invoke(thread, compile.invoke(null, FIXTURE, "Fixture", env), new Object[0]);
        for (String test : new String[]{
                "return check(ip,'16261',nil,'picker')",
                "empty=true return check(ip,'16261',nil,'login')",
                "savedHost='other' return check(ip,'16261',nil,'login')",
                "savedPort=16262 return check(ip,'16261',nil,'login')",
                "return check('other','16261',nil,'original')",
                "return check(ip,'16262',nil,'original')",
                "return check('76561198000000000','0',nil,'original')",
                "return check(ip,'16261','supplied','original')",
                "steam=false return check(ip,'16261',nil,'original')"}) {
            if (!JoinServer.install(env, thread, "66.51.99.128:16261")) throw new AssertionError("setup");
            String source = "ip='66.51.99.128' steam=true savedHost=ip savedPort=16261 empty=false " + test;
            Object chunk = compile.invoke(null, source, "Check", env);
            var result = (Object[])call.invoke(thread, chunk, new Object[0]);
            if (result.length != 2 || !Boolean.TRUE.equals(result[0]) || !Boolean.TRUE.equals(result[1]))
                throw new AssertionError(test + " " + java.util.Arrays.toString(result));
        }
        System.out.println("42.23.0 sign-in routing passed");
    }
}
