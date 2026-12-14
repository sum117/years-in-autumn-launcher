package yia;

import java.lang.reflect.Method;
import java.util.function.Consumer;

/** Draw behind the game's own loading text, progress, dialogs and errors. */
public final class LoadingArt {
    private static Method shared, ready, paint;
    private static Object renderer;
    private static boolean disabled, announced;
    private static final String PATH = "media/ui/yia/autumn.png";

    private LoadingArt() {}

    private static void init() throws ReflectiveOperationException {
        Class<?> type = Class.forName("zombie.core.textures.Texture");
        Class<?> sprites = Class.forName("zombie.core.SpriteRenderer");
        shared = type.getMethod("getSharedTexture", String.class);
        ready = type.getMethod("isReady");
        renderer = sprites.getField("instance").get(null);
        paint = sprites.getMethod("renderi", type, int.class, int.class, int.class, int.class,
                float.class, float.class, float.class, float.class, Consumer.class);
    }

    public static void draw(int width, int height) {
        if (disabled || width < 1 || height < 1) return;
        try {
            if (paint == null) init();
            Object texture = shared.invoke(null, PATH);
            if (texture == null || !Boolean.TRUE.equals(ready.invoke(texture))) return;
            int w = Math.min(width, height*2);
            int h = Math.round(w*9f/16);
            int x = (width-w)/2;
            int y = Math.round(height*.248f - h*.562f);
            paint.invoke(renderer, texture, x,y,w,h, 1f,1f,1f,1f,null);
            // The intro and game status stay legible on all aspect ratios.
            int start = Math.max(y, Math.round(y+h*.74f));
            int end = Math.min(y+h, Math.round(height*.50f));
            if (start < end) {
                int strips = Math.min(40,end-start);
                for (int i=0; i<strips; i++) {
                    float t=(i+.5f)/strips;
                    int y1=start+(end-start)*i/strips;
                    int y2=start+(end-start)*(i+1)/strips;
                    paint.invoke(renderer, null, x,y1,w,y2-y1, 0f,0f,0f,t*t*(3-2*t),null);
                }
            }
            if (end<y+h) paint.invoke(renderer, null, x,end,w,y+h-end,0f,0f,0f,1f,null);
            if (!announced) {
                announced=true;
                System.out.println("[YIA] Loading artwork ready");
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            disabled=true;
            System.err.println("[YIA] Loading artwork unavailable. Keeping the game background.");
        }
    }
}
