package com.platform.backend.modules.events.infrastructure.scheduling;

import com.platform.backend.modules.events.application.iservices.IEventsService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Moves the events along as their dates go by (upcoming → active → finished), so nobody has to edit an event to say it
 * has started or ended. It also runs once at startup, which catches up on whatever changed while the backend was down.
 * Idempotent: an event already in the state its dates say is not touched.
 */
@Component
@RequiredArgsConstructor
public class EventStatusJob {

    private static final Logger log = LoggerFactory.getLogger(EventStatusJob.class);

    private final IEventsService eventsService;

    @Scheduled(fixedDelayString = "${app.events.status-refresh-interval-ms:3600000}")
    public void advanceEventStatuses() {
        int moved = eventsService.advanceStatuses();
        if (moved > 0) {
            log.info("Moved {} event(s) to the state their dates say", moved);
        }
    }
}
