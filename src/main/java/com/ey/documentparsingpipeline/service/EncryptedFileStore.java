package com.ey.documentparsingpipeline.service;

import com.ey.documentparsingpipeline.privacy.CryptoService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.Base64;
import java.util.UUID;

@Component
public class EncryptedFileStore {
    private final Path root;
    private final CryptoService crypto;

    public EncryptedFileStore(@Value("${app.storage.root:./data}") String root, CryptoService crypto) throws Exception {
        this.root = Paths.get(root).toAbsolutePath().normalize();
        this.crypto = crypto;
        Files.createDirectories(this.root);
    }

    public void save(UUID id, byte[] bytes) throws Exception {
        String key = storageKey(id);
        String encoded = crypto.encrypt(Base64.getEncoder().encodeToString(bytes));
        Files.writeString(root.resolve(key), encoded, StandardOpenOption.CREATE_NEW);
    }

    public byte[] read(UUID id) throws Exception {
        String key = storageKey(id);
        Path filePath = root.resolve(key).normalize();
        if (!filePath.startsWith(root)) throw new SecurityException("Invalid storage key");
        return Base64.getDecoder().decode(crypto.decrypt(Files.readString(filePath)));
    }

    public void delete(UUID id) throws Exception {
        String key = storageKey(id);
        Files.deleteIfExists(root.resolve(key).normalize());
    }

    private String storageKey(UUID id) {
        return id + ".enc";
    }
}
