package com.ey.documentparsingpipeline.privacy;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

@Component
public class CryptoService {
    private final byte[] key;
    private final SecureRandom random = new SecureRandom();

    public CryptoService(@Value("${app.vault.encryption-key:}") String configured) {
        if (configured == null || configured.isBlank())
            throw new IllegalStateException("VAULT_ENCRYPTION_KEY must be configured for source-file encryption; use a 32-byte base64 key");
        byte[] decoded = Base64.getDecoder().decode(configured);
        if (decoded.length != 32) throw new IllegalStateException("VAULT_ENCRYPTION_KEY must decode to 32 bytes for source-file encryption");
        this.key = decoded;
    }

    public String encrypt(String plain) {
        try {
            byte[] iv = new byte[12];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
            byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] all = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, all, 0, iv.length);
            System.arraycopy(encrypted, 0, all, iv.length, encrypted.length);
            return Base64.getEncoder().encodeToString(all);
        } catch (Exception exception) {
            throw new IllegalStateException("Source-file encryption failed", exception);
        }
    }

    public String decrypt(String encoded) {
        try {
            byte[] all = Base64.getDecoder().decode(encoded);
            byte[] iv = Arrays.copyOfRange(all, 0, 12);
            byte[] encryptedData = Arrays.copyOfRange(all, 12, all.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(encryptedData), StandardCharsets.UTF_8);
        } catch (Exception exception) {
            throw new IllegalStateException("Source-file decryption failed", exception);
        }
    }
}
