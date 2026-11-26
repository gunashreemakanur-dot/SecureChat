package securechat.server;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import securechat.common.CryptoUtil;
import securechat.common.FileUtil;
import securechat.common.Message;

/**
 * Handles communication with a single connected client on its own thread.
 * Every incoming and outgoing line is decrypted/encrypted using AES via CryptoUtil.
 */
public class ClientHandler implements Runnable {

    private final Socket socket;
    private final ServerMain server;
    private final String remoteAddress;

    private BufferedReader in;
    private PrintWriter out;
    private volatile String username;
    private volatile boolean active = true;

    public ClientHandler(Socket socket, ServerMain server) {
        this.socket = socket;
        this.server = server;
        this.remoteAddress = socket.getInetAddress().getHostAddress() + ":" + socket.getPort();
    }

    public String getUsername() {
        return username;
    }

    public String getRemoteAddress() {
        return remoteAddress;
    }

    @Override
    public void run() {
        try {
            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);

            String encryptedLine;
            while (active && (encryptedLine = in.readLine()) != null) {
                if (encryptedLine.trim().isEmpty()) {
                    continue;
                }
                Message message;
                try {
                    String plain = CryptoUtil.decrypt(encryptedLine);
                    message = Message.deserialize(plain);
                } catch (GeneralSecurityException | IllegalArgumentException ex) {
                    server.log("Rejected malformed/unencrypted packet from " + remoteAddress);
                    sendMessage(new Message(Message.Type.ERROR, "SERVER", "",
                            "Encrypted packet verification failed."));
                    continue;
                }

                handleMessage(message);
            }
        } catch (IOException e) {
            if (active && server.isRunning()) {
                server.log("Connection lost for " + (username != null ? username : remoteAddress)
                        + " (" + e.getMessage() + ")");
            }
        } finally {
            closeConnection();
            server.unregisterClient(this);
        }
    }

    private void handleMessage(Message msg) {
        switch (msg.getType()) {
            case REGISTER:
                handleRegister(msg);
                break;
            case LOGIN:
                handleLogin(msg);
                break;
            case GROUP_CHAT:
                if (ensureAuthenticated()) {
                    String content = msg.getContent().trim();
                    if (!content.isEmpty()) {
                        Message broadcast = new Message(Message.Type.GROUP_CHAT, username, "ALL", content);
                        server.log("[GROUP] " + username + ": " + content);
                        server.broadcastMessage(broadcast);
                    }
                }
                break;
            case PRIVATE_CHAT:
                if (ensureAuthenticated()) {
                    String content = msg.getContent().trim();
                    if (!content.isEmpty()) {
                        server.routePrivateMessage(this, msg.getRecipient(), content);
                    }
                }
                break;
            case REQUEST_USER_LIST:
                if (ensureAuthenticated()) {
                    server.sendUserListTo(this);
                }
                break;
            case LOGOUT:
                active = false;
                break;
            default:
                break;
        }
    }

    private void handleRegister(Message msg) {
        String requestedUser = msg.getSender().trim();
        String password = msg.getContent();

        if (!FileUtil.isValidUsername(requestedUser)) {
            sendMessage(new Message(Message.Type.AUTH_FAIL, "SERVER", "",
                    "Username must be 2-20 characters (letters, numbers, _ or -)."));
            return;
        }
        if (password == null || password.length() < 4) {
            sendMessage(new Message(Message.Type.AUTH_FAIL, "SERVER", "",
                    "Password must be at least 4 characters long."));
            return;
        }

        FileUtil.AuthResult res = FileUtil.registerUser(requestedUser, password);
        if (res == FileUtil.AuthResult.USER_EXISTS) {
            server.log("Registration rejected (duplicate username): " + requestedUser);
            sendMessage(new Message(Message.Type.AUTH_FAIL, "SERVER", "",
                    "Username '" + requestedUser + "' is already taken."));
            return;
        }
        if (res != FileUtil.AuthResult.SUCCESS) {
            sendMessage(new Message(Message.Type.AUTH_FAIL, "SERVER", "",
                    "Could not register user due to server file error."));
            return;
        }

        this.username = requestedUser;
        if (!server.registerActiveClient(requestedUser, this)) {
            this.username = null;
            sendMessage(new Message(Message.Type.AUTH_FAIL, "SERVER", "",
                    "User is already logged in."));
            return;
        }

        server.log("Registered new user: " + requestedUser);
        sendMessage(new Message(Message.Type.AUTH_SUCCESS, "SERVER", requestedUser,
                "Account created and logged in as " + requestedUser));
        server.broadcastUserList();
    }

    private void handleLogin(Message msg) {
        String requestedUser = msg.getSender().trim();
        String password = msg.getContent();

        FileUtil.AuthResult res = FileUtil.authenticateUser(requestedUser, password);
        switch (res) {
            case USER_NOT_FOUND:
                server.log("Failed login (unknown user): " + requestedUser);
                sendMessage(new Message(Message.Type.AUTH_FAIL, "SERVER", "",
                        "Account '" + requestedUser + "' not found. Please register first."));
                return;
            case WRONG_PASSWORD:
                server.log("Failed login (wrong password) for: " + requestedUser);
                sendMessage(new Message(Message.Type.AUTH_FAIL, "SERVER", "",
                        "Incorrect password. Please try again."));
                return;
            case INVALID_INPUT:
                sendMessage(new Message(Message.Type.AUTH_FAIL, "SERVER", "",
                        "Please enter both username and password."));
                return;
            case IO_ERROR:
                sendMessage(new Message(Message.Type.AUTH_FAIL, "SERVER", "",
                        "Server authentication storage error."));
                return;
            case SUCCESS:
                break;
        }

        String canonicalName = FileUtil.getCanonicalUsername(requestedUser);
        this.username = canonicalName;
        if (!server.registerActiveClient(canonicalName, this)) {
            this.username = null;
            server.log("Duplicate active login blocked for: " + canonicalName);
            sendMessage(new Message(Message.Type.AUTH_FAIL, "SERVER", "",
                    "User '" + canonicalName + "' is already logged in elsewhere."));
            return;
        }

        sendMessage(new Message(Message.Type.AUTH_SUCCESS, "SERVER", canonicalName,
                "Welcome back, " + canonicalName + "!"));
        server.broadcastUserList();
    }

    private boolean ensureAuthenticated() {
        if (username == null) {
            sendMessage(new Message(Message.Type.ERROR, "SERVER", "",
                    "Authentication required before sending messages."));
            return false;
        }
        return true;
    }

    /**
     * Encrypts and sends a Message to this client. Thread-safe on the writer.
     */
    public synchronized void sendMessage(Message message) {
        if (out == null || socket.isClosed()) {
            return;
        }
        try {
            String encrypted = CryptoUtil.encrypt(message.serialize());
            out.println(encrypted);
        } catch (GeneralSecurityException e) {
            server.log("Encryption error sending to " + remoteAddress + ": " + e.getMessage());
        }
    }

    /**
     * Closes socket streams cleanly.
     */
    public void closeConnection() {
        active = false;
        try {
            if (!socket.isClosed()) {
                socket.close();
            }
        } catch (IOException ignored) {
        }
    }
}
