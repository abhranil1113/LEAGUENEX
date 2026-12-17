package com.leaguenex.infrastructure.kafka.topic;

import java.util.Map;

public final class KafkaTopicRegistry {

    public static final String LEAGUE_EVENTS = "leaguenex.league.events";
    public static final String COMPETITION_EVENTS = "leaguenex.competition.events";
    public static final String MATCH_EVENTS = "leaguenex.match.events";
    public static final String STANDINGS_EVENTS = "leaguenex.standings.events";
    public static final String NOTIFICATION_EVENTS = "leaguenex.notification.events";
    public static final String AUDIT_EVENTS = "leaguenex.audit.events";
    public static final String ANALYTICS_EVENTS = "leaguenex.analytics.events";

    private static final Map<String, String> AGGREGATE_TO_TOPIC = Map.of(
            "LEAGUE", LEAGUE_EVENTS,
            "SEASON", LEAGUE_EVENTS,
            "COMPETITION", COMPETITION_EVENTS,
            "MATCH", MATCH_EVENTS,
            "FIXTURE", MATCH_EVENTS,
            "STANDINGS", STANDINGS_EVENTS,
            "NOTIFICATION", NOTIFICATION_EVENTS,
            "AUDIT", AUDIT_EVENTS,
            "ANALYTICS", ANALYTICS_EVENTS
    );

    private KafkaTopicRegistry() {}

    public static String resolveTopic(String aggregateType) {
        if (aggregateType == null) {
            return AUDIT_EVENTS;
        }
        return AGGREGATE_TO_TOPIC.getOrDefault(aggregateType.trim().toUpperCase(), AUDIT_EVENTS);
    }

    public static String dlqTopic(String topic) {
        return topic + ".dlq";
    }
}
