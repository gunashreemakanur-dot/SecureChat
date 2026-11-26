package securechat.common;

import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;

/**
 * Represents a structured chat/control packet exchanged between Client and Server.
 * Every Message is serialized into a single-line safe format and encrypted with AES
 * before being transmitted over the TCP socket.
 */
public class Message {

    /**
     * Supported packet types for authentication, messaging, and status updates.
     */
    public enum Type {
        LOGIN,
        REGISTER,
        AUTH_SUCCESS,
        AUTH_FAIL,
        GROUP_CHAT,
        PRIVATE_CHAT,
        USER_LIST,
        REQUEST_USER_LIST,
        SYSTEM,
        LOGOUT,
        ERROR
    }

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final Type type;
    private final String sender;
    private final String recipient;
    private final String content;
    private final String timestamp;

    /**
     * Creates a new Message with the current local time (HH:mm).
     */
    public Message(Type type, String sender, String recipient, String content) {
        this(type, sender, recipient, content, nowTimestamp());
    }

    /**
     * Creates a new Message with an explicit timestamp.
     */
    public Message(Type type, String sender, String recipient, String content, String timestamp) {
        this.type = type;
        this.sender = sender == null ? "" : sender;
        this.recipient = recipient == null ? "" : recipient;
        this.content = content == null ? "" : content;
        this.timestamp = (timestamp == null || timestamp.isEmpty()) ? nowTimestamp() : timestamp;
    }

    public Type getType() {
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

    public String getTimestamp() {
        return timestamp;
    }

    public static String nowTimestamp() {
        return LocalTime.now().format(TIME_FMT);
    }

    /**
     * Serializes this Message into a single line using Base64-encoded fields
     * so newlines, emojis, and pipe characters inside content remain safe.
     */
    public String serialize() {
        return type.name() + "|"
                + encode(sender) + "|"
                + encode(recipient) + "|"
                + encode(content) + "|"
                + encode(timestamp);
    }

    /**
     * Reconstructs a Message from its serialized line representation.
     */
    public static Message deserialize(String serialized) {
        if (serialized == null || serialized.trim().isEmpty()) {
            throw new IllegalArgumentException("Empty message payload");
        }
        String[] parts = serialized.split("\\|", 5);
        if (parts.length != 5) {
            throw new IllegalArgumentException("Malformed message payload");
        }
        Type type = Type.valueOf(parts[0]);
        String sender = decode(parts[1]);
        String recipient = decode(parts[2]);
        String content = decode(parts[3]);
        String timestamp = decode(parts[4]);
        return new Message(type, sender, recipient, content, timestamp);
    }

    private static String encode(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String decode(String encoded) {
        byte[] bytes = Base64.getDecoder().decode(encoded);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    @Override
    public String toString() {
        return "[" + timestamp + "] " + type + " (" + sender + " -> " + recipient + "): " + content;
    }
}
