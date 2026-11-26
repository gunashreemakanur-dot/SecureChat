package securechat.server;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.border.EmptyBorder;

/**
 * Modern Swing dashboard for controlling and monitoring the SecureChat TCP server.
 */
public class ServerGUI extends JFrame {

    private static final Color BG_APP = new Color(241, 245, 249);
    private static final Color HEADER_DARK = new Color(15, 23, 42);
    private static final Color CARD_BG = Color.WHITE;
    private static final Color BORDER_MUTED = new Color(203, 213, 225);
    private static final Color TEXT_PRIMARY = new Color(30, 41, 59);
    private static final Color TEXT_MUTED = new Color(100, 116, 139);
    private static final Color ACCENT_GREEN = new Color(22, 163, 74);
    private static final Color ACCENT_RED = new Color(220, 38, 38);

    private final ServerMain server;
    private final JTextField portField;
    private final JButton startButton;
    private final JButton stopButton;
    private final JButton clearButton;
    private final JLabel statusBadge;
    private final JLabel clientsHeaderLabel;
    private final DefaultListModel<String> clientsModel;
    private final JTextArea logArea;

    public ServerGUI() {
        super("SecureChat Server Console");
        this.server = new ServerMain(this);

        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setSize(860, 580);
        setMinimumSize(new Dimension(720, 460));
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBackground(BG_APP);
        root.setBorder(new EmptyBorder(0, 0, 12, 0));

        // Top header bar
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(HEADER_DARK);
        header.setBorder(new EmptyBorder(14, 20, 14, 20));

        JPanel titleGroup = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        titleGroup.setOpaque(false);
        JLabel titleLabel = new JLabel("SecureChat Server");
        titleLabel.setFont(new Font("SansSerif", Font.BOLD, 18));
        titleLabel.setForeground(Color.WHITE);

        JLabel secureBadge = new JLabel("Secure (AES-128 Encrypted)",
                securechat.client.ClientMain.createLockIcon(new Color(134, 239, 172), 14),
                javax.swing.SwingConstants.LEFT);
        secureBadge.setIconTextGap(6);
        secureBadge.setOpaque(true);
        secureBadge.setBackground(new Color(20, 83, 45));
        secureBadge.setForeground(new Color(134, 239, 172));
        secureBadge.setFont(new Font("SansSerif", Font.BOLD, 11));
        secureBadge.setBorder(new EmptyBorder(4, 10, 4, 10));

        titleGroup.add(titleLabel);
        titleGroup.add(secureBadge);

        statusBadge = new JLabel(" \u25CF OFFLINE ");
        statusBadge.setOpaque(true);
        statusBadge.setBackground(new Color(71, 85, 105));
        statusBadge.setForeground(Color.WHITE);
        statusBadge.setFont(new Font("SansSerif", Font.BOLD, 12));
        statusBadge.setBorder(new EmptyBorder(5, 10, 5, 10));

        header.add(titleGroup, BorderLayout.WEST);
        header.add(statusBadge, BorderLayout.EAST);
        root.add(header, BorderLayout.NORTH);

        // Center body
        JPanel body = new JPanel(new BorderLayout(12, 12));
        body.setOpaque(false);
        body.setBorder(new EmptyBorder(0, 14, 0, 14));

        // Controls card
        RoundedPanel controlCard = new RoundedPanel(14, CARD_BG, BORDER_MUTED);
        controlCard.setLayout(new BorderLayout(10, 8));
        controlCard.setBorder(new EmptyBorder(10, 14, 10, 14));

        JPanel leftControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 2));
        leftControls.setOpaque(false);

        JLabel portLabel = new JLabel("Port:");
        portLabel.setFont(new Font("SansSerif", Font.BOLD, 13));
        portLabel.setForeground(TEXT_PRIMARY);

        portField = new JTextField(String.valueOf(ServerMain.DEFAULT_PORT), 7);
        portField.setFont(new Font("SansSerif", Font.PLAIN, 13));

        startButton = createStyledButton("Start Server", ACCENT_GREEN);
        stopButton = createStyledButton("Stop Server", ACCENT_RED);
        stopButton.setEnabled(false);
        clearButton = createStyledButton("Clear Log", new Color(100, 116, 139));

        leftControls.add(portLabel);
        leftControls.add(portField);
        leftControls.add(startButton);
        leftControls.add(stopButton);
        leftControls.add(clearButton);

        JLabel ipLabel = new JLabel("LAN IP: " + resolveLocalIp());
        ipLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));
        ipLabel.setForeground(TEXT_MUTED);

        controlCard.add(leftControls, BorderLayout.WEST);
        controlCard.add(ipLabel, BorderLayout.EAST);
        body.add(controlCard, BorderLayout.NORTH);

        // Connected Clients panel (left) + Live Log panel (right)
        RoundedPanel clientsCard = new RoundedPanel(14, CARD_BG, BORDER_MUTED);
        clientsCard.setLayout(new BorderLayout(6, 6));
        clientsCard.setBorder(new EmptyBorder(12, 12, 12, 12));
        clientsCard.setPreferredSize(new Dimension(220, 0));

        clientsHeaderLabel = new JLabel("Connected Clients (0)");
        clientsHeaderLabel.setFont(new Font("SansSerif", Font.BOLD, 13));
        clientsHeaderLabel.setForeground(TEXT_PRIMARY);
        clientsCard.add(clientsHeaderLabel, BorderLayout.NORTH);

        clientsModel = new DefaultListModel<>();
        JList<String> clientsList = new JList<>(clientsModel);
        clientsList.setFont(new Font("SansSerif", Font.PLAIN, 13));
        clientsList.setForeground(TEXT_PRIMARY);
        clientsList.setBackground(new Color(248, 250, 252));
        clientsList.setBorder(new EmptyBorder(6, 6, 6, 6));
        JScrollPane clientsScroll = new JScrollPane(clientsList);
        clientsScroll.setBorder(BorderFactory.createLineBorder(BORDER_MUTED));
        clientsCard.add(clientsScroll, BorderLayout.CENTER);

        RoundedPanel logCard = new RoundedPanel(14, CARD_BG, BORDER_MUTED);
        logCard.setLayout(new BorderLayout(6, 6));
        logCard.setBorder(new EmptyBorder(12, 12, 12, 12));

        JLabel logHeader = new JLabel("Live Server Activity Log");
        logHeader.setFont(new Font("SansSerif", Font.BOLD, 13));
        logHeader.setForeground(TEXT_PRIMARY);
        logCard.add(logHeader, BorderLayout.NORTH);

        logArea = new JTextArea();
        logArea.setEditable(false);
        logArea.setLineWrap(true);
        logArea.setWrapStyleWord(true);
        logArea.setFont(new Font("Monospaced", Font.PLAIN, 12));
        logArea.setBackground(new Color(15, 23, 42));
        logArea.setForeground(new Color(226, 232, 240));
        logArea.setBorder(new EmptyBorder(8, 10, 8, 10));

        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setBorder(BorderFactory.createLineBorder(BORDER_MUTED));
        logCard.add(logScroll, BorderLayout.CENTER);

        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, clientsCard, logCard);
        splitPane.setDividerLocation(230);
        splitPane.setResizeWeight(0.25);
        splitPane.setBorder(null);
        splitPane.setOpaque(false);
        body.add(splitPane, BorderLayout.CENTER);

        root.add(body, BorderLayout.CENTER);
        setContentPane(root);

        // Button actions
        startButton.addActionListener(e -> handleStartClick());
        stopButton.addActionListener(e -> server.stopServer());
        clearButton.addActionListener(e -> logArea.setText(""));

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                server.stopServer();
                dispose();
                System.exit(0);
            }
        });

        appendLog("Ready. Click 'Start Server' to begin listening for encrypted clients.");
    }

    private void handleStartClick() {
        String text = portField.getText().trim();
        int port;
        try {
            port = Integer.parseInt(text);
            if (port < 1024 || port > 65535) {
                showError("Please enter a valid port number between 1024 and 65535.");
                return;
            }
        } catch (NumberFormatException ex) {
            showError("Invalid port number: '" + text + "'");
            return;
        }
        server.startServer(port);
    }

    public void setServerRunningState(boolean running, int port) {
        startButton.setEnabled(!running);
        portField.setEnabled(!running);
        stopButton.setEnabled(running);
        if (running) {
            statusBadge.setText(" \u25CF ONLINE (:" + port + ") ");
            statusBadge.setBackground(ACCENT_GREEN);
        } else {
            statusBadge.setText(" \u25CF OFFLINE ");
            statusBadge.setBackground(new Color(71, 85, 105));
        }
    }

    public void updateOnlineClients(List<String> usernames) {
        clientsModel.clear();
        for (String name : usernames) {
            clientsModel.addElement("\u25CF " + name);
        }
        clientsHeaderLabel.setText("Connected Clients (" + usernames.size() + ")");
    }

    public void appendLog(String line) {
        logArea.append(line + "\n");
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }

    public void showError(String message) {
        JOptionPane.showMessageDialog(this, message, "Server Error", JOptionPane.ERROR_MESSAGE);
    }

    private static String resolveLocalIp() {
        try {
            return InetAddress.getLocalHost().getHostAddress();
        } catch (UnknownHostException e) {
            return "127.0.0.1";
        }
    }

    private static JButton createStyledButton(String text, Color bg) {
        JButton btn = new JButton(text);
        btn.setFont(new Font("SansSerif", Font.BOLD, 12));
        btn.setForeground(Color.WHITE);
        btn.setBackground(bg);
        btn.setFocusPainted(false);
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        btn.setBorder(new EmptyBorder(7, 14, 7, 14));
        return btn;
    }

    /**
     * Lightweight rounded card panel for a modern FlatLaf-style appearance.
     */
    private static class RoundedPanel extends JPanel {
        private final int radius;
        private final Color fillColor;
        private final Color strokeColor;

        RoundedPanel(int radius, Color fillColor, Color strokeColor) {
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
            g2.setColor(strokeColor);
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            g2.dispose();
            super.paintComponent(g);
        }
    }
}
