package com.kitchentable.recipe;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class PhotoCleanupListener {

    private final PhotoStorageService photoStorageService;

    public PhotoCleanupListener(PhotoStorageService photoStorageService) {
        this.photoStorageService = photoStorageService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onDeleteFiles(PhotoFilesDeleteEvent event) {
        if (event != null && event.storedFileNames() != null && !event.storedFileNames().isEmpty()) {
            photoStorageService.deleteQuietly(event.storedFileNames());
        }
    }
}
