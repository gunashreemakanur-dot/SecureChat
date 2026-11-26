package securechat.common;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Thread-safe file persistence utility (no database required).
 * - Stores user credentials (username:salt:sha256Hash) in users.txt.
 * - Stores per-user chat history in chat_history/<username>_history.txt.
 */
public final class FileUtil {

    public static final String USERS_FILE = "users.txt";
    public static final String HISTORY_DIR = "chat_history";

    private static final Object USER_LOCK = new Object();
    private static final Object HISTORY_LOCK = new Object();

    public enum AuthResult {
        SUCCESS,
        USER_EXISTS,
        USER_NOT_FOUND,
        WRONG_PASSWORD,
        INVALID_INPUT,
        IO_ERROR
    }

    /**
     * Represents a single saved chat history record loaded from disk.
     */
    public static class HistoryEntry {
        private final String timestamp;
        private final String type;
        private final String sender;
        private final String recipient;
        private final String content;

        public HistoryEntry(String timestamp, String type, String sender, String recipient, String content) {
            this.timestamp = timestamp;
            this.type = type;
            this.sender = sender;
            this.recipient = recipient;
            this.content = content;
        }

        public String getTimestamp() {
            return timestamp;
        }

        public String getType() {
            return type;
        }

        public String getSender() {
            return sender;
        }

        public String getRecipient() {
            return recipient;
        }

        public String getContent() {
            return content;
        }
    }

    private FileUtil() {
        // Utility class
    }

    /**
     * Validates a username (2-20 characters: letters, digits, underscore, hyphen).
     */
    public static boolean isValidUsername(String username) {
        return username != null && username.matches("^[A-Za-z0-9_-]{2,20}$");
    }

    /**
     * Registers a new user into users.txt with a salted SHA-256 password hash.
     */
    public static AuthResult registerUser(String username, String password) {
        if (!isValidUsername(username) || password == null || password.length() < 4) {
            return AuthResult.INVALID_INPUT;
        }

        synchronized (USER_LOCK) {
            File file = new File(USERS_FILE);
            try {
                if (!file.exists()) {
                    file.createNewFile();
                }

                if (userExistsInternal(file, username)) {
                    return AuthResult.USER_EXISTS;
                }

                String salt = CryptoUtil.generateSalt();
                String hash = CryptoUtil.hashPassword(password, salt);

                try (BufferedWriter writer = new BufferedWriter(
                        new OutputStreamWriter(new FileOutputStream(file, true), StandardCharsets.UTF_8))) {
                    writer.write(username + ":" + salt + ":" + hash);
                    writer.newLine();
                }
                return AuthResult.SUCCESS;
            } catch (IOException e) {
                return AuthResult.IO_ERROR;
            }
        }
    }

    /**
     * Authenticates a user against users.txt using SHA-256 + salt verification.
     */
    public static AuthResult authenticateUser(String username, String password) {
        if (username == null || username.trim().isEmpty() || password == null || password.isEmpty()) {
            return AuthResult.INVALID_INPUT;
        }

        synchronized (USER_LOCK) {
            File file = new File(USERS_FILE);
            if (!file.exists()) {
                return AuthResult.USER_NOT_FOUND;
            }

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty()) {
                        continue;
                    }
                    String[] parts = line.split(":", 3);
                    if (parts.length == 3 && parts[0].equalsIgnoreCase(username)) {
                        boolean valid = CryptoUtil.verifyPassword(password, parts[1], parts[2]);
                        return valid ? AuthResult.SUCCESS : AuthResult.WRONG_PASSWORD;
                    }
                }
                return AuthResult.USER_NOT_FOUND;
            } catch (IOException e) {
                return AuthResult.IO_ERROR;
            }
        }
    }

    /**
     * Resolves the canonical stored username casing from users.txt if present.
     */
    public static String getCanonicalUsername(String username) {
        synchronized (USER_LOCK) {
            File file = new File(USERS_FILE);
            if (!file.exists()) {
                return username;
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String[] parts = line.trim().split(":", 3);
                    if (parts.length == 3 && parts[0].equalsIgnoreCase(username)) {
                        return parts[0];
                    }
                }
            } catch (IOException ignored) {
                // Fallback to supplied username
            }
            return username;
        }
    }

    private static boolean userExistsInternal(File file, String username) throws IOException {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.trim().split(":", 3);
                if (parts.length >= 1 && parts[0].equalsIgnoreCase(username)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Appends one message to the user's personal chat history text file.
     */
    public static void appendChatHistory(String ownerUsername, Message message) {
        if (ownerUsername == null || ownerUsername.trim().isEmpty() || message == null) {
            return;
        }
        synchronized (HISTORY_LOCK) {
            File dir = new File(HISTORY_DIR);
            if (!dir.exists()) {
                dir.mkdirs();
            }
            File historyFile = new File(dir, sanitizeFilename(ownerUsername) + "_history.txt");
            try (BufferedWriter writer = new BufferedWriter(
                    new OutputStreamWriter(new FileOutputStream(historyFile, true), StandardCharsets.UTF_8))) {
                String encodedContent = Base64.getEncoder().encodeToString(
                        message.getContent().getBytes(StandardCharsets.UTF_8));
                String line = String.join("|",
                        safeToken(message.getTimestamp()),
                        message.getType().name(),
                        safeToken(message.getSender()),
                        safeToken(message.getRecipient()),
                        encodedContent);
                writer.write(line);
                writer.newLine();
            } catch (IOException ignored) {
                // History persistence failure should not crash live chat
            }
        }
    }

    /**
     * Loads up to {@code maxEntries} most recent messages from the user's chat history file.
     */
    public static List<HistoryEntry> loadChatHistory(String ownerUsername, int maxEntries) {
        List<HistoryEntry> all = new ArrayList<>();
        if (ownerUsername == null || ownerUsername.trim().isEmpty()) {
            return all;
        }

        synchronized (HISTORY_LOCK) {
            File historyFile = new File(HISTORY_DIR, sanitizeFilename(ownerUsername) + "_history.txt");
            if (!historyFile.exists()) {
                return all;
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(new FileInputStream(historyFile), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String[] parts = line.split("\\|", 5);
                    if (parts.length == 5) {
                        try {
                            String decodedContent = new String(
                                    Base64.getDecoder().decode(parts[4]), StandardCharsets.UTF_8);
                            all.add(new HistoryEntry(parts[0], parts[1], parts[2], parts[3], decodedContent));
                        } catch (IllegalArgumentException ignored) {
                            // Skip corrupted line
                        }
                    }
                }
            } catch (IOException ignored) {
                // Return what was read so far
            }
        }

        if (maxEntries > 0 && all.size() > maxEntries) {
            return new ArrayList<>(all.subList(all.size() - maxEntries, all.size()));
        }
        return all;
    }

    private static String sanitizeFilename(String name) {
        return name.replaceAll("[^A-Za-z0-9_-]", "_").toLowerCase();
    }

    private static String safeToken(String value) {
        return value == null ? "" : value.replace("|", "_").replace("\n", " ").replace("\r", "");
    }
}
