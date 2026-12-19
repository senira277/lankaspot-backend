package com.lankaspot.server.event.consumer;

import com.lankaspot.server.event.model.deleteRemovalRequiredAssets.DeleteRemovalRequiredAssetsEvent;
import com.lankaspot.server.scheduler.service.deleteRemovalRequiredAssets.DeleteAssetsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class DeleteRemovalRequiredAssetsConsumer {
    private final DeleteAssetsService deleteAssetsService;

    public void consume(DeleteRemovalRequiredAssetsEvent event) {
        deleteAssetsService.deleteRemovalRequiredAssets(event.body() == null ? null : event.body().schedulerName(), event.body() == null ? 0L : event.body().lastProcessedQuoteId());

        log.info("Consumed delete removal required assets event eventId={} scheduler={}",
                event.id(), event.body() == null ? null : event.body().schedulerName());
    }
}
