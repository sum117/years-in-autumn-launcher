package yia.launch;

import java.io.*;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** Local loading diagnostics. Keep the console reader independent of OS queries. */
final class LoadingStats implements AutoCloseable {
    private static final Pattern COUNTERS=Pattern.compile("(?:-|[0-9]{1,13})(?: (?:-|[0-9]{1,13})){4}");
    private static final String NONE="- - - - -";
    private final StringBuilder rows=new StringBuilder();
    private final Process game;
    private final Path app;
    private final long start;
    private final Thread worker;
    private Runnable snapshot;
    private volatile boolean closed;
    private volatile Process helper;

    LoadingStats(Process game,Path app,long start,GameMemory heap) {
        this.game=game;
        this.app=app;
        this.start=start;
        rows.append("\nGame heap limit (MiB) = ").append(heap.limit());
        long total=Main.memory();
        if (total>0) rows.append("\nSystem RAM (MiB) = ").append(total>>20);
        rows.append("\nLoading samples every 2 s. Missing readings are marked with a dash.\n")
                .append("Game CPU is cumulative across all threads. Available RAM is system-wide.\n");
        if (Profile.WINDOWS) {
            rows.append("Commit, pages in/out and physical disk reads cover the entire PC.\n")
                    .append("Elapsed_ms Available_MiB Game_CPU_ms Commit_pct Pages_in_s Pages_out_s Read_KiB_s Avg_read_us\n");
        } else {
            rows.append("Game disk reads and system I/O stall time are cumulative.\n")
                    .append("Elapsed_ms Available_MiB Game_CPU_ms Game_read_KiB IO_stall_ms\n");
        }
        worker=new Thread(this::collect,"YIA loading statistics");
        worker.setDaemon(true);
    }

    void start(Runnable snapshot) {
        this.snapshot=snapshot;
        worker.start();
    }
    synchronized String report() { return rows.toString(); }

    static String counters(String line) {
        return line!=null && COUNTERS.matcher(line).matches() ? line : NONE;
    }

    // Only use the Windows launcher that started this JVM. A direct JAR launch
    // still records RAM and CPU time without looking up another executable.
    private Process openCounters() {
        if (!Profile.WINDOWS || !Boolean.getBoolean("yia.bootstrap")) return null;
        try {
            String parent=ProcessHandle.current().parent().flatMap(p->p.info().command()).orElse("");
            Path exe=app.resolveSibling("YIA.exe");
            if (parent.isEmpty() || !Files.isRegularFile(exe,LinkOption.NOFOLLOW_LINKS)
                    || !Files.isSameFile(exe,Path.of(parent))) return null;
            return new ProcessBuilder(exe.toAbsolutePath().toString(),"--loading-counters")
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
        } catch (IOException | RuntimeException unavailable) {
            return null;
        }
    }

    static long proc(Path path,String prefix) {
        try (var lines=Files.newBufferedReader(path,StandardCharsets.US_ASCII)) {
            for (String line; (line=lines.readLine())!=null; ) {
                if (!line.startsWith(prefix)) continue;
                String value=line.substring(prefix.length()).trim();
                if (prefix.equals("some ")) value=value.substring(value.lastIndexOf('=')+1);
                else if (value.endsWith(" kB")) value=value.substring(0,value.length()-3).trim();
                return Long.parseLong(value);
            }
        } catch (IOException | RuntimeException ignored) { }
        return -1;
    }

    private static String units(long n, long per) { return n<0 ? "-" : Long.toString(n/per); }

    private void collect() {
        try {
            helper=openCounters();
            BufferedReader response=helper==null ? null : helper.inputReader(StandardCharsets.US_ASCII);
            var os=ManagementFactory.getOperatingSystemMXBean();
            for (int i=0; !closed && game.isAlive() && i<1800; i++) {
                long stamp=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);
                String cpu=game.info().totalCpuDuration().map(d->Long.toString(d.toMillis())).orElse("-");
                String free,extra;
                if (Profile.WINDOWS) {
                    free=os instanceof com.sun.management.OperatingSystemMXBean mx ? units(mx.getFreeMemorySize(),1<<20) : "-";
                    extra=NONE;
                    if (response!=null) {
                        try {
                            helper.getOutputStream().write('?');
                            helper.getOutputStream().flush();
                            String line=response.readLine();
                            if (line==null) response=null;
                            extra=counters(line);
                        } catch (IOException missing) {
                            response=null;
                        }
                    }
                } else {
                    free=units(proc(Path.of("/proc/meminfo"),"MemAvailable:"),1024);
                    String read=units(proc(Path.of("/proc",Long.toString(game.pid()),"io"),"read_bytes:"),1024);
                    String delay=units(proc(Path.of("/proc/pressure/io"),"some "),1000);
                    extra=read+" "+delay;
                }
                synchronized(this) {
                    if (closed) break;
                    rows.append(stamp).append(' ').append(free).append(' ').append(cpu).append(' ').append(extra).append('\n');
                }
                // Do not hold the sample lock while the timeline takes a snapshot.
                if (i%8==0) snapshot.run();
                Thread.sleep(2000);
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException ignored) {
            // Diagnostics are optional, including on restricted accounts.
        } finally {
            stopHelper();
        }
    }

    private void stopHelper() {
        Process current=helper;
        if (current!=null && current.isAlive()) current.destroy();
    }

    @Override public void close() {
        closed=true;
        worker.interrupt();
        stopHelper();
    }
}
