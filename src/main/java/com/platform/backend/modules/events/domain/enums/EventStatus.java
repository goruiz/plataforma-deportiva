package com.platform.backend.modules.events.domain.enums;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Optional;

/**
 * The states an event is shown in. The column stays free text (the panel and the app are the ones that set it), so this
 * names the values the API understands: to filter, to put what is happening first and to move an event along as its
 * dates go by.
 * <p>
 * An event only goes forward: upcoming → active → finished. The dates say where it should be ({@link #ofDates}) and
 * {@link #advance} never takes it back; cancelling is the only state a person chooses and nothing moves an event out of
 * it.
 */
public enum EventStatus {
    ACTIVE(1),
    UPCOMING(0),
    FINISHED(2),
    CANCELLED(3);

    /** How far along the event's life this state is; a higher one is never replaced by a lower one. */
    private final int progress;

    EventStatus(int progress) {
        this.progress = progress;
    }

    public static boolean isValid(String status) {
        return parse(status).isPresent();
    }

    /** The state with that name; empty for a missing or unknown one (the column is free text). */
    public static Optional<EventStatus> parse(String status) {
        return Arrays.stream(values()).filter(known -> known.name().equals(status)).findFirst();
    }

    /** Where the dates alone put an event today: after its last day it is finished, from its first day it is active. */
    public static EventStatus ofDates(LocalDate startDate, LocalDate endDate, LocalDate today) {
        if (endDate != null && today.isAfter(endDate)) {
            return FINISHED;
        }
        if (startDate != null && !today.isBefore(startDate)) {
            return ACTIVE;
        }
        return UPCOMING;
    }

    /**
     * The state an event with {@code currentStatus} should have today: the one its dates say, unless it is already
     * further along or cancelled. A missing or unknown current state counts as not started, so it is healed.
     */
    public static EventStatus advance(String currentStatus, LocalDate startDate, LocalDate endDate, LocalDate today) {
        EventStatus current = parse(currentStatus).orElse(null);
        if (current == CANCELLED) {
            return CANCELLED;
        }
        EventStatus fromDates = ofDates(startDate, endDate, today);
        return current == null || fromDates.progress > current.progress ? fromDates : current;
    }

    /** A finished or cancelled event is over: it takes no more teams and the status job leaves it alone. */
    public boolean isClosed() {
        return this == FINISHED || this == CANCELLED;
    }
}
