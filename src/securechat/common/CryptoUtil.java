package securechat.common;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Cryptographic helper providing:
 * 1. AES-128 (AES/CBC/PKCS5Padding) encryption/decryption with a random 16-byte IV per message.
 * 2. SHA-256 + per-user random salt password hashing and constant-time verification.
 */
public final class CryptoUtil {

    private static final String AES_ALGORITHM = "AES";
    private static final String AES_TRANSFORMATION = "AES/CBC/PKCS5Padding";
    private static final int IV_LENGTH_BYTES = 16;
    private static final int SALT_LENGTH_BYTES = 16;

    // 16-byte (128-bit) shared key ensures compatibility on all JDK 8+ installations without extra JCE policy files.
    private static final byte[] SHARED_SECRET_SEED = "SecureChatV2!Key".getBytes(StandardCharsets.UTF_8);
    private static final SecretKeySpec AES_KEY;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    static {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] keyBytes = Arrays.copyOf(sha.digest(SHARED_SECRET_SEED), 16);
            AES_KEY = new SecretKeySpec(keyBytes, AES_ALGORITHM);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    private CryptoUtil() {
        // Utility class
    }

    /**
     * Encrypts plaintext using AES/CBC/PKCS5Padding with a fresh random 16-byte IV.
     * Output format: Base64(IV + Ciphertext).
     */
    public static String encrypt(String plainText) throws GeneralSecurityException {
        if (plainText == null) {
            plainText = "";
        }
        byte[] iv = new byte[IV_LENGTH_BYTES];
        SECURE_RANDOM.nextBytes(iv);
        IvParameterSpec ivSpec = new IvParameterSpec(iv);

        Cipher cipher = Cipher.getInstance(AES_TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, AES_KEY, ivSpec);
        byte[] encrypted = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));

        byte[] combined = new byte[IV_LENGTH_BYTES + encrypted.length];
        System.arraycopy(iv, 0, combined, 0, IV_LENGTH_BYTES);
        System.arraycopy(encrypted, 0, combined, IV_LENGTH_BYTES, encrypted.length);

        return Base64.getEncoder().encodeToString(combined);
    }

    /**
     * Decrypts a Base64(IV + Ciphertext) string produced by {@link #encrypt(String)}.
     */
    public static String decrypt(String encryptedBase64) throws GeneralSecurityException {
        if (encryptedBase64 == null || encryptedBase64.trim().isEmpty()) {
            throw new GeneralSecurityException("Empty ciphertext");
        }
        byte[] combined = Base64.getDecoder().decode(encryptedBase64.trim());
        if (combined.length <= IV_LENGTH_BYTES) {
            throw new GeneralSecurityException("Invalid ciphertext length");
        }

        byte[] iv = Arrays.copyOfRange(combined, 0, IV_LENGTH_BYTES);
        byte[] cipherBytes = Arrays.copyOfRange(combined, IV_LENGTH_BYTES, combined.length);

        Cipher cipher = Cipher.getInstance(AES_TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, AES_KEY, new IvParameterSpec(iv));
        byte[] decrypted = cipher.doFinal(cipherBytes);
        return new String(decrypted, StandardCharsets.UTF_8);
    }

    /**
     * Generates a random 16-byte Base64-encoded salt for password hashing.
     */
    public static String generateSalt() {
        byte[] salt = new byte[SALT_LENGTH_BYTES];
        SECURE_RANDOM.nextBytes(salt);
        return Base64.getEncoder().encodeToString(salt);
    }

    /**
     * Hashes a password with the provided Base64 salt using SHA-256.
     */
    public static String hashPassword(String password, String base64Salt) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] saltBytes = Base64.getDecoder().decode(base64Salt);
            md.update(saltBytes);
            byte[] hashed = md.digest(password.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hashed);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    /**
     * Verifies a plaintext password against a stored salt and SHA-256 hash using constant-time comparison.
     */
    public static boolean verifyPassword(String password, String base64Salt, String expectedHash) {
        if (password == null || base64Salt == null || expectedHash == null) {
            return false;
        }
        String computedHash = hashPassword(password, base64Salt);
        byte[] a = computedHash.getBytes(StandardCharsets.UTF_8);
        byte[] b = expectedHash.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(a, b);
    }
}
