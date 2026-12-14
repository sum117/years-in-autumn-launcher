package yia;

import java.io.*;
import java.lang.invoke.*;
import java.nio.ByteBuffer;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.CRC32;

import static java.lang.invoke.MethodType.methodType;

/** Use the game's own NativeImage only for simple unmasked PNGs during world loading. */
public final class Pixels {
    private static final int MAX_SOURCE = 4 * 1024 * 1024;
    private static final MethodHandles.Lookup PUBLIC = MethodHandles.publicLookup();
    private static final AtomicBoolean logged = new AtomicBoolean();
    private static volatile boolean unavailable;

    private static final class Engine {
        static final MethodHandle ORIGINAL, LOADER;
        static {
            try {
                var loader = Pixels.class.getClassLoader();
                var image = Class.forName("zombie.core.textures.ImageData",false,loader);
                var state = Class.forName("zombie.gameStates.GameLoadingState",false,loader);
                ORIGINAL = PUBLIC.findConstructor(image,methodType(void.class,InputStream.class,boolean.class));
                LOADER = PUBLIC.findStaticGetter(state,"loader",Thread.class);
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }

    private Pixels() {}

    // Reject unsupported formats before allocating a compressed buffer. Power-of-two
    // dimensions let us make exactly one contiguous copy without touching padding.
    static boolean header(byte[] b) {
        if (b.length < 33) return false;
        var view = ByteBuffer.wrap(b);
        if (view.getLong()!=0x89504e470d0a1a0aL || view.getInt()!=13 || view.getInt()!=0x49484452) return false;
        int w=view.getInt(), h=view.getInt();
        if (w<1 || h<1 || w>2048 || h>2048 || w*h<128*128 ||
                Integer.bitCount(w)!=1 || Integer.bitCount(h)!=1) return false;
        return b[24]==8 && (b[25]==2 || b[25]==6) && b[26]==0 && b[27]==0 && b[28]==0;
    }

    static boolean simple(byte[] b) {
        if (b.length>MAX_SOURCE || !header(b)) return false;
        ByteBuffer view=ByteBuffer.wrap(b);
        CRC32 crc=new CRC32();
        boolean pixels=false;
        for (int i=8; i<=b.length-12;) {
            int length=view.getInt(i);
            if (length<0 || length>b.length-i-12) return false;
            crc.reset();
            crc.update(b,i+4,length+4);
            if ((int)crc.getValue()!=view.getInt(i+8+length)) return false;
            int type=view.getInt(i+4);
            switch (type) {
                case 0x49484452 -> { if (i!=8) return false; } // IHDR
                case 0x49444154 -> pixels=true; // IDAT
                case 0x49454e44 -> { return pixels && length==0 && i+12==b.length; } // IEND
                // Color hints, physical size and text have no effect on either decoder's RGBA output.
                case 0x73524742,0x67414d41,0x6348524d,0x70485973,0x74455874,0x69545874,0x74494d45,
                     0x69434350,0x624b4744,0x73424954,0x7a545874 -> { if (pixels) return false; }
                default -> { return false; } // Includes animation, custom transparency and palettes.
            }
            i+=length+12;
        }
        return false;
    }

    // NativeImage also supports flipping. Keep our per-thread orientation setting
    // away from every engine thread, including the threads that load other images.
    static final class Decoder {
        private static final MethodHandle ORIENTATION, DECODE, PIXELS, EMPTY, LEVEL, REWIND, BUFFER, DISPOSE;
        private static final ThreadPoolExecutor workers;
        static {
            try {
                var stb=Class.forName("org.lwjgl.stb.STBImage");
                var nativeImage=Class.forName("zombie.core.utils.NativeImage");
                var image=Class.forName("zombie.core.textures.ImageData");
                var mip=Class.forName("zombie.core.textures.MipMapLevel");
                ORIENTATION=PUBLIC.findStatic(stb,"stbi_set_flip_vertically_on_load_thread",methodType(void.class,int.class));
                DECODE=PUBLIC.findStatic(nativeImage,"decodePng",methodType(nativeImage,byte[].class));
                PIXELS=PUBLIC.findVirtual(nativeImage,"pixels",methodType(ByteBuffer.class));
                EMPTY=PUBLIC.findConstructor(image,methodType(void.class,int.class,int.class));
                LEVEL=PUBLIC.findGetter(image,"data",mip);
                REWIND=PUBLIC.findVirtual(mip,"rewind",methodType(void.class));
                BUFFER=PUBLIC.findVirtual(mip,"getBuffer",methodType(ByteBuffer.class));
                DISPOSE=PUBLIC.findVirtual(image,"dispose",methodType(void.class));
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
            int count=Math.max(1, Math.min(4,Runtime.getRuntime().availableProcessors()/2));
            workers=new ThreadPoolExecutor(count,count,10,TimeUnit.SECONDS,new ArrayBlockingQueue<>(count),job -> {
                Thread worker=new Thread(job,"YIA texture reader");
                worker.setDaemon(true);
                return worker;
            });
            workers.allowCoreThreadTimeOut(true);
        }

        private static Object decode(byte[] bytes) throws Throwable {
            ORIENTATION.invokeExact(0);
            try (var image=(AutoCloseable)DECODE.invoke(bytes)) {
                var source=(ByteBuffer)PIXELS.invoke(image);
                ByteBuffer view=ByteBuffer.wrap(bytes);
                int w=view.getInt(16),h=view.getInt(20);
                if (source.remaining()!=w*h*4) return null;
                var result=EMPTY.invoke(w,h);
                try {
                    var level=LEVEL.invoke(result);
                    REWIND.invoke(level);
                    ((ByteBuffer)BUFFER.invoke(level)).put(source);
                    return result;
                } catch (Throwable failure) {
                    DISPOSE.invoke(result);
                    throw failure;
                }
            }
        }

        static Object submit(byte[] bytes) {
            var job=workers.submit(() -> {
                try {
                    return decode(bytes);
                } catch (Throwable failure) {
                    if (failure instanceof Error error) throw error;
                    return null;
                }
            });
            boolean interrupted=false;
            try {
                while (true) {
                    try {
                        return job.get();
                    } catch (InterruptedException e) {
                        interrupted=true;
                    } catch (ExecutionException e) {
                        if (e.getCause() instanceof LinkageError problem) throw problem;
                        if (e.getCause() instanceof Error problem) throw problem;
                        return null;
                    }
                }
            } finally {
                if (interrupted) Thread.currentThread().interrupt();
            }
        }
    }

    public static Object load(BufferedInputStream stream,boolean mask) throws Throwable {
        if (!mask && !unavailable && ModCompile.active()) {
            Thread loading=(Thread)Engine.LOADER.invokeExact();
            if (loading!=null && loading.isAlive()) return read(stream);
        }
        return Engine.ORIGINAL.invoke(stream,mask);
    }

    static Object read(BufferedInputStream stream) throws Throwable {
        int size=stream.available();
        if (size>=57 && size<=MAX_SOURCE) {
            stream.mark(33);
            var head=stream.readNBytes(33);
            stream.reset();
            if (header(head)) {
                byte[] bytes=new byte[size];
                int n=stream.readNBytes(bytes,0,size);
                if (n==size && stream.available()==0 && simple(bytes)) {
                    try {
                        Object image=Decoder.submit(bytes);
                        if (image!=null) {
                            if (logged.compareAndSet(false,true)) System.err.println("[YIA] Native PNG loading active");
                            return image;
                        }
                    } catch (LinkageError unsupported) {
                        unavailable=true;
                    } catch (RejectedExecutionException busy) {
                        // Let the file task decode this one directly.
                    }
                }
                var fallback=new SequenceInputStream(new ByteArrayInputStream(bytes,0,n),stream);
                return Engine.ORIGINAL.invoke(fallback,false);
            }
        }
        return Engine.ORIGINAL.invoke(stream,false);
    }
}
