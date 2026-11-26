package securechat.client;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JEditorPane;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import securechat.client.ClientMain.RoundedButton;
import securechat.client.ClientMain.RoundedPanel;
import securechat.common.FileUtil;
import securechat.common.Message;

/**
 * Main SecureChat messenger window built strictly with standard Java Swing components:
 * - Left sidebar: live online users list (click any user for 1-to-1 private chat).
 * - Center pane: rounded chat bubbles (own messages on the right, others on the left) + timestamps.
 * - Top bar: user info, "Secure" AES-128 indicator, and Logout button.
 * - Bottom bar: mode badge, message input field (Enter to send, supports /w username msg), and Send button.
 */
public class ChatFrame extends JFrame implements ClientConnection.MessageListener {

    private static final String GROUP_CHAT_LABEL = "# Group Chat (All)";

    private final String currentUsername;
    private final ClientConnection connection;

    private final JLabel onlineHeaderLabel;
    private final DefaultListModel<String> usersListModel;
    private final JList<String> usersList;
    private final JLabel roomBannerLabel;
    private final JButton backToGroupButton;
    private final JLabel modeBadgeLabel;
    private final ScrollableMessagePanel messagesContainer;
    private final JScrollPane chatScrollPane;
    private final JTextField inputField;
    private final RoundedButton sendButton;

    private String selectedPrivateTarget = null;
    private boolean updatingUsersList = false;
    private boolean loggingOut = false;

    public ChatFrame(String username, ClientConnection connection) {
        super("SecureChat - " + username);
        this.currentUsername = username;
        this.connection = connection;

        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setSize(980, 660);
        setMinimumSize(new Dimension(760, 520));
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(0, 0));
        root.setBackground(ClientMain.BG_APP);

        // 1. Top Header Bar
        JPanel headerBar = new JPanel(new BorderLayout());
        headerBar.setBackground(ClientMain.BG_DARK);
        headerBar.setBorder(new EmptyBorder(12, 18, 12, 18));

        JPanel leftHeader = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        leftHeader.setOpaque(false);

        JLabel brandLabel = new JLabel("SecureChat");
        brandLabel.setFont(new Font("SansSerif", Font.BOLD, 18));
        brandLabel.setForeground(Color.WHITE);

        JLabel userPill = new JLabel("@" + username);
        userPill.setFont(new Font("SansSerif", Font.BOLD, 13));
        userPill.setForeground(new Color(199, 210, 254));

        JLabel secureIndicator = new JLabel("Secure",
                ClientMain.createLockIcon(new Color(134, 239, 172), 14),
                SwingConstants.LEFT);
        secureIndicator.setIconTextGap(6);
        secureIndicator.setOpaque(true);
        secureIndicator.setBackground(new Color(20, 83, 45));
        secureIndicator.setForeground(new Color(134, 239, 172));
        secureIndicator.setFont(new Font("SansSerif", Font.BOLD, 12));
        secureIndicator.setBorder(new EmptyBorder(4, 10, 4, 10));
        secureIndicator.setToolTipText("All client-server traffic is encrypted with AES-128 (CBC + random IV)");

        leftHeader.add(brandLabel);
        leftHeader.add(userPill);
        leftHeader.add(secureIndicator);

        RoundedButton logoutBtn = new RoundedButton("Logout",
                new Color(71, 85, 105), new Color(220, 38, 38), 10);
        logoutBtn.setBorder(new EmptyBorder(6, 14, 6, 14));
        logoutBtn.addActionListener(e -> performLogout());

        headerBar.add(leftHeader, BorderLayout.WEST);
        headerBar.add(logoutBtn, BorderLayout.EAST);
        root.add(headerBar, BorderLayout.NORTH);

        // 2. Main Split Content (Sidebar + Chat Area)
        JPanel mainBody = new JPanel(new BorderLayout(12, 12));
        mainBody.setOpaque(false);
        mainBody.setBorder(new EmptyBorder(12, 14, 14, 14));

        // Left Sidebar: Online Users
        RoundedPanel sidebarCard = new RoundedPanel(16, ClientMain.BG_CARD, ClientMain.BORDER_LIGHT);
        sidebarCard.setLayout(new BorderLayout(0, 8));
        sidebarCard.setPreferredSize(new Dimension(235, 0));
        sidebarCard.setBorder(new EmptyBorder(14, 12, 12, 12));

        onlineHeaderLabel = new JLabel("Online Users (0)");
        onlineHeaderLabel.setFont(new Font("SansSerif", Font.BOLD, 14));
        onlineHeaderLabel.setForeground(ClientMain.TEXT_PRIMARY);
        sidebarCard.add(onlineHeaderLabel, BorderLayout.NORTH);

        usersListModel = new DefaultListModel<>();
        usersListModel.addElement(GROUP_CHAT_LABEL);

        usersList = new JList<>(usersListModel);
        usersList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        usersList.setSelectedIndex(0);
        usersList.setFixedCellHeight(34);
        usersList.setBackground(ClientMain.BG_CARD);
        usersList.setCellRenderer(new OnlineUserCellRenderer());
        usersList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && !updatingUsersList) {
                handleUserSelection();
            }
        });

        JScrollPane usersScroll = new JScrollPane(usersList);
        usersScroll.setBorder(BorderFactory.createEmptyBorder());
        sidebarCard.add(usersScroll, BorderLayout.CENTER);

        JLabel tipLabel = new JLabel("<html><div style='width:185px;'>Click a user to PM, or type<br><b>/w username message</b></div></html>");
        tipLabel.setFont(new Font("SansSerif", Font.PLAIN, 11));
        tipLabel.setForeground(ClientMain.TEXT_MUTED);
        tipLabel.setBorder(new EmptyBorder(6, 4, 4, 4));
        sidebarCard.add(tipLabel, BorderLayout.SOUTH);

        mainBody.add(sidebarCard, BorderLayout.WEST);

        // Right/Center: Chat Panel
        RoundedPanel chatCard = new RoundedPanel(16, ClientMain.BG_CARD, ClientMain.BORDER_LIGHT);
        chatCard.setLayout(new BorderLayout(0, 0));
        chatCard.setBorder(new EmptyBorder(10, 12, 12, 12));

        // Room banner
        JPanel roomBanner = new JPanel(new BorderLayout(8, 0));
        roomBanner.setOpaque(false);
        roomBanner.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(226, 232, 240)),
                new EmptyBorder(4, 6, 10, 6)));

        roomBannerLabel = new JLabel("# Group Chat - Visible to all online users");
        roomBannerLabel.setFont(new Font("SansSerif", Font.BOLD, 13));
        roomBannerLabel.setForeground(ClientMain.TEXT_PRIMARY);

        backToGroupButton = new JButton("Return to Group");
        backToGroupButton.setFont(new Font("SansSerif", Font.BOLD, 11));
        backToGroupButton.setVisible(false);
        backToGroupButton.setFocusPainted(false);
        backToGroupButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        backToGroupButton.addActionListener(e -> switchToGroupChat());

        roomBanner.add(roomBannerLabel, BorderLayout.WEST);
        roomBanner.add(backToGroupButton, BorderLayout.EAST);
        chatCard.add(roomBanner, BorderLayout.NORTH);

        // Scrollable Messages Container
        messagesContainer = new ScrollableMessagePanel();
        messagesContainer.setLayout(new BoxLayout(messagesContainer, BoxLayout.Y_AXIS));
        messagesContainer.setBackground(new Color(248, 250, 252));
        messagesContainer.setBorder(new EmptyBorder(12, 12, 12, 12));

        chatScrollPane = new JScrollPane(messagesContainer);
        chatScrollPane.setBorder(BorderFactory.createEmptyBorder());
        chatScrollPane.getVerticalScrollBar().setUnitIncrement(16);
        chatCard.add(chatScrollPane, BorderLayout.CENTER);

        // Bottom Input Bar
        JPanel inputWrapper = new JPanel(new BorderLayout(8, 0));
        inputWrapper.setOpaque(false);
        inputWrapper.setBorder(new EmptyBorder(10, 2, 0, 2));

        modeBadgeLabel = new JLabel(" # Group ");
        modeBadgeLabel.setOpaque(true);
        modeBadgeLabel.setBackground(new Color(224, 231, 255));
        modeBadgeLabel.setForeground(ClientMain.PRIMARY);
        modeBadgeLabel.setFont(new Font("SansSerif", Font.BOLD, 12));
        modeBadgeLabel.setBorder(new EmptyBorder(8, 10, 8, 10));

        inputField = new JTextField();
        inputField.setFont(new Font("SansSerif", Font.PLAIN, 14));
        inputField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(ClientMain.BORDER_LIGHT, 1, true),
                new EmptyBorder(8, 12, 8, 12)));
        inputField.addActionListener(e -> sendCurrentInput());

        sendButton = new RoundedButton("Send", ClientMain.PRIMARY, ClientMain.PRIMARY_HOVER, 12);
        sendButton.setBorder(new EmptyBorder(9, 20, 9, 20));
        sendButton.addActionListener(e -> sendCurrentInput());

        inputWrapper.add(modeBadgeLabel, BorderLayout.WEST);
        inputWrapper.add(inputField, BorderLayout.CENTER);
        inputWrapper.add(sendButton, BorderLayout.EAST);

        chatCard.add(inputWrapper, BorderLayout.SOUTH);
        mainBody.add(chatCard, BorderLayout.CENTER);
        root.add(mainBody, BorderLayout.CENTER);

        setContentPane(root);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                performLogout();
            }
        });

        loadLocalHistory();
        addSystemNotice("Connected securely as @" + currentUsername + " (AES-128 Encrypted)", false);
        SwingUtilities.invokeLater(() -> inputField.requestFocusInWindow());
    }

    private void loadLocalHistory() {
        List<FileUtil.HistoryEntry> entries = FileUtil.loadChatHistory(currentUsername, 100);
        if (entries.isEmpty()) {
            return;
        }
        addSystemNotice("Loaded " + entries.size() + " previous messages from local history", false);
        for (FileUtil.HistoryEntry entry : entries) {
            boolean isPrivate = Message.Type.PRIVATE_CHAT.name().equals(entry.getType());
            boolean isOwn = entry.getSender().equalsIgnoreCase(currentUsername);
            String label;
            if (isPrivate) {
                label = isOwn
                        ? "Private to @" + entry.getRecipient()
                        : "Private from @" + entry.getSender();
            } else {
                label = isOwn ? "You" : entry.getSender();
            }
            addChatBubble(label, entry.getContent(), entry.getTimestamp(), isOwn, isPrivate);
        }
        addSystemNotice("Live Session", false);
    }

    private void handleUserSelection() {
        String selected = usersList.getSelectedValue();
        if (selected == null || GROUP_CHAT_LABEL.equals(selected)) {
            switchToGroupChat();
            return;
        }
        String rawUsername = selected.endsWith(" (You)")
                ? selected.substring(0, selected.length() - 6)
                : selected;
        if (rawUsername.equalsIgnoreCase(currentUsername)) {
            switchToGroupChat();
            return;
        }
        selectedPrivateTarget = rawUsername;
        roomBannerLabel.setIcon(ClientMain.createLockIcon(ClientMain.PRIVATE_ACCENT, 13));
        roomBannerLabel.setIconTextGap(6);
        roomBannerLabel.setText("Private Chat with @" + rawUsername);
        backToGroupButton.setVisible(true);
        modeBadgeLabel.setText(" PM: @" + rawUsername + " ");
        modeBadgeLabel.setBackground(new Color(237, 233, 254));
        modeBadgeLabel.setForeground(ClientMain.PRIVATE_ACCENT);
        inputField.requestFocusInWindow();
    }

    private void switchToGroupChat() {
        selectedPrivateTarget = null;
        updatingUsersList = true;
        usersList.setSelectedIndex(0);
        updatingUsersList = false;
        roomBannerLabel.setIcon(null);
        roomBannerLabel.setText("# Group Chat - Visible to all online users");
        backToGroupButton.setVisible(false);
        modeBadgeLabel.setText(" # Group ");
        modeBadgeLabel.setBackground(new Color(224, 231, 255));
        modeBadgeLabel.setForeground(ClientMain.PRIMARY);
    }

    private void sendCurrentInput() {
        String text = inputField.getText().trim();
        if (text.isEmpty()) {
            return;
        }
        if (!connection.isConnected()) {
            addSystemNotice("Cannot send: disconnected from server.", true);
            return;
        }

        // Check for /w username message command (or /msg username message)
        if (text.startsWith("/w ") || text.startsWith("/msg ")) {
            String[] parts = text.split("\\s+", 3);
            if (parts.length < 3 || parts[2].trim().isEmpty()) {
                addSystemNotice("Usage: /w <username> <message>", true);
                return;
            }
            String target = parts[1].trim();
            String body = parts[2].trim();
            if (connection.sendMessage(new Message(Message.Type.PRIVATE_CHAT, currentUsername, target, body))) {
                inputField.setText("");
            } else {
                addSystemNotice("Failed to send private message.", true);
            }
            return;
        }

        if (selectedPrivateTarget != null) {
            if (connection.sendMessage(
                    new Message(Message.Type.PRIVATE_CHAT, currentUsername, selectedPrivateTarget, text))) {
                inputField.setText("");
            } else {
                addSystemNotice("Failed to send private message.", true);
            }
        } else {
            if (connection.sendMessage(
                    new Message(Message.Type.GROUP_CHAT, currentUsername, "ALL", text))) {
                inputField.setText("");
            } else {
                addSystemNotice("Failed to send group message.", true);
            }
        }
    }

    private void performLogout() {
        loggingOut = true;
        connection.setListener(null);
        connection.disconnect();
        dispose();
        SwingUtilities.invokeLater(() -> {
            LoginFrame login = new LoginFrame();
            login.setVisible(true);
        });
    }

    @Override
    public void onMessageReceived(Message msg) {
        switch (msg.getType()) {
            case GROUP_CHAT: {
                boolean isOwn = msg.getSender().equalsIgnoreCase(currentUsername);
                String senderLabel = isOwn ? "You" : msg.getSender();
                addChatBubble(senderLabel, msg.getContent(), msg.getTimestamp(), isOwn, false);
                FileUtil.appendChatHistory(currentUsername, msg);
                break;
            }
            case PRIVATE_CHAT: {
                boolean isOwn = msg.getSender().equalsIgnoreCase(currentUsername);
                String header = isOwn
                        ? "Private to @" + msg.getRecipient()
                        : "Private from @" + msg.getSender();
                addChatBubble(header, msg.getContent(), msg.getTimestamp(), isOwn, true);
                FileUtil.appendChatHistory(currentUsername, msg);
                break;
            }
            case USER_LIST:
                refreshOnlineUsers(msg.getContent());
                break;
            case SYSTEM:
                addSystemNotice(msg.getContent() + " (" + msg.getTimestamp() + ")", false);
                break;
            case ERROR:
                addSystemNotice(msg.getContent(), true);
                break;
            default:
                break;
        }
    }

    @Override
    public void onDisconnected(String reason) {
        if (loggingOut) {
            return;
        }
        inputField.setEnabled(false);
        sendButton.setEnabled(false);
        addSystemNotice("Disconnected from server: " + reason, true);

        int choice = JOptionPane.showConfirmDialog(
                this,
                "Lost connection to server:\n" + reason + "\n\nReturn to Login screen?",
                "Connection Closed",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);
        if (choice == JOptionPane.YES_OPTION) {
            performLogout();
        }
    }

    private void refreshOnlineUsers(String csvUsernames) {
        updatingUsersList = true;
        try {
            String previousTarget = selectedPrivateTarget;
            usersListModel.clear();
            usersListModel.addElement(GROUP_CHAT_LABEL);

            int count = 0;
            int indexToSelect = 0;
            if (csvUsernames != null && !csvUsernames.trim().isEmpty()) {
                String[] users = csvUsernames.split(",");
                for (String u : users) {
                    String name = u.trim();
                    if (name.isEmpty()) {
                        continue;
                    }
                    count++;
                    if (name.equalsIgnoreCase(currentUsername)) {
                        usersListModel.addElement(name + " (You)");
                    } else {
                        usersListModel.addElement(name);
                        if (previousTarget != null && name.equalsIgnoreCase(previousTarget)) {
                            indexToSelect = usersListModel.getSize() - 1;
                        }
                    }
                }
            }

            onlineHeaderLabel.setText("Online Users (" + count + ")");
            usersList.setSelectedIndex(indexToSelect);
            if (previousTarget != null && indexToSelect == 0) {
                selectedPrivateTarget = null;
                roomBannerLabel.setIcon(null);
                roomBannerLabel.setText("# Group Chat - Visible to all online users");
                backToGroupButton.setVisible(false);
                modeBadgeLabel.setText(" # Group ");
                modeBadgeLabel.setBackground(new Color(224, 231, 255));
                modeBadgeLabel.setForeground(ClientMain.PRIMARY);
            }
        } finally {
            updatingUsersList = false;
        }
    }

    private void addChatBubble(String senderHeader, String bodyText, String timestamp,
                               boolean isOwn, boolean isPrivate) {
        JPanel row = createRowPanel(isOwn ? FlowLayout.RIGHT : FlowLayout.LEFT, 3);

        Color bubbleFill;
        Color bubbleStroke;
        Color headerColor;
        Color textColor;
        Color timeColor;

        if (isOwn) {
            bubbleFill = isPrivate ? ClientMain.PRIVATE_ACCENT : ClientMain.PRIMARY;
            bubbleStroke = bubbleFill;
            headerColor = new Color(224, 231, 255);
            textColor = Color.WHITE;
            timeColor = new Color(199, 210, 254);
        } else if (isPrivate) {
            bubbleFill = new Color(245, 243, 255);
            bubbleStroke = new Color(196, 181, 253);
            headerColor = ClientMain.PRIVATE_ACCENT;
            textColor = ClientMain.TEXT_PRIMARY;
            timeColor = ClientMain.TEXT_MUTED;
        } else {
            bubbleFill = Color.WHITE;
            bubbleStroke = ClientMain.BORDER_LIGHT;
            headerColor = ClientMain.PRIMARY;
            textColor = ClientMain.TEXT_PRIMARY;
            timeColor = ClientMain.TEXT_MUTED;
        }

        RoundedPanel bubble = new RoundedPanel(16, bubbleFill, bubbleStroke);
        bubble.setLayout(new BorderLayout(0, 4));
        bubble.setBorder(new EmptyBorder(8, 12, 8, 12));

        JPanel topRow = new JPanel(new BorderLayout(12, 0));
        topRow.setOpaque(false);
        JLabel senderLabel = new JLabel(senderHeader);
        senderLabel.setFont(new Font("SansSerif", Font.BOLD, 11));
        senderLabel.setForeground(headerColor);

        JLabel timeLabel = new JLabel(timestamp);
        timeLabel.setFont(new Font("SansSerif", Font.PLAIN, 10));
        timeLabel.setForeground(timeColor);

        topRow.add(senderLabel, BorderLayout.WEST);
        topRow.add(timeLabel, BorderLayout.EAST);

        JLabel messageLabel = createWrappedMessageLabel(bodyText, textColor);
        bubble.add(topRow, BorderLayout.NORTH);
        bubble.add(messageLabel, BorderLayout.CENTER);

        row.add(bubble);
        messagesContainer.add(row);
        refreshMessagesFeed();
    }

    /**
     * Uses a transparent JLabel with HTML wrapping so Nimbus Look & Feel never paints a white box behind text.
     */
    private JLabel createWrappedMessageLabel(String text, Color color) {
        Font msgFont = new Font("SansSerif", Font.PLAIN, 14);
        FontMetrics fm = getFontMetrics(msgFont);
        int maxPixelWidth = 310;
        int longestLine = 0;
        for (String line : text.split("\n", -1)) {
            longestLine = Math.max(longestLine, fm.stringWidth(line));
        }

        String escaped = escapeHtml(text).replace("\n", "<br>");
        String html = (longestLine > maxPixelWidth)
                ? "<html><body style='width:" + maxPixelWidth + "px'>" + escaped + "</body></html>"
                : "<html>" + escaped + "</html>";

        JLabel label = new JLabel(html);
        label.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
        label.setFont(msgFont);
        label.setForeground(color);
        label.setOpaque(false);
        return label;
    }

    private void addSystemNotice(String text, boolean isError) {
        JPanel row = createRowPanel(FlowLayout.CENTER, 4);

        Color bg = isError ? new Color(254, 226, 226) : new Color(226, 232, 240);
        Color fg = isError ? ClientMain.DANGER : new Color(71, 85, 105);

        RoundedPanel pill = new RoundedPanel(14, bg, null);
        pill.setLayout(new BorderLayout());
        pill.setBorder(new EmptyBorder(4, 12, 4, 12));

        JLabel label = new JLabel(text, SwingConstants.CENTER);
        label.setFont(new Font("SansSerif", isError ? Font.BOLD : Font.PLAIN, 11));
        label.setForeground(fg);

        pill.add(label, BorderLayout.CENTER);
        row.add(pill);
        messagesContainer.add(row);
        refreshMessagesFeed();
    }

    private JPanel createRowPanel(int align, int vgap) {
        JPanel row = new JPanel(new FlowLayout(align, 0, vgap)) {
            @Override
            public Dimension getMaximumSize() {
                Dimension pref = getPreferredSize();
                return new Dimension(Integer.MAX_VALUE, pref.height);
            }
        };
        row.setOpaque(false);
        return row;
    }

    private void refreshMessagesFeed() {
        messagesContainer.revalidate();
        messagesContainer.repaint();
        SwingUtilities.invokeLater(() -> {
            JScrollBar vbar = chatScrollPane.getVerticalScrollBar();
            vbar.setValue(vbar.getMaximum());
        });
    }

    private static String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    /**
     * Panel that tracks the JScrollPane viewport width so chat rows wrap cleanly without horizontal scroll.
     */
    private static class ScrollableMessagePanel extends JPanel implements Scrollable {
        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return 16;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            return 64;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    /**
     * Custom cell renderer for the Online Users sidebar with live green status indicators.
     */
    private class OnlineUserCellRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            JPanel item = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
            String text = value == null ? "" : value.toString();
            boolean isGroup = GROUP_CHAT_LABEL.equals(text);

            if (isSelected) {
                item.setBackground(new Color(224, 231, 255));
            } else {
                item.setBackground(ClientMain.BG_CARD);
            }

            JLabel dot = new JLabel(isGroup ? "#" : "\u25CF") {
                @Override
                protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g;
                    g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                    super.paintComponent(g);
                }
            };
            dot.setFont(new Font("SansSerif", Font.BOLD, isGroup ? 14 : 11));
            dot.setForeground(isGroup ? ClientMain.PRIMARY : new Color(34, 197, 94));

            JLabel nameLabel = new JLabel(isGroup ? "Group Chat (All)" : text);
            nameLabel.setFont(new Font("SansSerif", isGroup || isSelected ? Font.BOLD : Font.PLAIN, 13));
            nameLabel.setForeground(isSelected ? ClientMain.PRIMARY : ClientMain.TEXT_PRIMARY);

            item.add(dot);
            item.add(nameLabel);
            item.setBorder(new EmptyBorder(0, 4, 0, 4));
            return item;
        }
    }
}
