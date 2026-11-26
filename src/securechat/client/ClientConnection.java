package securechat.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import javax.swing.SwingUtilities;
import securechat.common.CryptoUtil;
import securechat.common.Message;

/**
 * Manages a single client's TCP socket connection and background listener thread.
 * All outgoing messages are encrypted with AES and all incoming messages are decrypted
 * before dispatching callbacks safely onto the Swing Event Dispatch Thread.
 */
public class ClientConnection {

    public interface MessageListener {
        void onMessageReceived(Message message);
        void onDisconnected(String reason);
    }

    private final Socket socket;
    private final BufferedReader in;
    private final PrintWriter out;

    private volatile MessageListener listener;
    private volatile boolean connected = true;

    /**
     * Opens a TCP connection to the SecureChat server with a 5-second timeout.
     */
    public ClientConnection(String host, int port, MessageListener initialListener) throws IOException {
        this.listener = initialListener;
        this.socket = new Socket();
        this.socket.connect(new InetSocketAddress(host, port), 5000);
        this.in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        this.out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);

        Thread readerThread = new Thread(this::listenLoop, "SecureChat-ClientReader");
        readerThread.setDaemon(true);
        readerThread.start();
    }

    public void setListener(MessageListener listener) {
        this.listener = listener;
    }

    public boolean isConnected() {
        return connected && !socket.isClosed();
    }

    /**
     * Encrypts and sends a Message to the server.
     */
    public synchronized boolean sendMessage(Message message) {
        if (!isConnected()) {
            return false;
        }
        try {
            String encrypted = CryptoUtil.encrypt(message.serialize());
            out.println(encrypted);
            return !out.checkError();
        } catch (GeneralSecurityException e) {
            return false;
        }
    }

    private void listenLoop() {
        String disconnectReason = "Disconnected from server.";
        try {
            String encryptedLine;
            while (connected && (encryptedLine = in.readLine()) != null) {
                if (encryptedLine.trim().isEmpty()) {
                    continue;
                }
                try {
                    String plain = CryptoUtil.decrypt(encryptedLine);
                    Message msg = Message.deserialize(plain);
                    // Read listener inside invokeLater so listener swaps (LoginFrame -> ChatFrame) take effect immediately
                    SwingUtilities.invokeLater(() -> {
                        MessageListener current = this.listener;
                        if (current != null) {
                            current.onMessageReceived(msg);
                        }
                    });
                } catch (GeneralSecurityException | IllegalArgumentException ignored) {
                    // Ignore malformed or invalid encrypted packets
                }
            }
        } catch (IOException e) {
            if (connected) {
                disconnectReason = "Connection lost: " + e.getMessage();
            }
        } finally {
            boolean wasConnected = connected;
            connected = false;
            closeQuietly();
            if (wasConnected) {
                final String reason = disconnectReason;
                SwingUtilities.invokeLater(() -> {
                    MessageListener current = this.listener;
                    if (current != null) {
                        current.onDisconnected(reason);
                    }
                });
            }
        }
    }

    /**
     * Gracefully notifies the server of logout and closes the socket.
     */
    public void disconnect() {
        if (connected) {
            sendMessage(new Message(Message.Type.LOGOUT, "", "", "Bye"));
        }
        connected = false;
        closeQuietly();
    }

    private void closeQuietly() {
        try {
            if (!socket.isClosed()) {
                socket.close();
            }
        } catch (IOException ignored) {
        }
    }
}
