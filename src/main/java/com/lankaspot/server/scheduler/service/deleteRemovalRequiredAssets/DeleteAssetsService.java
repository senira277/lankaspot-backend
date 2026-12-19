package com.lankaspot.server.scheduler.service.deleteRemovalRequiredAssets;

import com.lankaspot.server.enums.MediaStatus;
import com.lankaspot.server.enums.MediaType;
import com.lankaspot.server.model.AdQuote;
import com.lankaspot.server.model.AdQuoteMedia;
import com.lankaspot.server.repository.AdQuoteMediaRepository;
import com.lankaspot.server.repository.AdQuoteRepository;
import com.lankaspot.server.scheduler.model.Scheduler;
import com.lankaspot.server.scheduler.repository.SchedulerRepository;
import com.lankaspot.server.service.AssetUploaderService;
import com.lankaspot.server.service.PropertyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class DeleteAssetsService {
    private static final String QUOTE_BATCH_SIZE_KEY = "ASSET_DELETION_QUOTE_BATCH_SIZE";
    private static final String LAST_PROCESSED_QUOTE_ID_KEY = "lastProcessedQuoteId";

    private final AdQuoteRepository adQuoteRepository;
    private final AdQuoteMediaRepository adQuoteMediaRepository;
    private final AssetUploaderService assetUploaderService;
    private final PropertyService propertyService;
    private final SchedulerRepository schedulerRepository;

    public void deleteRemovalRequiredAssets(String schedulerName, long lastProcessedQuoteId) {
        int batchSize = getBatchSize();

        // Query is "id > lastProcessedQuoteId", so this starts at the next quote after the cursor.
        List<AdQuote> quotes = adQuoteRepository.findNextBatchAfterId(
                lastProcessedQuoteId,
                PageRequest.of(0, batchSize)
        );

        long newLastProcessedQuoteId;
        if (quotes.isEmpty()) {
            // Reached the end; the next execution starts from the beginning again.
            newLastProcessedQuoteId = 0L;
            log.info("Asset deletion traversal reached the end. Resetting cursor. schedulerName={}",
                    schedulerName);
        } else {
            for (AdQuote quote : quotes) {
                deleteRequestedMedia(quote);
            }
            newLastProcessedQuoteId = quotes.get(quotes.size() - 1).getId();
        }

        updateSchedulerCursor(schedulerName, newLastProcessedQuoteId);

        log.info("Processed asset deletion batch. quotesProcessed={} batchSize={} fromId={} toId={}",
                quotes.size(), batchSize, lastProcessedQuoteId, newLastProcessedQuoteId);
    }

    private void updateSchedulerCursor(String schedulerName, long lastProcessedQuoteId) {
        Scheduler scheduler = schedulerRepository.findBySchedulerName(schedulerName)
                .orElseThrow(() -> new IllegalStateException("Scheduler not found: " + schedulerName));

        if (scheduler.getData() == null) {
            scheduler.setData(new HashMap<>());
        }
        scheduler.getData().put(LAST_PROCESSED_QUOTE_ID_KEY, lastProcessedQuoteId);
        schedulerRepository.save(scheduler);
    }

    private int getBatchSize() {
        String configuredValue = propertyService.getValue(QUOTE_BATCH_SIZE_KEY);
        if (configuredValue == null || configuredValue.isBlank()) {
            throw new IllegalStateException("Missing application property: " + QUOTE_BATCH_SIZE_KEY);
        }

        try {
            int batchSize = Integer.parseInt(configuredValue.trim());
            if (batchSize <= 0) {
                throw new IllegalStateException(QUOTE_BATCH_SIZE_KEY + " must be greater than zero");
            }
            return batchSize;
        } catch (NumberFormatException exception) {
            throw new IllegalStateException(QUOTE_BATCH_SIZE_KEY + " must be a valid integer", exception);
        }
    }

    private void deleteRequestedMedia(AdQuote quote) {
        List<AdQuoteMedia> mediaToDelete = adQuoteMediaRepository
                .findByAdQuote_IdAndMediaStatusOrderByIdAsc(quote.getId(), MediaStatus.REQUESTED_DELETION);

        for (AdQuoteMedia media : mediaToDelete) {
            try {
                String resourceType = getCloudinaryResourceType(media.getMediaType());
                assetUploaderService.deleteUploadedAsset(
                        quote.getAdvertiserId(),
                        quote.getId(),
                        media.getPublicId(),
                        resourceType
                );

                // Only remove the database record after Cloudinary confirms deletion.
                adQuoteMediaRepository.delete(media);
                log.info("Deleted requested asset and media row. advertiserId={} quoteId={} mediaId={}",
                        quote.getAdvertiserId(), quote.getId(), media.getId());
            } catch (IOException | IllegalArgumentException | IllegalStateException exception) {
                log.error("Failed to delete requested asset; retaining media row. quoteId={} mediaId={} publicId={}",
                        quote.getId(), media.getId(), media.getPublicId(), exception);
            }
        }
    }

    private String getCloudinaryResourceType(MediaType mediaType) {
        if (mediaType == MediaType.IMAGE) {
            return "image";
        }
        if (mediaType == MediaType.VIDEO) {
            return "video";
        }
        throw new IllegalArgumentException("Unsupported media type for Cloudinary deletion: " + mediaType);
    }
}