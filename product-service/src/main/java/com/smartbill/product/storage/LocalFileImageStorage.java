package com.smartbill.product.storage;

import com.smartbill.common.exception.ResourceNotFoundException;
import com.smartbill.product.config.ProductProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Stores images on a local or mounted volume ({@code smartbill.product.image-dir}). Writes go to a
 * temporary file first and are moved into place atomically. Every resolved path is checked to stay
 * under the root. Production on AWS swaps this for an S3 adapter (Phase 16).
 */
@Component
public class LocalFileImageStorage implements ImageStorage {

    private final Path root;

    public LocalFileImageStorage(ProductProperties properties) {
        this.root = Path.of(properties.getImageDir()).toAbsolutePath().normalize();
    }

    @Override
    public void store(String key, byte[] bytes) {
        Path target = resolve(key);
        try {
            Files.createDirectories(target.getParent());
            Path temp = Files.createTempFile(target.getParent(), ".upload-", ".tmp");
            Files.write(temp, bytes);
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not store image", e);
        }
    }

    @Override
    public byte[] load(String key) {
        try {
            return Files.readAllBytes(resolve(key));
        } catch (NoSuchFileException e) {
            throw new ResourceNotFoundException("Image file is missing");
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read image", e);
        }
    }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not delete image", e);
        }
    }

    private Path resolve(String key) {
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root)) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        return path;
    }
}
