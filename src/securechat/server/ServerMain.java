package securechat.server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import securechat.common.Message;

/**
 * Coordinates the multi-user TCP chat server:
 * - Accepts incoming client sockets on a background thread.
 * - Tracks online authenticated users in a thread-safe map.
 * - Routes group messages, private messages, and live user-list updates.
 * - Pushes all status/log updates safely to ServerGUI via SwingUtilities.invokeLater.
 */
public class ServerMain {

    public static final int DEFAULT_PORT = 5555;
    private static final DateTimeFormatter LOG_TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final Map<String, ClientHandler> onlineClients = new ConcurrentHashMap<>();
    private final ServerGUI gui;

    private volatile boolean running = false;
    private ServerSocket serverSocket;
    private Thread acceptThread;

    public ServerMain(ServerGUI gui) {
        this.gui = gui;
    }

    /**
     * Application entry point for running the SecureChat Server standalone.
     */
    public static void main(String[] args) {
        try {
            for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    UIManager.setLookAndFeel(info.getClassName());
                    break;
                }
            }
        } catch (Exception ignored) {
            // Fall back to default Swing LookAndFeel
        }

        SwingUtilities.invokeLater(() -> {
            ServerGUI gui = new ServerGUI();
            gui.setVisible(true);
        });
    }

    /**
     * Starts listening on the given TCP port in a background thread.
     */
    public synchronized void startServer(int port) {
        if (running) {
            return;
        }
        try {
            serverSocket = new ServerSocket(port);
            running = true;
            gui.setServerRunningState(true, port);
            log("Server started on port " + port + " (AES-128 transport active).");

            acceptThread = new Thread(() -> acceptLoop(port), "SecureChat-AcceptThread");
            acceptThread.setDaemon(true);
            acceptThread.start();
        } catch (IOException e) {
            running = false;
            gui.setServerRunningState(false, port);
            gui.showError("Could not start server on port " + port + ": " + e.getMessage());
            log("ERROR: Failed to bind port " + port + " - " + e.getMessage());
        }
    }

    /**
     * Gracefully disconnects all clients and closes the ServerSocket.
     */
    public synchronized void stopServer() {
        if (!running) {
            return;
        }
        running = false;
        log("Stopping server...");

        // Notify and close all connected clients
        List<ClientHandler> snapshot = new ArrayList<>(onlineClients.values());
        onlineClients.clear();
        for (ClientHandler handler : snapshot) {
            handler.sendMessage(new Message(Message.Type.SYSTEM, "SERVER", "",
                    "Server is shutting down."));
            handler.closeConnection();
        }

        if (serverSocket != null && !serverSocket.isClosed()) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
        }

        updateGuiClientList();
        gui.setServerRunningState(false, DEFAULT_PORT);
        log("Server stopped.");
    }

    public boolean isRunning() {
        return running;
    }

    private void acceptLoop(int port) {
        while (running) {
            try {
                Socket clientSocket = serverSocket.accept();
                String remoteAddr = clientSocket.getInetAddress().getHostAddress() + ":" + clientSocket.getPort();
                log("Incoming TCP connection from " + remoteAddr);

                ClientHandler handler = new ClientHandler(clientSocket, this);
                Thread clientThread = new Thread(handler, "ClientHandler-" + remoteAddr);
                clientThread.setDaemon(true);
                clientThread.start();
            } catch (SocketException se) {
                if (running) {
                    log("Socket error on accept: " + se.getMessage());
                }
                break;
            } catch (IOException e) {
                if (running) {
                    log("Accept error on port " + port + ": " + e.getMessage());
                }
            }
        }
    }

    /**
     * Registers an authenticated client if that username is not already online.
     *
     * @return true if registered successfully, false if username is already active online.
     */
    public boolean registerActiveClient(String username, ClientHandler handler) {
        String key = username.toLowerCase();
        ClientHandler existing = onlineClients.putIfAbsent(key, handler);
        if (existing != null) {
            return false;
        }
        log("User '" + username + "' logged in from " + handler.getRemoteAddress());
        broadcastMessage(new Message(Message.Type.SYSTEM, "SERVER", "",
                username + " joined the chat."));
        broadcastUserList();
        return true;
    }

    /**
     * Removes a disconnected client and notifies remaining users.
     */
    public void unregisterClient(ClientHandler handler) {
        String username = handler.getUsername();
        if (username != null) {
            boolean removed = onlineClients.remove(username.toLowerCase(), handler);
            if (removed) {
                log("User '" + username + "' disconnected.");
                broadcastMessage(new Message(Message.Type.SYSTEM, "SERVER", "",
                        username + " left the chat."));
                broadcastUserList();
            }
        }
    }

    /**
     * Broadcasts a message to every currently authenticated client.
     */
    public void broadcastMessage(Message message) {
        for (ClientHandler client : onlineClients.values()) {
            client.sendMessage(message);
        }
    }

    /**
     * Routes a private 1-to-1 message to the target user and echoes confirmation to the sender.
     */
    public void routePrivateMessage(ClientHandler senderHandler, String targetUsername, String content) {
        String senderName = senderHandler.getUsername();
        if (targetUsername == null || targetUsername.trim().isEmpty()) {
            senderHandler.sendMessage(new Message(Message.Type.ERROR, "SERVER", senderName,
                    "Please specify a recipient username."));
            return;
        }
        if (targetUsername.equalsIgnoreCase(senderName)) {
            senderHandler.sendMessage(new Message(Message.Type.ERROR, "SERVER", senderName,
                    "You cannot send a private message to yourself."));
            return;
        }

        ClientHandler target = onlineClients.get(targetUsername.trim().toLowerCase());
        if (target == null) {
            senderHandler.sendMessage(new Message(Message.Type.ERROR, "SERVER", senderName,
                    "User '" + targetUsername + "' is not online."));
            return;
        }

        Message pm = new Message(Message.Type.PRIVATE_CHAT, senderName, target.getUsername(), content);
        target.sendMessage(pm);
        senderHandler.sendMessage(pm);
        log("[PM] " + senderName + " -> " + target.getUsername());
    }

    /**
     * Broadcasts the sorted list of online usernames to all clients and refreshes ServerGUI.
     */
    public void broadcastUserList() {
        List<String> names = getOnlineUsernames();
        String payload = String.join(",", names);
        broadcastMessage(new Message(Message.Type.USER_LIST, "SERVER", "", payload));
        updateGuiClientList(names);
    }

    /**
     * Sends the current sorted list of online usernames to a single client.
     */
    public void sendUserListTo(ClientHandler target) {
        if (target == null) {
            return;
        }
        List<String> names = getOnlineUsernames();
        String payload = String.join(",", names);
        target.sendMessage(new Message(Message.Type.USER_LIST, "SERVER", target.getUsername(), payload));
    }

    private List<String> getOnlineUsernames() {
        List<String> names = new ArrayList<>();
        for (ClientHandler handler : onlineClients.values()) {
            if (handler.getUsername() != null) {
                names.add(handler.getUsername());
            }
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    private void updateGuiClientList() {
        List<String> names = new ArrayList<>();
        for (ClientHandler handler : onlineClients.values()) {
            if (handler.getUsername() != null) {
                names.add(handler.getUsername());
            }
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        updateGuiClientList(names);
    }

    private void updateGuiClientList(List<String> names) {
        SwingUtilities.invokeLater(() -> gui.updateOnlineClients(names));
    }

    public void log(String entry) {
        String stamped = "[" + LocalTime.now().format(LOG_TIME_FMT) + "] " + entry;
        SwingUtilities.invokeLater(() -> gui.appendLog(stamped));
    }
}
