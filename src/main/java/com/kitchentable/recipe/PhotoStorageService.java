package com.kitchentable.recipe;

import com.kitchentable.config.AppProperties;
import com.kitchentable.config.Messages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class PhotoStorageService {

    public static final long MAX_PHOTO_BYTES = 5L * 1024 * 1024;

    private static final Logger log = LoggerFactory.getLogger(PhotoStorageService.class);

    private final Path uploadRoot;

    public PhotoStorageService(AppProperties appProperties) {
        this.uploadRoot = Path.of(appProperties.getUploadDir()).toAbsolutePath().normalize();
    }

    public Path getUploadRoot() {
        return uploadRoot;
    }

    public List<StoredPhoto> validateAndStore(List<MultipartFile> files) {
        if (files == null || files.isEmpty()) {
            return List.of();
        }
        List<MultipartFile> nonEmpty = files.stream()
                .filter(f -> f != null && !f.isEmpty())
                .toList();
        if (nonEmpty.isEmpty()) {
            return List.of();
        }

        List<PendingWrite> prepared = new ArrayList<>();
        for (MultipartFile file : nonEmpty) {
            if (file.getSize() > MAX_PHOTO_BYTES) {
                throw new InvalidPhotoException(Messages.PHOTO_TOO_LARGE);
            }
            byte[] bytes;
            try {
                bytes = file.getBytes();
            } catch (IOException ex) {
                throw new InvalidPhotoException(Messages.PHOTO_INVALID_TYPE);
            }
            if (bytes.length > MAX_PHOTO_BYTES) {
                throw new InvalidPhotoException(Messages.PHOTO_TOO_LARGE);
            }
            DetectedType type = detectType(bytes);
            if (type == null) {
                throw new InvalidPhotoException(Messages.PHOTO_INVALID_TYPE);
            }
            String storedFileName = UUID.randomUUID() + type.extension();
            String safeOriginal = sanitizeOriginalName(file.getOriginalFilename(), type.extension());
            prepared.add(new PendingWrite(storedFileName, safeOriginal, type.contentType(), bytes));
        }

        ensureUploadRootExists();
        List<StoredPhoto> stored = new ArrayList<>();
        List<String> writtenNames = new ArrayList<>();
        try {
            for (PendingWrite item : prepared) {
                Path target = resolveSafely(item.storedFileName());
                Files.write(target, item.bytes());
                writtenNames.add(item.storedFileName());
                stored.add(new StoredPhoto(
                        item.storedFileName(),
                        item.originalName(),
                        item.contentType(),
                        item.bytes().length
                ));
            }
        } catch (IOException ex) {
            deleteQuietly(writtenNames);
            throw new IllegalStateException("Could not save uploaded photo", ex);
        }

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        deleteQuietly(writtenNames);
                    }
                }
            });
        }
        return stored;
    }

    public void deleteQuietly(List<String> storedFileNames) {
        if (storedFileNames == null || storedFileNames.isEmpty()) {
            return;
        }
        for (String name : storedFileNames) {
            if (name == null || name.isBlank()) {
                continue;
            }
            try {
                Path target = resolveSafely(name);
                Files.deleteIfExists(target);
            } catch (Exception ex) {
                log.warn("Failed to delete photo file {}", name, ex);
            }
        }
    }

    public Path resolveSafely(String storedFileName) {
        if (storedFileName.contains("/") || storedFileName.contains("\\") || storedFileName.contains("..")) {
            throw new SecurityException("Invalid stored photo path");
        }
        Path resolved = uploadRoot.resolve(storedFileName).normalize();
        if (!resolved.startsWith(uploadRoot)) {
            throw new SecurityException("Path traversal rejected");
        }
        return resolved;
    }

    private void ensureUploadRootExists() {
        try {
            Files.createDirectories(uploadRoot);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not initialize upload directory", ex);
        }
    }

    private static String sanitizeOriginalName(String originalFilename, String fallbackExt) {
        if (originalFilename == null || originalFilename.isBlank()) {
            return "photo" + fallbackExt;
        }
        String normalized = originalFilename.replace('\\', '/');
        int lastSlash = normalized.lastIndexOf('/');
        String base = lastSlash >= 0 ? normalized.substring(lastSlash + 1) : normalized;
        base = base.trim();
        if (base.isEmpty()) {
            return "photo" + fallbackExt;
        }
        return base.length() > 255 ? base.substring(0, 255) : base;
    }

    private static DetectedType detectType(byte[] bytes) {
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF) {
            return new DetectedType(".jpg", "image/jpeg");
        }
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 0x50
                && bytes[2] == 0x4E
                && bytes[3] == 0x47
                && bytes[4] == 0x0D
                && bytes[5] == 0x0A
                && bytes[6] == 0x1A
                && bytes[7] == 0x0A) {
            return new DetectedType(".png", "image/png");
        }
        if (bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return new DetectedType(".webp", "image/webp");
        }
        return null;
    }

    private record DetectedType(String extension, String contentType) {
    }

    private record PendingWrite(String storedFileName, String originalName, String contentType, byte[] bytes) {
    }

    public record StoredPhoto(String storedFileName, String originalName, String contentType, long sizeBytes) {
    }

    public static class InvalidPhotoException extends RuntimeException {
        public InvalidPhotoException(String message) {
            super(message);
        }
    }
}
