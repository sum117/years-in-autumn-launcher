package yia.launch;

import java.io.*;
import java.nio.channels.*;
import java.nio.file.*;

import static yia.launch.Fileset.*;

final class Session implements AutoCloseable {
    private final FileChannel file;
    private final FileLock lock;
    final Install install;
    private final GameBuild build;
    boolean viewInterfaceOff;
    int presetHint;

    Session(Install install) throws IOException {
        this.install = install;
        this.build = install.build;
        directory(install.data);
        file = FileChannel.open(install.data.resolve("launcher.lock"), StandardOpenOption.CREATE,
                StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
        try {
            FileLock acquired;
            try {
                acquired = file.tryLock();
            } catch (OverlappingFileLockException e) {
                acquired = null;
            }
            require(acquired != null, "Another YIA launcher or client is open.");
            lock = acquired;
        } catch (IOException failure) {
            file.close();
            throw failure;
        }
    }

    void verify(Preferences options) throws IOException, InterruptedException {
        if (build==GameBuild.STEAM) {
            install.progress.stage("Checking Steam files","Game version and required files");
            build.verifySteam(install.steam);
            return;
        }
        build.validate(install.steam);
        options=build.effective(options);
        Path current = install.current();
        require(current != null, "Set up the client before checking it.");
        Reference.verify(current, install.progress,build);
        install.check(current, true);
        install.check(current, false);
        var expected = options.fast() ? GameMemory.choose(Main.memory(),0) : GameMemory.REFERENCE;
        if (!options.heap().equals(expected)) {
            install.check(current, options.unlimited(), options.fast(), options.heap());
        }
        if (options.buddy()) {
            var args=Profile.game(install.steam,install.profile,options.unlimited(),false,options.fast(),build.heap(options),build);
            ZombieBuddy.append(args,install.steam,install.data,build);
        }
    }

    int play(boolean setup, boolean online, boolean unlimited, boolean connect, boolean fast, long start)
            throws IOException, InterruptedException {
        return play(setup, online, connect, new Preferences(0, unlimited, fast, false), start);
    }

    int play(boolean setup, boolean online, boolean connect, Preferences options, long start)
            throws IOException, InterruptedException {
        if (build==GameBuild.STEAM) {
            build.verifySteam(install.steam);
            var selected=build.effective(options);
            Path data=install.profile;
            directory(data);
            Profile.preferences(data,Path.of(System.getProperty("user.home")),false);
            var heap=build.heap(selected);
            var args=GameBuild.steamCommand(install.steam,install.data,connect,heap);
            return launch(install.steam,args,selected,heap,connect,start);
        }
        options=build.effective(options);
        Path game;
        if (setup) {
            game = install.setup(online);
        } else {
            build.validate(install.steam);
            game = install.current();
            require(game != null, "Set up the client before playing.");
            Reference.verify(game, install.progress,build);
        }
        directory(install.profile);
        Profile.preferences(install.profile, Path.of(System.getProperty("user.home")));
        var heap = build.heap(options);
        var args = Profile.game(install.steam, install.profile, options.unlimited(), connect, options.fast(), heap,build);
        if (options.buddy()) {
            install.progress.stage("Checking ZombieBuddy", "Review Java mod prompts in the game");
            ZombieBuddy.append(args,install.steam,install.data,build);
        }
        return launch(game,args,options,heap,connect,start);
    }

    private int launch(Path game, java.util.List<String> args, Preferences options, GameMemory heap,
                       boolean connect, long start) throws IOException, InterruptedException {
        var command = Placement.apply(args);
        var events = new GameProgress(install.progress, connect, start, install.data.resolve("join-times.txt"),build);
        install.progress.stage("Starting Project Zomboid", "Steam  ·  " + heap.label() + " game memory limit");
        var child = Profile.process(command, install.steam, game).start();
        try {
            events.launched(new LoadingStats(child,install.app,start,heap,options));
            events.read(child.getInputStream());
        } finally {
            child.waitFor();
            events.closed();
            viewInterfaceOff=events.viewInterfaceOff();
            presetHint=events.presetHint();
        }
        return child.exitValue();
    }

    public void close() throws IOException {
        try {
            lock.release();
        } finally {
            file.close();
        }
    }
}
