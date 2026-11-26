package securechat.client;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.IOException;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JCheckBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import securechat.client.ClientMain.RoundedButton;
import securechat.client.ClientMain.RoundedPanel;
import securechat.common.FileUtil;
import securechat.common.Message;

/**
 * Login and Registration window for SecureChat.
 * Connects to the server on a background thread so the UI never freezes.
 */
public class LoginFrame extends JFrame implements ClientConnection.MessageListener {

    private final JTextField hostField;
    private final JTextField portField;
    private final JTextField usernameField;
    private final JPasswordField passwordField;
    private final JCheckBox showPasswordBox;
    private final RoundedButton loginButton;
    private final RoundedButton registerButton;
    private final JLabel statusLabel;

    private ClientConnection pendingConnection;
    private volatile boolean authCompleted = false;

    public LoginFrame() {
        super("SecureChat - Sign In");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(480, 620);
        setMinimumSize(new Dimension(450, 590));
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(ClientMain.BG_APP);
        root.setBorder(new EmptyBorder(24, 28, 24, 28));

        RoundedPanel card = new RoundedPanel(20, ClientMain.BG_CARD, ClientMain.BORDER_LIGHT);
        card.setLayout(new BorderLayout(0, 18));
        card.setBorder(new EmptyBorder(26, 28, 24, 28));

        // Top branding + security pill
        JPanel topPanel = new JPanel();
        topPanel.setLayout(new BoxLayout(topPanel, BoxLayout.Y_AXIS));
        topPanel.setOpaque(false);

        JLabel titleLabel = new JLabel("SecureChat", SwingConstants.CENTER);
        titleLabel.setAlignmentX(CENTER_ALIGNMENT);
        titleLabel.setFont(new Font("SansSerif", Font.BOLD, 25));
        titleLabel.setForeground(ClientMain.TEXT_PRIMARY);

        JLabel subtitleLabel = new JLabel("Encrypted Multi-User Messenger", SwingConstants.CENTER);
        subtitleLabel.setAlignmentX(CENTER_ALIGNMENT);
        subtitleLabel.setFont(new Font("SansSerif", Font.PLAIN, 13));
        subtitleLabel.setForeground(ClientMain.TEXT_MUTED);

        JPanel badgeWrapper = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        badgeWrapper.setOpaque(false);
        JLabel securePill = new JLabel("Secure (AES-128 + SHA-256)",
                ClientMain.createLockIcon(ClientMain.SUCCESS_FG, 13),
                SwingConstants.LEFT);
        securePill.setIconTextGap(6);
        securePill.setOpaque(true);
        securePill.setBackground(ClientMain.SUCCESS_BG);
        securePill.setForeground(ClientMain.SUCCESS_FG);
        securePill.setFont(new Font("SansSerif", Font.BOLD, 11));
        securePill.setBorder(new EmptyBorder(5, 12, 5, 12));
        badgeWrapper.add(securePill);

        topPanel.add(titleLabel);
        topPanel.add(Box.createVerticalStrut(4));
        topPanel.add(subtitleLabel);
        topPanel.add(Box.createVerticalStrut(10));
        topPanel.add(badgeWrapper);
        card.add(topPanel, BorderLayout.NORTH);

        // Form fields with generous spacing between lines
        JPanel formPanel = new JPanel(new GridBagLayout());
        formPanel.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        gbc.gridx = 0;

        // Server Host & Port row
        JPanel serverRow = new JPanel(new GridBagLayout());
        serverRow.setOpaque(false);
        GridBagConstraints sg = new GridBagConstraints();
        sg.fill = GridBagConstraints.HORIZONTAL;
        sg.gridy = 0;

        hostField = createStyledTextField("localhost");
        portField = createStyledTextField("5555");
        portField.setPreferredSize(new Dimension(90, 38));

        sg.gridx = 0;
        sg.weightx = 0.72;
        sg.insets = new Insets(0, 0, 0, 10);
        serverRow.add(labeledField("Server IP / Host", hostField), sg);

        sg.gridx = 1;
        sg.weightx = 0.28;
        sg.insets = new Insets(0, 0, 0, 0);
        serverRow.add(labeledField("Port", portField), sg);

        gbc.gridy = 0;
        gbc.insets = new Insets(0, 0, 14, 0);
        formPanel.add(serverRow, gbc);

        usernameField = createStyledTextField("");
        gbc.gridy = 1;
        gbc.insets = new Insets(0, 0, 14, 0);
        formPanel.add(labeledField("Username (2-20 chars: A-Z, 0-9, _, -)", usernameField), gbc);

        passwordField = new JPasswordField();
        styleInputField(passwordField);
        gbc.gridy = 2;
        gbc.insets = new Insets(0, 0, 8, 0);
        formPanel.add(labeledField("Password (min 4 chars)", passwordField), gbc);

        showPasswordBox = new JCheckBox("Show password");
        showPasswordBox.setOpaque(false);
        showPasswordBox.setFont(new Font("SansSerif", Font.PLAIN, 12));
        showPasswordBox.setForeground(ClientMain.TEXT_MUTED);
        char defaultEcho = passwordField.getEchoChar();
        showPasswordBox.addActionListener(e ->
                passwordField.setEchoChar(showPasswordBox.isSelected() ? (char) 0 : defaultEcho));
        gbc.gridy = 3;
        gbc.insets = new Insets(0, 0, 6, 0);
        formPanel.add(showPasswordBox, gbc);

        card.add(formPanel, BorderLayout.CENTER);

        // Action buttons + status label
        JPanel bottomPanel = new JPanel(new BorderLayout(0, 12));
        bottomPanel.setOpaque(false);

        JPanel buttonStack = new JPanel(new GridBagLayout());
        buttonStack.setOpaque(false);
        GridBagConstraints bg = new GridBagConstraints();
        bg.fill = GridBagConstraints.HORIZONTAL;
        bg.weightx = 1.0;
        bg.gridx = 0;

        loginButton = new RoundedButton("Login", ClientMain.PRIMARY, ClientMain.PRIMARY_HOVER, 12);
        loginButton.setPreferredSize(new Dimension(0, 42));
        registerButton = new RoundedButton("Register New Account",
                new Color(51, 65, 85), new Color(30, 41, 59), 12);
        registerButton.setPreferredSize(new Dimension(0, 42));

        bg.gridy = 0;
        bg.insets = new Insets(0, 0, 10, 0);
        buttonStack.add(loginButton, bg);

        bg.gridy = 1;
        bg.insets = new Insets(0, 0, 0, 0);
        buttonStack.add(registerButton, bg);

        statusLabel = new JLabel("Enter credentials to connect.", SwingConstants.CENTER);
        statusLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));
        statusLabel.setForeground(ClientMain.TEXT_MUTED);
        statusLabel.setPreferredSize(new Dimension(0, 36));

        bottomPanel.add(buttonStack, BorderLayout.CENTER);
        bottomPanel.add(statusLabel, BorderLayout.SOUTH);
        card.add(bottomPanel, BorderLayout.SOUTH);

        root.add(card, BorderLayout.CENTER);
        setContentPane(root);

        // Actions
        loginButton.addActionListener(e -> attemptAuth(Message.Type.LOGIN));
        registerButton.addActionListener(e -> attemptAuth(Message.Type.REGISTER));
        passwordField.addActionListener(e -> attemptAuth(Message.Type.LOGIN));
    }

    private static JTextField createStyledTextField(String initialText) {
        JTextField field = new JTextField(initialText);
        styleInputField(field);
        return field;
    }

    private static void styleInputField(JTextField field) {
        field.setFont(new Font("SansSerif", Font.PLAIN, 14));
        field.setPreferredSize(new Dimension(0, 38));
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ClientMain.BORDER_LIGHT, 1, true),
                new EmptyBorder(6, 10, 6, 10)));
    }

    private JPanel labeledField(String labelText, JTextField field) {
        JPanel panel = new JPanel(new BorderLayout(0, 6));
        panel.setOpaque(false);
        JLabel label = new JLabel(labelText);
        label.setFont(new Font("SansSerif", Font.BOLD, 12));
        label.setForeground(ClientMain.TEXT_PRIMARY);
        panel.add(label, BorderLayout.NORTH);
        panel.add(field, BorderLayout.CENTER);
        return panel;
    }

    private void attemptAuth(Message.Type authType) {
        String host = hostField.getText().trim();
        String portStr = portField.getText().trim();
        String username = usernameField.getText().trim();
        String password = new String(passwordField.getPassword());

        if (host.isEmpty()) {
            showStatus("Please enter a server IP or hostname.", true);
            return;
        }

        int port;
        try {
            port = Integer.parseInt(portStr);
            if (port < 1024 || port > 65535) {
                showStatus("Port must be between 1024 and 65535.", true);
                return;
            }
        } catch (NumberFormatException ex) {
            showStatus("Invalid port number.", true);
            return;
        }

        if (!FileUtil.isValidUsername(username)) {
            showStatus("Username must be 2-20 chars (letters, digits, _ or -).", true);
            return;
        }
        if (password.length() < 4) {
            showStatus("Password must be at least 4 characters.", true);
            return;
        }

        setBusy(true, "Connecting to " + host + ":" + port + "...");
        closePendingConnection();
        authCompleted = false;

        Thread connectThread = new Thread(() -> {
            try {
                ClientConnection conn = new ClientConnection(host, port, this);
                pendingConnection = conn;
                boolean sent = conn.sendMessage(new Message(authType, username, "SERVER", password));
                if (!sent) {
                    SwingUtilities.invokeLater(() -> {
                        setBusy(false, null);
                        showStatus("Failed to send encrypted credentials.", true);
                    });
                }
            } catch (IOException ex) {
                SwingUtilities.invokeLater(() -> {
                    setBusy(false, null);
                    showStatus("Server offline or unreachable (" + host + ":" + port + ").", true);
                });
            }
        }, "SecureChat-AuthConnect");
        connectThread.setDaemon(true);
        connectThread.start();
    }

    private void closePendingConnection() {
        if (pendingConnection != null) {
            pendingConnection.setListener(null);
            pendingConnection.disconnect();
            pendingConnection = null;
        }
    }

    private void setBusy(boolean busy, String message) {
        loginButton.setEnabled(!busy);
        registerButton.setEnabled(!busy);
        hostField.setEnabled(!busy);
        portField.setEnabled(!busy);
        usernameField.setEnabled(!busy);
        passwordField.setEnabled(!busy);
        if (message != null) {
            showStatus(message, false);
        }
    }

    private void showStatus(String msg, boolean isError) {
        statusLabel.setText("<html><center>" + escapeHtml(msg) + "</center></html>");
        statusLabel.setForeground(isError ? ClientMain.DANGER : ClientMain.TEXT_MUTED);
    }

    private static String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    @Override
    public void onMessageReceived(Message message) {
        if (authCompleted) {
            return;
        }
        if (message.getType() == Message.Type.AUTH_SUCCESS) {
            authCompleted = true;
            String authenticatedUser = message.getRecipient();
            ClientConnection activeConn = pendingConnection;
            pendingConnection = null;

            ChatFrame chatFrame = new ChatFrame(authenticatedUser, activeConn);
            activeConn.setListener(chatFrame);
            chatFrame.setVisible(true);
            // Explicitly sync online users now that ChatFrame is active and listening
            activeConn.sendMessage(new Message(Message.Type.REQUEST_USER_LIST, authenticatedUser, "SERVER", ""));
            dispose();
        } else if (message.getType() == Message.Type.AUTH_FAIL || message.getType() == Message.Type.ERROR) {
            setBusy(false, null);
            showStatus(message.getContent(), true);
            closePendingConnection();
        }
    }

    @Override
    public void onDisconnected(String reason) {
        if (!authCompleted) {
            setBusy(false, null);
            showStatus("Disconnected: " + reason, true);
            pendingConnection = null;
        }
    }
}
