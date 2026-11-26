package securechatv2;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import securechat.client.ClientMain;
import securechat.client.ClientMain.RoundedButton;
import securechat.client.ClientMain.RoundedPanel;
import securechat.client.LoginFrame;
import securechat.server.ServerGUI;

/**
 * Default NetBeans launcher for SecureChatV2.
 * Allows launching either the Server Console or a Client window with one click,
 * or via command-line arguments: --server or --client.
 */
public class Main {

    public static void main(String[] args) {
        ClientMain.applyModernLookAndFeel();

        if (args != null && args.length > 0) {
            if ("--server".equalsIgnoreCase(args[0])) {
                SwingUtilities.invokeLater(() -> new ServerGUI().setVisible(true));
                return;
            }
            if ("--client".equalsIgnoreCase(args[0])) {
                SwingUtilities.invokeLater(() -> new LoginFrame().setVisible(true));
                return;
            }
        }

        SwingUtilities.invokeLater(Main::showLauncher);
    }

    private static void showLauncher() {
        JFrame launcher = new JFrame("SecureChatV2 Launcher");
        launcher.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        launcher.setSize(400, 260);
        launcher.setResizable(false);
        launcher.setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(ClientMain.BG_APP);
        root.setBorder(new EmptyBorder(20, 24, 20, 24));

        RoundedPanel card = new RoundedPanel(18, ClientMain.BG_CARD, ClientMain.BORDER_LIGHT);
        card.setLayout(new BorderLayout(0, 14));
        card.setBorder(new EmptyBorder(20, 22, 20, 22));

        JPanel header = new JPanel(new BorderLayout(0, 4));
        header.setOpaque(false);

        JLabel title = new JLabel("SecureChatV2", SwingConstants.CENTER);
        title.setFont(new Font("SansSerif", Font.BOLD, 22));
        title.setForeground(ClientMain.TEXT_PRIMARY);

        JLabel subtitle = new JLabel("AES-128 Encrypted Messenger",
                ClientMain.createLockIcon(ClientMain.SUCCESS_FG, 13),
                SwingConstants.CENTER);
        subtitle.setIconTextGap(6);
        subtitle.setFont(new Font("SansSerif", Font.PLAIN, 12));
        subtitle.setForeground(ClientMain.TEXT_MUTED);

        header.add(title, BorderLayout.NORTH);
        header.add(subtitle, BorderLayout.SOUTH);
        card.add(header, BorderLayout.NORTH);

        JPanel buttons = new JPanel(new GridLayout(2, 1, 0, 10));
        buttons.setOpaque(false);

        RoundedButton serverBtn = new RoundedButton("Launch Server Console",
                new Color(22, 163, 74), new Color(21, 128, 61), 12);
        serverBtn.setPreferredSize(new Dimension(0, 42));
        serverBtn.addActionListener(e -> {
            new ServerGUI().setVisible(true);
            launcher.dispose();
        });

        RoundedButton clientBtn = new RoundedButton("Launch Chat Client",
                ClientMain.PRIMARY, ClientMain.PRIMARY_HOVER, 12);
        clientBtn.setPreferredSize(new Dimension(0, 42));
        clientBtn.addActionListener(e -> {
            new LoginFrame().setVisible(true);
            launcher.dispose();
        });

        buttons.add(serverBtn);
        buttons.add(clientBtn);
        card.add(buttons, BorderLayout.CENTER);

        root.add(card, BorderLayout.CENTER);
        launcher.setContentPane(root);
        launcher.setVisible(true);
    }
}
