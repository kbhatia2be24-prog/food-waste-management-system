package com.fwms.analytics;

import java.time.LocalDate;

/**
 * The date range a dashboard is asking about. The client sends start and end on the screens that
 * have a date picker and sends nothing on the ones that do not, so each window has a sensible
 * default rather than returning an empty chart.
 */
public final class AnalyticsWindow {

    /** The default for the screens with a date picker: the last calendar month of activity. */
    public static final int DEFAULT_DAYS = 30;

    /** Long enough for a year of monthly bars. */
    public static final int TREND_DAYS = 365;

    /** Ratings accumulate slowly, so menu advice looks back further than the waste charts. */
    public static final int ADVICE_DAYS = 90;

    private AnalyticsWindow() {
    }

    public static LocalDate from(LocalDate start, int defaultDays) {
        return start != null ? start : LocalDate.now().minusDays(defaultDays - 1L);
    }

    public static LocalDate to(LocalDate end) {
        return end != null ? end : LocalDate.now();
    }
}
