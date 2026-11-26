package securechat.client;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;

/**
 * Entry point for the SecureChat Client application and shared modern Swing theme helpers.
 */
public class ClientMain {

    // Modern FlatLaf-inspired color palette
    public static final Color BG_APP = new Color(241, 245, 249);
    public static final Color BG_DARK = new Color(15, 23, 42);
    public static final Color BG_CARD = Color.WHITE;
    public static final Color BORDER_LIGHT = new Color(203, 213, 225);
    public static final Color TEXT_PRIMARY = new Color(30, 41, 59);
    public static final Color TEXT_MUTED = new Color(100, 116, 139);
    public static final Color PRIMARY = new Color(79, 70, 229);
    public static final Color PRIMARY_HOVER = new Color(67, 56, 202);
    public static final Color PRIVATE_ACCENT = new Color(124, 58, 237);
    public static final Color SUCCESS_BG = new Color(220, 252, 231);
    public static final Color SUCCESS_FG = new Color(21, 128, 61);
    public static final Color DANGER = new Color(220, 38, 38);

    public static void main(String[] args) {
        applyModernLookAndFeel();
        SwingUtilities.invokeLater(() -> {
            LoginFrame loginFrame = new LoginFrame();
            loginFrame.setVisible(true);
        });
    }

    /**
     * Creates a crisp vector padlock icon that renders cleanly on every JDK without font fallback issues.
     */
    public static Icon createLockIcon(final Color color, final int size) {
        return new Icon() {
            @Override
            public void paintIcon(Component c, Graphics g, int x, int y) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(color);

                int bodyW = Math.max(8, (int) Math.round(size * 0.72));
                int bodyH = Math.max(6, (int) Math.round(size * 0.52));
                int bodyX = x + (size - bodyW) / 2;
                int bodyY = y + size - bodyH - 1;

                // Shackle arc
                int shackleW = Math.max(4, (int) Math.round(bodyW * 0.62));
                int shackleH = Math.max(4, (int) Math.round(size * 0.45));
                int shackleX = x + (size - shackleW) / 2;
                int shackleY = bodyY - shackleH / 2 - 1;
                g2.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g2.drawArc(shackleX, shackleY, shackleW, shackleH, 0, 180);

                // Lock body
                g2.fillRoundRect(bodyX, bodyY, bodyW, bodyH, 3, 3);
                g2.dispose();
            }

            @Override
            public int getIconWidth() {
                return size;
            }

            @Override
            public int getIconHeight() {
                return size;
            }
        };
    }

    /**
     * Applies Nimbus Look & Feel with clean default spacing/fonts.
     */
    public static void applyModernLookAndFeel() {
        try {
            for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    UIManager.setLookAndFeel(info.getClassName());
                    break;
                }
            }
            UIManager.put("control", BG_APP);
            UIManager.put("nimbusBase", PRIMARY);
            UIManager.put("nimbusFocus", PRIMARY);
        } catch (Exception ignored) {
            // Fall back to default Swing LookAndFeel
        }
    }

    /**
     * Rounded card container using Java2D anti-aliasing.
     */
    public static class RoundedPanel extends JPanel {
        private final int radius;
        private final Color fillColor;
        private final Color strokeColor;

        public RoundedPanel(int radius, Color fillColor, Color strokeColor) {
            this.radius = radius;
            this.fillColor = fillColor;
            this.strokeColor = strokeColor;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(fillColor);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            if (strokeColor != null) {
                g2.setColor(strokeColor);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /**
     * Rounded modern button with subtle hover feedback.
     */
    public static class RoundedButton extends JButton {
        private final Color baseColor;
        private final Color hoverColor;
        private final int radius;

        public RoundedButton(String text, Color baseColor, Color hoverColor, int radius) {
            super(text);
            this.baseColor = baseColor;
            this.hoverColor = hoverColor;
            this.radius = radius;
            setContentAreaFilled(false);
            setFocusPainted(false);
            setBorderPainted(false);
            setForeground(Color.WHITE);
            setFont(new Font("SansSerif", Font.BOLD, 13));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(new EmptyBorder(9, 18, 9, 18));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color bg = !isEnabled() ? new Color(148, 163, 184)
                    : (getModel().isRollover() ? hoverColor : baseColor);
            g2.setColor(bg);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), radius, radius);
            g2.dispose();
            super.paintComponent(g);
        }
    }
}
