package com.makebot.crm.gmail;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public final class TokenCrypto {
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;
    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec key;

    public TokenCrypto(@Value("${APP_TOKEN_ENC_KEY:}") String configuredKey) {
        SecretKeySpec parsed = null;
        try {
            byte[] bytes = Base64.getDecoder().decode(configuredKey);
            if (bytes.length == 32) parsed = new SecretKeySpec(bytes, "AES");
        } catch (IllegalArgumentException ignored) {
            // An invalid key leaves Gmail disabled, not the application.
        }
        key = parsed;
    }

    public boolean available() { return key != null; }

    public String encrypt(String plaintext) {
        byte[] iv = new byte[IV_LENGTH];
        random.nextBytes(iv);
        byte[] encrypted = crypt(Cipher.ENCRYPT_MODE, iv, plaintext.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + encrypted.length)
                .put(iv).put(encrypted).array());
    }

    public String decrypt(String value) {
        byte[] encoded = Base64.getDecoder().decode(value);
        if (encoded.length < IV_LENGTH + TAG_BITS / Byte.SIZE) throw new IllegalArgumentException("Invalid encrypted value");
        ByteBuffer buffer = ByteBuffer.wrap(encoded);
        byte[] iv = new byte[IV_LENGTH];
        buffer.get(iv);
        byte[] encrypted = new byte[buffer.remaining()];
        buffer.get(encrypted);
        return new String(crypt(Cipher.DECRYPT_MODE, iv, encrypted), StandardCharsets.UTF_8);
    }

    private byte[] crypt(int mode, byte[] iv, byte[] payload) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, iv));
            return cipher.doFinal(payload);
        } catch (GeneralSecurityException ex) {
            throw new IllegalArgumentException("Could not process encrypted value");
        }
    }
}
