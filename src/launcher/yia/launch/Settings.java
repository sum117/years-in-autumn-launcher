package yia.launch;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicSliderUI;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.*;
import static yia.launch.Theme.*;

final class Settings {
    enum Action { SAVE, VERIFY, REPAIR, IMPORT, FOLDER, CANCEL }

    private final JDialog dialog;
    private final GameBuild build;
    private final JSlider memory;
    private final JLabel amount, hint;
    private final JCheckBox cap, quick, buddy, plain;
    private final long ram = Main.memory();
    private boolean automatic;
    private Action action=Action.CANCEL;

    Settings(JFrame parent, Theme theme, Preferences values, GameBuild build, Runnable workshop) {
        this.build=build;
        dialog=new JDialog(parent, "Client settings", true);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        var body=panel(new BorderLayout(0,15));
        body.setBorder(new EmptyBorder(19,26,20,26));

        var title=panel(new BorderLayout());
        title.add(theme.label("Client settings",32,TEXT),BorderLayout.WEST);
        var version=Settings.class.getPackage().getImplementationVersion();
        if (version==null) version="DEV";
        title.add(theme.label("YIA "+version+"     /     BUILD "+build.version,17,ACCENT),BorderLayout.EAST);
        body.add(title,BorderLayout.NORTH);

        var controls=panel(new GridLayout(0,1,0,6));
        var section=panel(new BorderLayout(0,18));
        var heap=panel(new BorderLayout(0,3));
        var head=panel(new BorderLayout(18,0));
        head.add(theme.label("Game memory",23,TEXT), BorderLayout.WEST);
        amount=theme.label("",23,GOLD);
        amount.setHorizontalAlignment(SwingConstants.RIGHT);
        head.add(amount,BorderLayout.CENTER);
        hint=theme.label("",17,MUTED);
        automatic=values.memory()==0;
        memory=new JSlider(GameMemory.minimum(ram)/GameMemory.STEP,GameMemory.maximum(ram)/GameMemory.STEP,
                values.heap().limit()/GameMemory.STEP);
        memory.setUI(new Track(memory));
        memory.setMinorTickSpacing(1);
        memory.setSnapToTicks(true);
        memory.setOpaque(false);
        memory.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        memory.getAccessibleContext().setAccessibleName("Game memory in half GiB steps");
        memory.addChangeListener(e->{automatic=false; update();});
        head.add(theme.link("Auto",()->{
            memory.setValue(GameMemory.automatic(ram)/GameMemory.STEP);
            automatic=true;
            update();
            memory.requestFocusInWindow();
        }),BorderLayout.EAST);
        heap.add(head,BorderLayout.NORTH);
        var range=panel(new BorderLayout(10,0));
        range.add(theme.label(label(memory.getMinimum()),17,ACCENT),BorderLayout.WEST);
        range.add(memory,BorderLayout.CENTER);
        range.add(theme.label(label(memory.getMaximum()),17,ACCENT),BorderLayout.EAST);
        heap.add(range,BorderLayout.CENTER);
        var below=panel(new BorderLayout(18,0));
        below.add(hint,BorderLayout.WEST);
        below.add(theme.link("Normal game memory",this::normalMemory),BorderLayout.EAST);
        heap.add(below,BorderLayout.SOUTH);
        section.add(heap,BorderLayout.NORTH);

        cap=check(theme,"Uncap FPS in the game",values.unlimited());
        quick=check(theme,"Use YIA loading and display fixes",values.fast());
        buddy=check(theme,"Load installed ZombieBuddy "+ZombieBuddy.VERSION,values.buddy());
        plain=check(theme,"Use installed Steam files without optimizers",values.plain());
        if (build==GameBuild.CURRENT) {
            controls.add(plain);
            cap.setEnabled(!plain.isSelected());
            quick.setEnabled(!plain.isSelected());
            buddy.setEnabled(!plain.isSelected());
            plain.addItemListener(e->{
                cap.setEnabled(!plain.isSelected());
                quick.setEnabled(!plain.isSelected());
                buddy.setEnabled(!plain.isSelected());
                update();
            });
        }
        controls.add(cap);
        controls.add(quick);
        var mods=panel(new BorderLayout(15,0));
        mods.add(buddy,BorderLayout.CENTER);
        mods.add(theme.link("Workshop",workshop),BorderLayout.EAST);
        if (build.buddy()) controls.add(mods);
        var help=panel(new GridLayout(0,1,0,1));
        help.add(theme.label("Viewpoint needs two steps. Tick ZombieBuddy here and Save. Then open Tuned menu > Mods",17,MUTED));
        help.add(theme.label("and turn on ZombieBuddy, Viewpoint and your add-ons. YIA remembers them.",17,MUTED));
        section.add(controls,BorderLayout.CENTER);
        if (build==GameBuild.LEGACY) {
            help.add(theme.label("Only approve Java mods you trust. They run with your account’s permissions.",17,MUTED));
        } else {
            help.add(theme.label("Only approve trusted Java mods that support your game version.",17,MUTED));
            var mode=theme.label("",17,MUTED);
            Runnable explain=()->{
                boolean missing=buddy.isSelected() && !quick.isSelected() && !plain.isSelected();
                mode.setText(missing ? "Turn on YIA fixes for Viewpoint 0.1.7.1 building controls."
                        : "Steam mode uses its own profile and keeps your saved FPS limit.");
                mode.setForeground(missing ? GOLD : MUTED);
            };
            for (var option : new JCheckBox[]{buddy,quick,plain}) option.addItemListener(e->explain.run());
            explain.run();
            help.add(mode);
        }
        section.add(help,BorderLayout.SOUTH);
        update();
        body.add(section,BorderLayout.CENTER);

        var footer=panel(new BorderLayout(22,0));
        var tools=panel(new FlowLayout(FlowLayout.LEFT,0,0));
        tools.add(theme.link("Verify",()->finish(Action.VERIFY)));
        tools.add(Box.createHorizontalStrut(18));
        if (build.selection(values).tuned()) {
            tools.add(theme.link("Repair",()->finish(Action.REPAIR)));
            tools.add(Box.createHorizontalStrut(18));
        }
        tools.add(theme.link("Import settings",()->finish(Action.IMPORT)));
        tools.add(Box.createHorizontalStrut(18));
        tools.add(theme.link("Open folder",()->finish(Action.FOLDER)));
        var left=panel(new GridBagLayout());
        left.add(tools);
        footer.add(left,BorderLayout.WEST);
        var buttons=panel(new GridLayout(1,2,9,0));
        buttons.add(theme.button("Cancel",false,()->finish(Action.CANCEL)));
        var save=theme.button("Save",true,()->finish(Action.SAVE));
        buttons.add(save);
        footer.add(buttons,BorderLayout.EAST);
        body.add(footer,BorderLayout.SOUTH);
        dialog.setContentPane(body);
        dialog.getRootPane().setDefaultButton(save);
        dialog.getRootPane().registerKeyboardAction(e->finish(Action.CANCEL),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE,0),JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.pack();
        dialog.setMinimumSize(dialog.getSize());
        dialog.setLocationRelativeTo(parent);
    }

    private void update() {
        var choice=GameMemory.choose(ram,memory.getValue()*GameMemory.STEP);
        String text=(automatic ? "Auto   ·   " : "")+choice.label();
        amount.setText(text);
        memory.getAccessibleContext().setAccessibleDescription(text);
        hint.setForeground(choice.limit()<GameMemory.TARGET ? GOLD : MUTED);
        hint.setText(choice.limit()<GameMemory.TARGET ? "Below YIA’s 6 GiB minimum. Joining may stall or fail." :
                !plain.isSelected() && choice.fixed() ? "The 8 GiB profile reserves its full heap at launch." :
                "YIA needs 6 GiB. Leave room for your system and graphics.");
    }

    private void normalMemory() {
        String line=GameMemory.choose(ram,memory.getValue()*GameMemory.STEP).launchOption();
        var text=message("A game update or Steam’s file check puts the normal game back to 3 GB. This line in "+
                "Steam’s Launch Options stays.\n\n"+line+"\n\nIn Steam, right-click Project Zomboid, then Properties > "+
                "General > Launch Options.\n\n"+
                "• Box empty: paste the line.\n"+
                "• Box has %command%: paste it right after %command%.\n"+
                "• Box already has --: type only "+line.substring(0,line.length()-3)+" just before those dashes.\n"+
                "• Anything else: paste the line in front of it.\n\n"+
                "Keep the two dashes at the end. The game ignores the line without them, and does not start with two "+
                "sets of dashes. YIA changes nothing in Steam.");
        if (JOptionPane.showOptionDialog(dialog,text,"Memory for the normal game",JOptionPane.DEFAULT_OPTION,
                JOptionPane.PLAIN_MESSAGE,null,new Object[]{"Copy line","Close"},"Copy line")==0)
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(line),null);
    }

    private static String label(int value) {
        return new GameMemory(value*GameMemory.STEP,false).label();
    }

    private static JCheckBox check(Theme theme, String text, boolean selected) {
        var box=new JCheckBox(text,selected);
        box.setOpaque(false);
        box.setFont(theme.display.deriveFont(19f));
        box.setForeground(TEXT);
        box.putClientProperty(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        box.setIcon(new Icon() {
            public int getIconWidth() { return 18; }
            public int getIconHeight() { return 18; }
            public void paintIcon(Component c,Graphics g,int x,int y) {
                var draw=(Graphics2D)g.create();
                smooth(draw);
                boolean on=box.isSelected();
                draw.setColor(on ? GOLD : PANEL);
                draw.fillRoundRect(x+1,y+1,16,16,5,5);
                draw.setColor(box.hasFocus() ? TEXT : on ? GOLD : ACCENT);
                draw.drawRoundRect(x+1,y+1,16,16,5,5);
                if (on) {
                    draw.setColor(INK);
                    draw.setStroke(new BasicStroke(2f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
                    draw.drawPolyline(new int[]{x+5,x+8,x+13},new int[]{y+9,y+12,y+6},3);
                }
                draw.dispose();
            }
        });
        box.setIconTextGap(9);
        box.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return box;
    }

    private void finish(Action next) {
        action=next;
        dialog.dispose();
    }

    Action show() {
        SwingUtilities.invokeLater(memory::requestFocusInWindow);
        dialog.setVisible(true);
        return action;
    }

    Preferences selection() {
        return new Preferences(automatic ? 0 : memory.getValue()*GameMemory.STEP,cap.isSelected(),
                quick.isSelected(),buddy.isSelected(),plain.isSelected());
    }

    /** Keep the standard keyboard actions. Click or drag anywhere on the track. */
    private static final class Track extends BasicSliderUI {
        Track(JSlider slider) { super(slider); }
        @Override protected Dimension getThumbSize() { return new Dimension(22,24); }
        @Override public Dimension getPreferredHorizontalSize() { return new Dimension(280,34); }
        @Override public void paintTrack(Graphics graphics) {
            var g=(Graphics2D)graphics.create();
            smooth(g);
            int y=trackRect.y+trackRect.height/2-3;
            g.setColor(HOVER);
            g.fillRoundRect(trackRect.x,y,trackRect.width,6,6,6);
            g.setColor(GOLD);
            g.fillRoundRect(trackRect.x,y,xPositionForValue(slider.getValue())-trackRect.x,6,6,6);
            g.dispose();
        }
        @Override public void paintFocus(Graphics graphics) {}
        @Override public void paintThumb(Graphics graphics) {
            var g=(Graphics2D)graphics.create();
            smooth(g);
            int x=thumbRect.x+thumbRect.width/2, y=thumbRect.y+thumbRect.height/2;
            if (slider.hasFocus()) {
                g.setColor(TEXT);
                g.drawOval(x-10,y-10,20,20);
            }
            g.setColor(GOLD);
            g.fillOval(x-8,y-8,16,16);
            g.dispose();
        }
        @Override protected TrackListener createTrackListener(JSlider slider) {
            return new TrackListener() {
                private void pick(MouseEvent e) { slider.setValue(valueForXPosition(e.getX())); }
                @Override public void mousePressed(MouseEvent e) {
                    if (!slider.isEnabled() || !SwingUtilities.isLeftMouseButton(e)) return;
                    slider.requestFocusInWindow();
                    slider.setValueIsAdjusting(true);
                    pick(e);
                }
                @Override public void mouseDragged(MouseEvent e) { if (slider.getValueIsAdjusting()) pick(e); }
                @Override public void mouseReleased(MouseEvent e) { slider.setValueIsAdjusting(false); }
            };
        }
    }
}
