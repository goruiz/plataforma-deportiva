package com.platform.backend.modules.events.domain.enums;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** Where an event stands as time goes by: forward only, and never out of cancelled. */
class EventStatusTest {

    private static final LocalDate START = LocalDate.of(2026, 6, 10);
    private static final LocalDate END = LocalDate.of(2026, 6, 20);

    // ─── ofDates: what the dates alone say ──────────────────────────────────────

    @Test
    void ofDates_beforeTheStart_isUpcoming() {
        assertThat(EventStatus.ofDates(START, END, START.minusDays(1))).isEqualTo(EventStatus.UPCOMING);
    }

    @Test
    void ofDates_onTheFirstDay_isActive() {
        assertThat(EventStatus.ofDates(START, END, START)).isEqualTo(EventStatus.ACTIVE);
    }

    @Test
    void ofDates_onTheLastDay_isStillActive() {
        assertThat(EventStatus.ofDates(START, END, END)).isEqualTo(EventStatus.ACTIVE);
    }

    @Test
    void ofDates_afterTheLastDay_isFinished() {
        assertThat(EventStatus.ofDates(START, END, END.plusDays(1))).isEqualTo(EventStatus.FINISHED);
    }

    @Test
    void ofDates_withoutDates_isUpcoming() {
        assertThat(EventStatus.ofDates(null, null, START)).isEqualTo(EventStatus.UPCOMING);
    }

    @Test
    void ofDates_withoutAnEndDate_neverFinishes() {
        assertThat(EventStatus.ofDates(START, null, END.plusYears(5))).isEqualTo(EventStatus.ACTIVE);
    }

    // ─── advance: forward only ──────────────────────────────────────────────────

    @Test
    void advance_whenTheDatesAreAheadOfTheStatus_movesForward() {
        assertThat(EventStatus.advance("UPCOMING", START, END, START)).isEqualTo(EventStatus.ACTIVE);
        assertThat(EventStatus.advance("ACTIVE", START, END, END.plusDays(1))).isEqualTo(EventStatus.FINISHED);
        assertThat(EventStatus.advance("UPCOMING", START, END, END.plusDays(1))).isEqualTo(EventStatus.FINISHED);
    }

    @Test
    void advance_whenTheStatusIsAheadOfTheDates_neverGoesBack() {
        // a championship that ended early marks its event finished before its last day
        assertThat(EventStatus.advance("FINISHED", START, END, START)).isEqualTo(EventStatus.FINISHED);
        assertThat(EventStatus.advance("ACTIVE", START, END, START.minusDays(3))).isEqualTo(EventStatus.ACTIVE);
    }

    @Test
    void advance_whenTheEventIsCancelled_staysCancelledWhateverTheDatesSay() {
        assertThat(EventStatus.advance("CANCELLED", START, END, END.plusYears(1))).isEqualTo(EventStatus.CANCELLED);
        assertThat(EventStatus.advance("CANCELLED", START, END, START.minusDays(1))).isEqualTo(EventStatus.CANCELLED);
    }

    @Test
    void advance_whenTheStatusIsMissingOrUnknown_isHealedFromTheDates() {
        assertThat(EventStatus.advance(null, START, END, START)).isEqualTo(EventStatus.ACTIVE);
        assertThat(EventStatus.advance("SOMETHING_ELSE", START, END, START.minusDays(1))).isEqualTo(EventStatus.UPCOMING);
    }

    @Test
    void advance_whenNothingChanges_keepsTheSameStatus() {
        assertThat(EventStatus.advance("ACTIVE", START, END, START.plusDays(2))).isEqualTo(EventStatus.ACTIVE);
        assertThat(EventStatus.advance("UPCOMING", START, END, START.minusDays(2))).isEqualTo(EventStatus.UPCOMING);
    }

    // ─── parse / isValid / isClosed ─────────────────────────────────────────────

    @Test
    void parse_knowsTheFourStatesAndNothingElse() {
        assertThat(EventStatus.parse("UPCOMING")).contains(EventStatus.UPCOMING);
        assertThat(EventStatus.parse("CANCELLED")).contains(EventStatus.CANCELLED);
        assertThat(EventStatus.parse("upcoming")).isEmpty();
        assertThat(EventStatus.parse(null)).isEmpty();
        assertThat(EventStatus.isValid("FINISHED")).isTrue();
        assertThat(EventStatus.isValid("PAUSED")).isFalse();
    }

    @Test
    void isClosed_isTrueOnlyForFinishedAndCancelled() {
        assertThat(EventStatus.FINISHED.isClosed()).isTrue();
        assertThat(EventStatus.CANCELLED.isClosed()).isTrue();
        assertThat(EventStatus.ACTIVE.isClosed()).isFalse();
        assertThat(EventStatus.UPCOMING.isClosed()).isFalse();
    }
}
