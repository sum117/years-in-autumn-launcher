package yia.launch;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.*;

import static yia.launch.Fileset.resource;

final class Theme {
    static final Color INK = new Color(22,24,15), PANEL = new Color(34,38,26),
            HOVER = new Color(58,64,41), LINE = new Color(95,107,58),
            ACCENT = new Color(168,181,125), TEXT = new Color(237,230,214),
            MUTED = new Color(201,191,166), GOLD = new Color(219,158,64);
    final Font display;
    final BufferedImage art, icon;

    Theme() throws IOException, FontFormatException {
        display = Font.createFont(Font.TRUETYPE_FONT, new ByteArrayInputStream(resource("art/BarlowCondensed-SemiBold.ttf")));
        art = ImageIO.read(new ByteArrayInputStream(resource("art/autumn.png")));
        icon = ImageIO.read(new ByteArrayInputStream(resource("art/badge.png")));
    }

    static void smooth(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    }

    JLabel label(String value, float size, Color color) {
        var text = new JLabel(value);
        text.setFont(display.deriveFont(size));
        text.putClientProperty(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        text.setForeground(color);
        return text;
    }

    JButton button(String text, boolean primary, Runnable action) {
        JButton b = new JButton(text) {
            @Override protected void paintComponent(Graphics graphics) {
                var g = (Graphics2D)graphics.create();
                smooth(g);
                boolean hover = isEnabled() && (getModel().isRollover() || getModel().isArmed());
                Color background = primary ? (hover ? new Color(244,184,88) : GOLD) : (hover ? HOVER : PANEL);
                g.setColor(isEnabled() ? background : PANEL);
                g.fillRoundRect(1,1,getWidth()-2,getHeight()-2,9,9);
                g.setColor(isFocusOwner() ? TEXT : primary && isEnabled() ? background : LINE);
                g.setStroke(new BasicStroke(isFocusOwner() ? 2.5f : 1f));
                g.drawRoundRect(1,1,getWidth()-3,getHeight()-3,9,9);
                g.setColor(!isEnabled() ? LINE : primary ? INK : TEXT);
                FontMetrics m = g.getFontMetrics();
                int y = (getHeight()-m.getHeight())/2 + m.getAscent() + (getModel().isPressed() ? 1 : 0);
                g.drawString(getText(), (getWidth()-m.stringWidth(getText()))/2, y);
                g.dispose();
            }
        };
        b.setRolloverEnabled(true);
        b.setOpaque(false);
        b.setContentAreaFilled(false);
        b.setFont(display.deriveFont(primary ? 23f : 20f));
        b.setBorder(BorderFactory.createEmptyBorder(12,15,12,15));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setFocusPainted(false);
        b.addActionListener(event -> action.run());
        b.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER,0),"press");
        b.getActionMap().put("press",new AbstractAction(){
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { b.doClick(); }
        });
        return b;
    }

    JButton link(String label, Runnable action) {
        var b = new JButton(label);
        b.setOpaque(false);
        b.setContentAreaFilled(false);
        b.setForeground(ACCENT);
        b.setFont(display.deriveFont(18f));
        b.putClientProperty(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        b.setBorder(BorderFactory.createEmptyBorder(4,0,4,0));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setRolloverEnabled(true);
        b.getModel().addChangeListener(e -> b.setForeground(b.getModel().isRollover() ? TEXT : ACCENT));
        b.addActionListener(e -> action.run());
        return b;
    }

    JPanel banner() {
        return new JPanel() {
            @Override protected void paintComponent(Graphics graphics) {
                var g = (Graphics2D)graphics.create();
                smooth(g);
                int w = getWidth(), h = getHeight();
                g.setColor(INK);
                g.fillRect(0,0,w,h);
                int ah = (int)Math.ceil((double)art.getHeight()*w/art.getWidth());
                int y = Math.min(0, (int)(h * 0.50 - ah * 0.58));
                g.drawImage(art,0,y,w,ah,null);
                int bottom = Math.min(h,y+ah);
                g.setPaint(new GradientPaint(0,Math.max(0,bottom-50),new Color(22,24,15,0),0,bottom,INK));
                g.fillRect(0,Math.max(0,bottom-50),w,50);
                g.dispose();
            }
        };
    }

    /** Text for a dialog. The size is set first, because wrapped text measures its height from its width. */
    static JTextArea message(String text) {
        var area = new JTextArea(text);
        area.setWrapStyleWord(true);
        area.setLineWrap(true);
        area.setEditable(false);
        area.setOpaque(false);
        area.setSize(500, Short.MAX_VALUE);
        area.setPreferredSize(new Dimension(500, area.getPreferredSize().height));
        return area;
    }

    static JPanel panel(LayoutManager layout) {
        JPanel p = new JPanel(layout);
        p.setBackground(INK);
        return p;
    }
}
