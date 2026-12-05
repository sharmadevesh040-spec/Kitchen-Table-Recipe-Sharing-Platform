package com.kitchentable.activity;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@Component
public class TimeFormatting {

    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private final ZoneId zoneId;

    public TimeFormatting(ZoneId appZoneId) {
        this.zoneId = appZoneId;
    }

    public String dateTime(Instant instant) {
        if (instant == null) {
            return "";
        }
        return DATE_TIME_FMT.format(instant.atZone(zoneId));
    }

    public String date(Instant instant) {
        if (instant == null) {
            return "";
        }
        return DATE_FMT.format(instant.atZone(zoneId));
    }
}
