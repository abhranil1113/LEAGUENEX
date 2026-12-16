package com.leaguenex.common.lookup;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.lookup.LookupDtos.CountryResponse;
import com.leaguenex.common.lookup.LookupDtos.EnumLookupResponse;
import com.leaguenex.common.lookup.LookupDtos.EnumValueResponse;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class LookupService {

    private static final Map<String, List<String>> DOMAIN_ENUMS = Map.ofEntries(
            Map.entry("status", List.of("ACTIVE", "INACTIVE", "PENDING", "SUSPENDED", "ARCHIVED")),
            Map.entry("user_status", List.of("ACTIVE", "PENDING", "SUSPENDED", "DEACTIVATED")),
            Map.entry("organization_type", List.of("SPORTS_ORGANIZATION", "FEDERATION", "LEAGUE_OPERATOR", "ACADEMY", "OTHER")),
            Map.entry("organization_status", List.of("ACTIVE", "SUSPENDED", "ARCHIVED")),
            Map.entry("membership_status", List.of("INVITED", "ACTIVE", "SUSPENDED", "ENDED")),
            Map.entry("league_status", List.of("DRAFT", "ACTIVE", "PAUSED", "COMPLETED", "ARCHIVED")),
            Map.entry("season_status", List.of("PLANNED", "REGISTRATION_OPEN", "IN_PROGRESS", "COMPLETED", "CANCELLED")),
            Map.entry("league_member_type", List.of("STAFF", "ADMINISTRATOR", "OFFICIAL", "OTHER")),
            Map.entry("club_status", List.of("ACTIVE", "SUSPENDED", "INACTIVE", "ARCHIVED")),
            Map.entry("team_status", List.of("ACTIVE", "INACTIVE", "SUSPENDED", "ARCHIVED")),
            Map.entry("gender_category", List.of("OPEN", "MEN", "WOMEN", "MIXED")),
            Map.entry("team_membership_type", List.of("COACH", "MANAGER", "ANALYST", "MEDICAL_STAFF", "OTHER")),
            Map.entry("gender", List.of("MALE", "FEMALE", "NON_BINARY", "UNSPECIFIED")),
            Map.entry("athlete_status", List.of("ACTIVE", "INACTIVE", "SUSPENDED", "RETIRED")),
            Map.entry("dominant_side", List.of("LEFT", "RIGHT", "BOTH", "NOT_APPLICABLE")),
            Map.entry("verification_status", List.of("PENDING", "VERIFIED", "REJECTED", "EXPIRED")),
            Map.entry("competition_type", List.of("LEAGUE", "CUP", "TOURNAMENT", "FRIENDLY", "CHAMPIONSHIP")),
            Map.entry("competition_format", List.of("ROUND_ROBIN", "KNOCKOUT", "GROUP_AND_KNOCKOUT", "BEST_OF_SERIES", "CUSTOM")),
            Map.entry("format_type", List.of("ROUND_ROBIN", "KNOCKOUT", "GROUP_AND_KNOCKOUT", "BEST_OF_SERIES", "CUSTOM")),
            Map.entry("competition_status", List.of("DRAFT", "REGISTRATION_OPEN", "SCHEDULED", "IN_PROGRESS", "COMPLETED", "CANCELLED")),
            Map.entry("stage_type", List.of("LEAGUE", "GROUP", "ROUND_OF_32", "ROUND_OF_16", "QUARTER_FINAL", "SEMI_FINAL", "FINAL", "PLACEMENT", "CUSTOM")),
            Map.entry("stage_status", List.of("PENDING", "IN_PROGRESS", "COMPLETED", "CANCELLED")),
            Map.entry("registration_status", List.of("PENDING", "APPROVED", "REJECTED", "WITHDRAWN", "EXPIRED")),
            Map.entry("contract_status", List.of("DRAFT", "ACTIVE", "EXPIRED", "TERMINATED", "VOID")),
            Map.entry("transfer_type", List.of("PERMANENT", "LOAN", "FREE_AGENT", "EMERGENCY")),
            Map.entry("transfer_status", List.of("REQUESTED", "UNDER_REVIEW", "APPROVED", "REJECTED", "CANCELLED", "COMPLETED")),
            Map.entry("window_type", List.of("PERMANENT", "LOAN", "EMERGENCY", "FREE_AGENT")),
            Map.entry("venue_status", List.of("ACTIVE", "MAINTENANCE", "INACTIVE")),
            Map.entry("venue_availability_status", List.of("AVAILABLE", "BLOCKED", "MAINTENANCE")),
            Map.entry("fixture_status", List.of("DRAFT", "SCHEDULED", "CONFIRMED", "POSTPONED", "CANCELLED", "IN_PROGRESS", "COMPLETED")),
            Map.entry("official_assignment_status", List.of("ASSIGNED", "ACCEPTED", "DECLINED", "REPLACED")),
            Map.entry("match_status", List.of("NOT_STARTED", "IN_PROGRESS", "HALFTIME", "SUSPENDED", "COMPLETED", "ABANDONED", "VOID")),
            Map.entry("lineup_role", List.of("STARTER", "SUBSTITUTE", "RESERVE")),
            Map.entry("result_type", List.of("HOME_WIN", "AWAY_WIN", "DRAW", "TIE", "NO_RESULT", "ABANDONED", "FORFEIT")),
            Map.entry("reconciliation_status", List.of("PENDING", "MATCHED", "MISMATCH", "SKIPPED", "MANUAL_REVIEW")),
            Map.entry("subject_type", List.of("ATHLETE", "TEAM", "CLUB")),
            Map.entry("disciplinary_status", List.of("OPEN", "UNDER_INVESTIGATION", "DECIDED", "APPEALED", "CLOSED", "DISMISSED")),
            Map.entry("disciplinary_action_type", List.of("WARNING", "FINE", "SUSPENSION", "POINTS_DEDUCTION", "DISQUALIFICATION", "OTHER")),
            Map.entry("appeal_status", List.of("SUBMITTED", "UNDER_REVIEW", "UPHELD", "PARTIALLY_UPHELD", "OVERTURNED", "WITHDRAWN")),
            Map.entry("report_type", List.of("PRE_MATCH", "POST_MATCH", "INCIDENT", "ABANDONMENT")),
            Map.entry("notification_channel", List.of("EMAIL", "SMS", "PUSH", "IN_APP", "WEBHOOK")),
            Map.entry("notification_delivery_status", List.of("PENDING", "SENT", "DELIVERED", "FAILED", "BOUNCED")),
            Map.entry("announcement_priority", List.of("LOW", "NORMAL", "HIGH", "URGENT")),
            Map.entry("outbox_status", List.of("PENDING", "PROCESSING", "PUBLISHED", "FAILED")),
            Map.entry("virus_scan_status", List.of("PENDING", "CLEAN", "INFECTED", "SKIPPED")),
            Map.entry("theme", List.of("LIGHT", "DARK", "SYSTEM"))
    );

    private static final List<CountryResponse> ISO_COUNTRIES = Arrays.stream(Locale.getISOCountries())
            .map(code -> new CountryResponse(code, Locale.of("", code).getDisplayCountry(Locale.ENGLISH)))
            .sorted(Comparator.comparing(CountryResponse::name))
            .toList();

    public EnumLookupResponse getEnumValues(String enumType) {
        if (enumType == null || enumType.isBlank()) {
            throw new BusinessRuleException("enumType must not be blank");
        }
        String normalized = enumType.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        List<String> codes = DOMAIN_ENUMS.get(normalized);
        if (codes == null) {
            throw new ResourceNotFoundException("Unsupported enum type: " + enumType);
        }
        List<EnumValueResponse> values = codes.stream()
                .map(code -> new EnumValueResponse(code, toDisplayLabel(code)))
                .toList();
        return new EnumLookupResponse(normalized, values);
    }

    public List<CountryResponse> getCountries() {
        return ISO_COUNTRIES;
    }

    private static String toDisplayLabel(String code) {
        String[] parts = code.split("_");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                sb.append(' ');
            }
            String part = parts[i];
            if (!part.isEmpty()) {
                sb.append(Character.toUpperCase(part.charAt(0)))
                        .append(part.substring(1).toLowerCase(Locale.ROOT));
            }
        }
        return sb.toString();
    }
}
