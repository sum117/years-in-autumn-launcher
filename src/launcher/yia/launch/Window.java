package yia.launch;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicReference;
import static yia.launch.Theme.*;
import static yia.launch.Fileset.*;

final class Window {
    private final Theme theme;
    private final JFrame frame = new JFrame("Years in Autumn");
    private final JLabel title, description, profile;
    private final JButton join, menu, normal, options;
    private final JProgressBar meter = new JProgressBar(0,1000);
    private final Main.Options launch;
    private final GameBuild build;
    private final Path app;
    private final AtomicReference<Message> pending = new AtomicReference<>();
    private final Timer timer = new Timer(100, e -> tick());
    private long started, lastSecond;
    private Message current;
    private String memory;
    private boolean busy;
    private Preferences preferences;

    private record Message(String phase, String details, long done, long total, long at, boolean finished) {}

    private final Progress updates=new Progress() {
        public void show(String phase, String detail, long done, long total) {
            offer(new Message(phase,detail,done,total,System.nanoTime(),false));
        }
        public void gameStage(String phase, String detail, long elapsedMs, boolean finished) {
            offer(new Message(phase,detail,0,-1,System.nanoTime(),finished));
        }
    };

    private void offer(Message m) {
        // Keep one update even when the game processes thousands of files per second.
        if (pending.getAndSet(m)==null) SwingUtilities.invokeLater(()->{
            if (busy && pending.get()!=null && !timer.isRunning()) timer.start();
        });
    }

    static String duration(long seconds) {
        if (seconds<60) return seconds+"s";
        return (seconds/60)+"m "+(seconds%60)+"s";
    }

    static String loadingTime(String heap,long elapsed,long sinceUpdate,boolean finished) {
        String label=heap+" FOR JAVA     /     "+duration(elapsed)+" ELAPSED";
        if (!finished && sinceUpdate>=5) label+="     /     LAST UPDATE "+duration(sinceUpdate)+" AGO";
        return label;
    }

    private void tick() {
        if (!busy) { timer.stop(); return; }
        var m=pending.getAndSet(null);
        if (m!=null) render(m);
        if (current==null) return;
        long now=current.finished ? current.at : System.nanoTime();
        long elapsed=(now-started)/1_000_000_000L;
        if (elapsed!=lastSecond || m!=null) {
            lastSecond=elapsed;
            profile.setText(loadingTime(memory,elapsed,(now-current.at)/1_000_000_000L,current.finished));
        }
        if (current.finished) timer.stop();
    }

    static void open(Main.Options args, Path app, GameBuild build) {
        try {
            var window = new Window(args,app,build);
            window.frame.setVisible(true);
            window.join.requestFocusInWindow();
        } catch (Exception e) {
            JOptionPane.showMessageDialog(null, Main.explain(e), "Years in Autumn", JOptionPane.ERROR_MESSAGE);
        }
    }

    Window(Main.Options args, Path app, GameBuild build) throws Exception {
        this.build=build;
        this.app=app;
        this.launch=args;
        theme=new Theme();
        preferences=Preferences.load(args,build);

        frame.setIconImage(theme.icon);
        frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                if (busy) frame.setState(Frame.ICONIFIED);
                else frame.dispose();
            }
        });
        var root=panel(new BorderLayout());
        root.add(theme.banner(),BorderLayout.CENTER);

        var bottom=panel(new BorderLayout(0,14));
        bottom.setBorder(new EmptyBorder(8,32,19,32));
        profile=theme.label("",17,ACCENT);
        title=theme.label("",34,TEXT);
        description=theme.label("",19,MUTED);
        var summary=panel(new BorderLayout(18,2));
        var info=panel(new GridLayout(0,1));
        info.add(profile);
        summary.add(info,BorderLayout.NORTH);
        summary.add(title,BorderLayout.CENTER);
        summary.add(description,BorderLayout.SOUTH);
        options=theme.button("Settings",false,this::settings);
        var settingsRow=panel(new GridBagLayout());
        settingsRow.add(options);
        summary.add(settingsRow,BorderLayout.EAST);
        bottom.add(summary,BorderLayout.NORTH);

        join=theme.button("Join YIA",true,() -> start("join"));
        menu=theme.button("YIA menu",false,() -> start("menu"));
        normal=theme.button("Normal game",false,this::normal);
        join.setToolTipText("Connect to " + Profile.SERVER + " through the game's own Steam login");
        menu.setToolTipText("Open the game menu with the YIA player folder");
        normal.setToolTipText("Use your usual Project Zomboid installation and profile");
        var middle=panel(new BorderLayout(0,13));
        meter.setBorder(null);
        meter.setBorderPainted(false);
        meter.setPreferredSize(new Dimension(100,5));
        meter.setBackground(HOVER);
        meter.setForeground(GOLD);
        meter.getAccessibleContext().setAccessibleName("Current step");
        middle.add(meter,BorderLayout.NORTH);
        var actions=panel(new GridLayout(1,3,12,0));
        actions.add(join);
        actions.add(menu);
        actions.add(normal);
        middle.add(actions,BorderLayout.CENTER);
        bottom.add(middle,BorderLayout.CENTER);

        var links=panel(new FlowLayout(FlowLayout.LEADING,0,0));
        links.add(theme.link("Workshop collection",() -> browse(Main.COLLECTION)));
        links.add(Box.createHorizontalStrut(24));
        links.add(theme.link("Discord registration",() -> browse(Profile.COMMUNITY)));
        var footer=panel(new BorderLayout());
        footer.add(links,BorderLayout.WEST);
        footer.add(theme.link("Source & help",() -> browse(Profile.SOURCE)),BorderLayout.EAST);
        bottom.add(footer,BorderLayout.SOUTH);
        root.add(bottom,BorderLayout.SOUTH);
        frame.setContentPane(root);

        GraphicsConfiguration gc=frame.getGraphicsConfiguration();
        var work=gc.getBounds();
        var insets=Toolkit.getDefaultToolkit().getScreenInsets(gc);
        int availW=work.width-insets.left-insets.right, availH=work.height-insets.top-insets.bottom;
        frame.setMinimumSize(new Dimension(Math.min(availW,680),Math.min(availH,456)));
        frame.setSize(Math.min(availW-16,924),Math.min(availH-48,590));
        frame.setLocationRelativeTo(null);
        ready();
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent e) { timer.stop(); }
        });
    }

    private Install installer() throws IOException {
        return new Install(launch.game(),launch.data(),app,updates,build.selection(preferences));
    }

    private void ready() {
        busy=false;
        timer.stop();
        current=null;
        pending.set(null);
        for (JButton button : new JButton[]{join,menu,normal,options}) button.setEnabled(true);
        meter.setValue(0);
        description.setToolTipText(null);
        if (build==GameBuild.UNKNOWN) {
            profile.setText("STEAM     /     UNRECOGNIZED GAME BUILD");
            title.setText("Check for an update");
            description.setText("Use Normal game or get a matching YIA release.");
            join.setEnabled(false);
            menu.setEnabled(false);
            options.setEnabled(false);
            return;
        }
        GameBuild selected=build.selection(preferences);
        var heap=selected.heap(preferences);
        menu.setText(selected.tuned() ? "Tuned menu" : "YIA menu");
        profile.setText("BUILD " + build.version + "     /     " + heap.label() + " FOR JAVA     /     " +
                (selected.effective(preferences).unlimited() ? "UNCAPPED" : "SAVED FPS LIMIT"));
        if (selected==GameBuild.STEAM) {
            join.setText("Join YIA");
            title.setText("Steam client  ·  Optimizers off");
            description.setText("Join when the server is on 42.23. Your YIA profile is separate.");
            if (heap.limit()<GameMemory.TARGET) {
                title.setText("Below YIA’s memory target");
                description.setText("YIA needs 6 GiB for Java. Check Settings before joining.");
            }
            return;
        }
        try {
            Path current=installer().current();
            boolean installed=current!=null && Files.isDirectory(current,LinkOption.NOFOLLOW_LINKS);
            join.setText(installed ? "Join YIA" : "Set up and join");
            title.setText(installed ? "Ready to play" : "Welcome to Years in Autumn");
            description.setText(installed ? "Sign in with your registered name. Steam handles mod updates."
                    : "Register on Discord and subscribe to the Workshop collection.");
            if (heap.limit() < GameMemory.TARGET) {
                title.setText("Below YIA’s memory target");
                description.setText("YIA needs 6 GiB for Java. Check Settings before joining.");
            } else if (selected==GameBuild.CURRENT) {
                title.setText(installed ? "Ready to play" : "Set up for 42.23");
                description.setText(preferences.buddy() ? (ZombieBuddy.enabled(selected.profile(launch.data())) ?
                        "ZombieBuddy on. Review new Java mods in the game." :
                        "ZombieBuddy is ticked. Now turn on Viewpoint in Tuned menu > Mods.") :
                        "Use a 42.23 server and matching mods. Standard fixes on.");
            } else if (!Main.recommended(Main.memory())) {
                title.setText("Normal play recommended");
                description.setText("MiniDoraCat Standard recommends 32 GB of system memory.");
            }
        } catch (IOException failure) {
            title.setText("Check your client");
            description.setText("Use Settings to repair your copy or play normally through Steam.");
        }
    }

    private void render(Message m) {
        current=m;
        title.setText(m.phase);
        String amount=m.total>0 ? String.format(java.util.Locale.ROOT, "  ·  %.1f / %.1f MB",m.done/1e6,m.total/1e6) : "";
        description.setText(m.details+amount);
        description.setToolTipText(m.details+amount);
        meter.setValue(m.total>0 ? (int)Math.min(1000,m.done*1000/m.total) : 0);
    }

    private void error(String message) {
        JOptionPane.showMessageDialog(frame,message(message),"Years in Autumn",JOptionPane.ERROR_MESSAGE);
    }

    private void normal() {
        if (Boolean.getBoolean("yia.bootstrap")) {
            frame.dispose();
            System.exit(Main.NORMAL);
        }
        browse("steam://rungameid/108600");
    }

    private void browse(String url) {
        try {
            if (Profile.WINDOWS) Desktop.getDesktop().browse(URI.create(url));
            else new ProcessBuilder("xdg-open",url).start();
        } catch (Exception problem) {
            error("Open this link in your browser\n"+url);
        }
    }

    private void settings() {
        var settings=new Settings(frame,theme,preferences,build,()->browse(ZombieBuddy.WORKSHOP));
        var result=settings.show();
        if (result==Settings.Action.SAVE) {
            try {
                var next=settings.selection();
                next.write(launch.data(),build);
                preferences=next;
                ready();
            } catch (IOException e) { error(Main.explain(e)); }
        } else if (result==Settings.Action.VERIFY) start("verify");
        else if (result==Settings.Action.REPAIR) start("repair");
        else if (result==Settings.Action.IMPORT) {
            if (JOptionPane.showConfirmDialog(frame,"Copy your options, keys, window layout and mod settings from the normal "+
                    "game?\nThey replace the ones in this YIA profile. YIA keeps the old ones in its data folder.\n"+
                    "Mod lists, saves and logins are not copied. Your normal Zomboid folder is only read.",
                    "Import settings",JOptionPane.OK_CANCEL_OPTION,JOptionPane.PLAIN_MESSAGE)==JOptionPane.OK_OPTION)
                importSettings();
        } else if (result==Settings.Action.FOLDER) {
            try {
                directory(launch.data());
                if (Profile.WINDOWS) Desktop.getDesktop().open(launch.data().toFile());
                else new ProcessBuilder("xdg-open",launch.data().toString()).start();
            } catch (Exception e) {error(Main.explain(e));}
        }
    }

    private static Path normalFolder() {
        return PlayerSettings.normal(Path.of(System.getProperty("user.home")));
    }

    // The session lock keeps this away from a running YIA game, which rewrites its settings when it closes.
    private boolean importSettings() {
        try (var session=new Session(installer())) {
            var result=PlayerSettings.copy(normalFolder(),session.install.profile);
            title.setText(result.files()==0 ? "Nothing to import" : "Settings imported");
            description.setText(result.files()==0 ? "Your settings already match the normal game, or it has none." :
                    result.replaced()==null ? result.files()+" files copied from the normal game." :
                    result.files()+" files copied. Old ones are in "+result.replaced().getFileName()+".");
            return true;
        } catch (IOException problem) {
            error(Main.explain(problem));
            return false;
        }
    }

    /** Asks once per older YIA profile. False means the player closed the question or the copy failed. */
    private boolean offerSettings(GameBuild selected) {
        try {
            Path profile=selected.profile(launch.data());
            if (!PlayerSettings.offer(normalFolder(),profile)) return true;
            int answer=JOptionPane.showOptionDialog(frame,"YIA keeps its own keys, options and mod settings, apart from the "+
                    "normal game.\nCopy yours from the normal game now? This replaces the ones you set in YIA.\n"+
                    "The old ones are kept. You can do this later under Settings > Import settings.",
                    "Bring over your settings",JOptionPane.DEFAULT_OPTION,JOptionPane.QUESTION_MESSAGE,null,
                    new Object[]{"Copy from normal game","Keep YIA settings"},"Keep YIA settings");
            if (answer==0) return importSettings();
            if (answer==1) PlayerSettings.answered(profile);
            return answer==1;
        } catch (IOException problem) {
            error(Main.explain(problem));
            return false;
        }
    }

    private void results(String mode, String failed, boolean interfaceOff, int overlap) {
        ready();
        frame.setState(Frame.NORMAL);
        if (failed!=null) error(failed);
        else if (interfaceOff) {
            title.setText("ViewpointUI turned itself off");
            description.setText("Update both mods or disable the Interface add-on in Mods.");
        } else if (mode.equals("verify") || mode.equals("repair")) {
            title.setText("Client verified");
            description.setText(build.selection(preferences)==GameBuild.STEAM ? "Steam game version and required files match." :
                    "All reference files, Java agents and game settings passed.");
        } else if (overlap>0) {
            title.setText(overlap+" mods listed twice");
            description.setText("Check Mods in the "+menu.getText()+" for duplicate entries.");
        }
    }

    private void start(String mode) {
        if (busy) return;
        long start=System.nanoTime();
        boolean prepare;
        GameBuild selected=build.selection(preferences);
        try {
            selected.checkOptions(launch);
            if (selected.tuned()) {
                Path active=mode.equals("repair") ? null : installer().current();
                prepare=!mode.equals("verify") && (active==null || !Files.isDirectory(active,LinkOption.NOFOLLOW_LINKS));
            } else {
                require(!mode.equals("repair"),"Verify the game files in Steam.");
                prepare=false;
            }
        } catch (IOException failure) {error(Main.explain(failure));return;}
        var heap=selected.heap(preferences);
        if (mode.equals("join") || mode.equals("menu")) {
            String warning=(selected==GameBuild.LEGACY && !Main.recommended(Main.memory()) ?
                    "MiniDoraCat Standard recommends 32 GB of system RAM.\n" : "") +
                    (heap.limit()<GameMemory.TARGET ? "Below YIA’s 6 GiB target, the game may stall or crash.\n" : "");
            if (!warning.isEmpty() && JOptionPane.showConfirmDialog(frame,
                    warning+"Continue with "+heap.label()+" for Java?", "Check available memory",
                    JOptionPane.OK_CANCEL_OPTION,JOptionPane.WARNING_MESSAGE)!=JOptionPane.OK_OPTION) return;
        }
        if ((mode.equals("join") || mode.equals("menu")) && !offerSettings(selected)) return;
        if (prepare) {
            String question = (launch.offline() ? "Use packages already in your YIA folder." :
                    "Download verified copies of PZ Optimization, MiniDoraCat and ASM\n"+
                    "from their GitHub releases and Maven Central (about " +
                    (selected==GameBuild.CURRENT ? 39 : 37) + " MB).") +
                    "\n\nBuild a separate client from your installed game. Allow about 11 GB\nof free space. Steam manages Workshop downloads separately.\n\n"+
                    "By continuing, you choose to use these third-party packages.\n"+
                    "See Source & help for the exact versions and terms.";
            if (JOptionPane.showConfirmDialog(frame,question,"Prepare the tuned client",JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE)!=JOptionPane.OK_OPTION) return;
        }
        pending.set(null);
        busy=true;
        for (JButton b : new JButton[]{join,menu,normal,options}) b.setEnabled(false);
        started=start;
        lastSecond=-1;
        memory=heap.label();
        render(new Message("Checking the installation","Preparing your local profile",0,-1,System.nanoTime(),false));
        tick();
        timer.start();
        new Thread(() -> {
            String error=null;
            boolean disabled=false;
            int repeated=0;
            try (var session=new Session(installer())) {
                switch(mode) {
                    case "repair" -> session.install.setup(!launch.offline());
                    case "verify" -> session.verify(preferences);
                    default -> {
                        int result=session.play(prepare,!launch.offline(),mode.equals("join"),preferences,start);
                        disabled=session.viewInterfaceOff;
                        repeated=session.presetHint;
                        String log=launch.data().relativize(session.install.profile.resolve("player/console.txt")).toString();
                        require(result==0,"Project Zomboid closed with code "+result+". Check "+log+" in the YIA folder.");
                    }
                }
            } catch (Exception problem) { error=Main.explain(problem); }
            String failed=error;
            boolean interfaceOff=disabled;
            int overlap=repeated;
            SwingUtilities.invokeLater(() -> results(mode,failed,interfaceOff,overlap));
        },"YIA launcher").start();
    }
}
