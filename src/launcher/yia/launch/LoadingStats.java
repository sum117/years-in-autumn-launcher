package yia.launch;

import java.io.*;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** Local loading diagnostics. Keep the console reader independent of OS queries. */
final class LoadingStats implements AutoCloseable {
    private static final String VALUE="(?:-|[0-9]{1,13})";
    private static final Pattern COUNTERS=Pattern.compile("("+VALUE+"(?: "+VALUE+"){4})(?: ("+VALUE+"))?");
    private static final String NONE="- - - - -";
    private final StringBuilder rows=new StringBuilder();
    private final Memory memory=new Memory();
    private final int summaryAt;
    private final GameMemory heap;
    private final Preferences settings;
    private final Process game;
    private final Path app;
    private final long start;
    private final Thread worker;
    private Runnable snapshot;
    private volatile boolean closed;
    private volatile Process helper;

    LoadingStats(Process game,Path app,long start,GameMemory heap,Preferences settings) {
        this(game,app,start,heap,settings,false);
    }

    private LoadingStats(Process game,Path app,long start,GameMemory heap,Preferences settings,boolean resumed) {
        this.heap=heap;
        this.settings=settings;
        this.game=game;
        this.app=app;
        this.start=start;
        rows.append(configuration(settings));
        rows.append("\nGame heap limit (MiB) = ").append(heap.limit());
        long total=Main.memory();
        if (total>0) rows.append("\nSystem RAM (MiB) = ").append(total>>20);
        if (resumed) rows.append("\nNew samples for this connection. CPU and peak memory still count from game launch.");
        summaryAt=rows.length();
        rows.append("\nLoading samples every 2 s. Missing readings are marked with a dash.\n")
                .append("Game CPU is cumulative across all threads. Available RAM is system-wide.\n");
        if (Profile.WINDOWS) {
            rows.append("Commit, pages in/out and physical disk reads cover the entire PC.\n")
                    .append("Elapsed_ms Available_MiB Game_CPU_ms Commit_pct Pages_in_s Pages_out_s Read_KiB_s Avg_read_us Game_peak_MiB\n");
        } else {
            rows.append("Game disk reads and system I/O stall time are cumulative.\n")
                    .append("Elapsed_ms Available_MiB Game_CPU_ms Game_read_KiB IO_stall_ms Game_peak_MiB\n");
        }
        worker=new Thread(this::collect,"YIA loading statistics");
        worker.setDaemon(true);
    }

    static String configuration(Preferences settings) {
        String version=LoadingStats.class.getPackage().getImplementationVersion();
        if (version==null || !version.matches("[0-9]+[.][0-9]+[.][0-9]+")) version="development";
        return "\nLauncher version = "+version+
                "\nPlatform = "+(Profile.WINDOWS ? "Windows" : "Linux")+
                "\nGame memory selection = "+(settings.memory()==0 ? "Auto" : "Manual")+
                "\nYIA loading and display fixes = "+(settings.fast() ? "on" : "off")+
                "\nZombieBuddy requested = "+(settings.buddy() ? "yes" : "no")+
                "\nFrame limit selection = "+(settings.unlimited() ? "Uncapped" : "Saved");
    }

    // Loading stops at world entry. Rejoining from the same game needs a
    // fresh sample window without a helper running throughout gameplay.
    LoadingStats onConnection() {
        if (!closed && worker.isAlive()) return this;
        var next=new LoadingStats(game,app,start,heap,settings,true);
        next.start(snapshot);
        return next;
    }

    void start(Runnable snapshot) {
        this.snapshot=snapshot;
        worker.start();
    }
    synchronized String report() {
        return rows.substring(0,summaryAt)+memory.summary()+rows.substring(summaryAt);
    }

    static final class Memory {
        private long peak=-1, lowest=-1, at=-1;

        void sample(long stamp,long available,long residentPeak) {
            peak=Math.max(peak,residentPeak);
            if (available>=0 && (lowest<0 || available<lowest)) {
                lowest=available;
                at=stamp;
            }
        }

        String summary() {
            return (peak<0 ? "" : "\nGame peak resident memory (MiB) = "+peak)
                    +(lowest<0 ? "" : "\nLowest sampled available RAM (MiB) = "+lowest+
                            "\nLowest available RAM sample (ms from launch) = "+at);
        }
    }

    record Reading(String fields,long peakMiB) {
        static final Reading MISSING=new Reading(NONE,-1);
    }

    static Reading counters(String line) {
        if (line==null) return Reading.MISSING;
        var result=COUNTERS.matcher(line);
        if (!result.matches()) return Reading.MISSING;
        String peak=result.group(2);
        return new Reading(result.group(1),peak==null || peak.equals("-") ? -1 : Long.parseLong(peak));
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
            var command=new ProcessBuilder(exe.toAbsolutePath().toString(),"--loading-counters");
            command.environment().put("YIA_GAME_COUNTER_PID",Long.toString(game.pid()));
            return command.redirectError(ProcessBuilder.Redirect.DISCARD).start();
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

    private static long units(long n,long scale) { return n<0 ? -1 : n/scale; }
    private static String display(long value) { return value<0 ? "-" : Long.toString(value); }

    private void collect() {
        try {
            helper=openCounters();
            BufferedReader response=helper==null ? null : helper.inputReader(StandardCharsets.US_ASCII);
            var os=ManagementFactory.getOperatingSystemMXBean();
            for (int i=0; !closed && game.isAlive() && i<1800; i++) {
                long stamp=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);
                String cpu=game.info().totalCpuDuration().map(d->Long.toString(d.toMillis())).orElse("-");
                String extra;
                long free,peak=-1;
                if (Profile.WINDOWS) {
                    free=os instanceof com.sun.management.OperatingSystemMXBean mx ? units(mx.getFreeMemorySize(),1<<20) : -1;
                    extra=NONE;
                    if (response!=null) {
                        try {
                            helper.getOutputStream().write('?');
                            helper.getOutputStream().flush();
                            String line=response.readLine();
                            if (line==null) response=null;
                            var reading=counters(line);
                            extra=reading.fields();
                            peak=reading.peakMiB();
                        } catch (IOException missing) {
                            response=null;
                        }
                    }
                } else {
                    free=units(proc(Path.of("/proc/meminfo"),"MemAvailable:"),1024);
                    Path process=Path.of("/proc",Long.toString(game.pid()));
                    peak=units(proc(process.resolve("status"),"VmHWM:"),1024);
                    long read=units(proc(process.resolve("io"),"read_bytes:"),1024);
                    long delay=units(proc(Path.of("/proc/pressure/io"),"some "),1000);
                    extra=display(read)+" "+display(delay);
                }
                synchronized(this) {
                    if (closed) break;
                    memory.sample(stamp,free,peak);
                    rows.append(stamp).append(' ').append(display(free)).append(' ').append(cpu)
                            .append(' ').append(extra).append(' ').append(display(peak)).append('\n');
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
