package com.leaguenex.platform.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.platform.application.PlatformModulesService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform")
@Tag(name = "Platform Modules", description = "Fan engagement, merchandise, media/news, finance, training/academy, logistics, volunteers/referee evaluations, and fantasy sports")
public class PlatformModulesController {

    private final PlatformModulesService service;

    public PlatformModulesController(PlatformModulesService service) {
        this.service = service;
    }

    @GetMapping("/fan/posts")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listFanPosts() {
        return ResponseEntity.ok(ApiResponse.ok(service.listFanPosts()));
    }

    @PostMapping("/fan/posts")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createFanPost(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createFanPost(auth, body)));
    }

    @PostMapping("/fan/likes/{targetType}/{targetId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> toggleLike(
            Authentication auth, @PathVariable String targetType, @PathVariable UUID targetId) {
        return ResponseEntity.ok(ApiResponse.ok(service.toggleFanLike(auth, targetType, targetId)));
    }

    @GetMapping("/fan/polls")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listFanPolls() {
        return ResponseEntity.ok(ApiResponse.ok(service.listFanPolls()));
    }

    @PostMapping("/fan/polls/{pollId}/vote")
    public ResponseEntity<ApiResponse<Map<String, Object>>> votePoll(
            Authentication auth, @PathVariable UUID pollId, @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.voteFanPoll(auth, pollId, body.get("option"))));
    }

    @GetMapping("/merch/products")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listProducts() {
        return ResponseEntity.ok(ApiResponse.ok(service.listProducts()));
    }

    @PostMapping("/merch/products")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createProduct(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createProduct(auth, body)));
    }

    @PostMapping("/merch/orders")
    public ResponseEntity<ApiResponse<Map<String, Object>>> placeMerchOrder(
            Authentication auth, @RequestBody Map<String, Object> body) {
        UUID variantId = UUID.fromString(String.valueOf(body.get("variantId")));
        int qty = ((Number) body.get("quantity")).intValue();
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.placeMerchOrder(auth, variantId, qty)));
    }

    @GetMapping("/news")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listNews() {
        return ResponseEntity.ok(ApiResponse.ok(service.listNewsArticles()));
    }

    @PostMapping("/news")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE') or hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createNews(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createNewsArticle(auth, body)));
    }

    @GetMapping("/finance/budgets")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listBudgets() {
        return ResponseEntity.ok(ApiResponse.ok(service.listBudgets()));
    }

    @PostMapping("/finance/budgets")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createBudget(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createBudget(auth, body)));
    }

    @GetMapping("/finance/expenses")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasAuthority('CLUB_WRITE')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listExpenses() {
        return ResponseEntity.ok(ApiResponse.ok(service.listExpenses()));
    }

    @PostMapping("/finance/expenses")
    @PreAuthorize("hasAuthority('CLUB_WRITE') or hasAuthority('LEAGUE_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitExpense(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.submitExpense(auth, body)));
    }

    @GetMapping("/training/teams/{teamId}/sessions")
    @PreAuthorize("hasAuthority('TEAM_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listTrainingSessions(@PathVariable UUID teamId) {
        return ResponseEntity.ok(ApiResponse.ok(service.listTrainingSessions(teamId)));
    }

    @PostMapping("/training/sessions")
    @PreAuthorize("hasAuthority('TEAM_WRITE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createTrainingSession(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createTrainingSession(auth, body)));
    }

    @GetMapping("/academy/programs")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listAcademyPrograms() {
        return ResponseEntity.ok(ApiResponse.ok(service.listAcademyPrograms()));
    }

    @GetMapping("/equipment")
    @PreAuthorize("hasAuthority('CLUB_READ') or hasAuthority('TEAM_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listEquipment() {
        return ResponseEntity.ok(ApiResponse.ok(service.listEquipmentItems()));
    }

    @GetMapping("/travel/teams/{teamId}")
    @PreAuthorize("hasAuthority('TEAM_READ')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listTravel(@PathVariable UUID teamId) {
        return ResponseEntity.ok(ApiResponse.ok(service.listTravelPlans(teamId)));
    }

    @GetMapping("/volunteers")
    @PreAuthorize("hasAuthority('LEAGUE_READ') or hasAuthority('COMPETITION_MANAGE')")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listVolunteers() {
        return ResponseEntity.ok(ApiResponse.ok(service.listVolunteers()));
    }

    @PostMapping("/matches/{matchId}/referee-evaluations")
    @PreAuthorize("hasAuthority('MATCH_WRITE') or hasAuthority('COMPETITION_MANAGE')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitRefereeEvaluation(
            Authentication auth, @PathVariable UUID matchId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.submitRefereeEvaluation(auth, matchId, body)));
    }

    @GetMapping("/fantasy/leagues")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listFantasyLeagues() {
        return ResponseEntity.ok(ApiResponse.ok(service.listFantasyLeagues()));
    }

    @PostMapping("/fantasy/leagues")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createFantasyLeague(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createFantasyLeague(auth, body)));
    }

    @GetMapping("/fantasy/leagues/{fantasyLeagueId}/leaderboard")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getFantasyLeaderboard(@PathVariable UUID fantasyLeagueId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getFantasyLeaderboard(fantasyLeagueId)));
    }
}
