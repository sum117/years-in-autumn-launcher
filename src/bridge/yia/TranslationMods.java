package yia;

import java.util.List;

/**
 * Which of the player's own mods join a server that does not run them. The game lets in every enabled mod that has
 * nothing but translations under media, and with it every mod that one requires. An add-on with no media files at all
 * passes that test. When it requires ZombieBuddy, the game loads ZombieBuddy.lua, the server has no such file, and
 * the player is turned away at the Lua check. A mod stays out unless the server runs everything it requires.
 */
public final class TranslationMods {
    private TranslationMods() {}

    public static boolean joins(boolean translation, Object info) {
        if (!translation || info==null) return translation;
        try {
            var required=(List<?>)info.getClass().getMethod("getRequire").invoke(info);
            if (required==null) return true;
            // The game keeps blanks around names and an empty name for "require=".
            var names=required.stream().map(v -> v.toString().trim()).filter(v -> !v.isEmpty()).toList();
            if (names.isEmpty()) return true;
            var client=Class.forName("zombie.network.GameClient",true,info.getClass().getClassLoader());
            var server=(List<?>)client.getField("serverMods").get(client.getField("instance").get(null));
            if (server.containsAll(names)) return true;
            System.out.println("[YIA] Left out "+info.getClass().getMethod("getId").invoke(info)
                    +": it requires "+names+", which this server does not run");
            return false;
        } catch (ReflectiveOperationException changed) {
            return true;
        }
    }
}
