package com.leaguenex.scheduler.application;

import java.sql.Time;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Renders notification templates using the recipient's configured IANA timezone
 * (handling daylight-saving transitions) and evaluates quiet-hour windows.
 */
@Component
public class NotificationTemplateRenderer {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm z");

    public RenderedNotification render(
            String titleTemplate,
            String bodyTemplate,
            String deepLinkTemplate,
            Instant eventStartAtUtc,
            String timezoneId,
            String reminderOffsetLabel,
            String recipientName,
            Map<String, Object> variables) {
        ZoneId zone = safeZone(timezoneId);
        ZonedDateTime localTime = eventStartAtUtc.atZone(zone);

        String eventDate = DATE_FMT.format(localTime);
        String eventTime = TIME_FMT.format(localTime);
        String eventTitle = str(variables.getOrDefault("eventTitle", "Scheduled Event"));
        String venue = str(variables.getOrDefault("venue", "TBD"));
        String homeTeam = str(variables.getOrDefault("homeTeam", "Home Team"));
        String awayTeam = str(variables.getOrDefault("awayTeam", "Away Team"));

        String title = replaceTokens(titleTemplate, eventTitle, eventDate, eventTime, venue,
                reminderOffsetLabel, recipientName, homeTeam, awayTeam);
        String body = replaceTokens(bodyTemplate, eventTitle, eventDate, eventTime, venue,
                reminderOffsetLabel, recipientName, homeTeam, awayTeam);
        String deepLink = replaceTokens(deepLinkTemplate, eventTitle, eventDate, eventTime, venue,
                reminderOffsetLabel, recipientName, homeTeam, awayTeam);

        return new RenderedNotification(title, body, deepLink);
    }

    public boolean isWithinQuietHours(Instant nowUtc, String timezoneId, Time quietStart, Time quietEnd) {
        if (quietStart == null || quietEnd == null) {
            return false;
        }
        ZoneId zone = safeZone(timezoneId);
        LocalTime nowLocal = nowUtc.atZone(zone).toLocalTime();
        LocalTime start = quietStart.toLocalTime();
        LocalTime end = quietEnd.toLocalTime();
        if (start.equals(end)) {
            return false;
        }
        if (start.isBefore(end)) {
            return !nowLocal.isBefore(start) && nowLocal.isBefore(end);
        }
        // Overnight quiet window (e.g., 22:00 -> 07:00)
        return !nowLocal.isBefore(start) || nowLocal.isBefore(end);
    }

    public ZoneId safeZone(String timezoneId) {
        if (timezoneId == null || timezoneId.isBlank()) {
            return ZoneId.of("UTC");
        }
        try {
            return ZoneId.of(timezoneId.trim());
        } catch (Exception ex) {
            return ZoneId.of("UTC");
        }
    }

    private String replaceTokens(
            String template,
            String eventTitle,
            String eventDate,
            String eventTime,
            String venue,
            String reminderOffset,
            String recipientName,
            String homeTeam,
            String awayTeam) {
        if (template == null) return "";
        return template
                .replace("{eventTitle}", eventTitle)
                .replace("{eventDate}", eventDate)
                .replace("{eventTime}", eventTime)
                .replace("{venue}", venue)
                .replace("{reminderOffset}", reminderOffset != null ? reminderOffset : "")
                .replace("{recipientName}", recipientName != null && !recipientName.isBlank() ? recipientName : "Member")
                .replace("{homeTeam}", homeTeam)
                .replace("{awayTeam}", awayTeam);
    }

    private String str(Object v) {
        return v != null ? String.valueOf(v) : "";
    }

    public record RenderedNotification(String title, String message, String deepLink) {}
}
