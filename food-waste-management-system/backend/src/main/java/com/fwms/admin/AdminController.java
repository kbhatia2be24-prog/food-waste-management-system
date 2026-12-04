package com.fwms.admin;

import com.fwms.admin.AdminDtos.CreateMessRequest;
import com.fwms.admin.AdminDtos.CreateStudentRequest;
import com.fwms.admin.AdminDtos.MessDto;
import com.fwms.admin.AdminDtos.StudentDto;
import com.fwms.admin.AdminDtos.SystemHealthDto;
import com.fwms.admin.AdminDtos.UpdateMessRequest;
import com.fwms.admin.AdminDtos.UpdateStudentRequest;
import com.fwms.analytics.AnalyticsDtos.AdminOverviewDto;
import com.fwms.analytics.AnalyticsDtos.AttendancePoint;
import com.fwms.analytics.AnalyticsDtos.ImpactDto;
import com.fwms.analytics.AnalyticsDtos.MessOverviewDto;
import com.fwms.analytics.AnalyticsDtos.MonthlyTrendPoint;
import com.fwms.analytics.AnalyticsService;
import com.fwms.analytics.AnalyticsWindow;
import com.fwms.analytics.AnomalyService;
import com.fwms.audit.AuditDtos.AuditEntryDto;
import com.fwms.audit.AuditService;
import com.fwms.auth.AuthenticatedUser;
import com.fwms.auth.MessScope;
import com.fwms.common.BusinessRuleException;
import com.fwms.donation.DonationDtos.DonationDto;
import com.fwms.donation.DonationDtos.UpdateStatusRequest;
import com.fwms.donation.DonationService;
import com.fwms.mess.Mess;
import com.fwms.mess.MessRepository;
import com.fwms.prediction.MlClient;
import com.fwms.prediction.PredictionDtos.AnomalyDto;
import com.fwms.prediction.PredictionDtos.ForecastCellDto;
import com.fwms.prediction.PredictionDtos.PredictionDto;
import com.fwms.prediction.PredictionRepository;
import com.fwms.prediction.PredictionService;
import com.fwms.meal.Meal;
import com.fwms.meal.MealRepository;
import com.fwms.user.User;
import com.fwms.user.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The administrator's view: every mess at once, the registers, the model and the audit trail. */
@Tag(name = "Admin", description = "Cross-mess reporting, registers, the model and the audit log.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private static final int DEFAULT_FORECAST_DAYS = 7;

    private static final int RECENT_PREDICTIONS = 50;

    private static final int DEFAULT_AUDIT_LIMIT = 200;

    private final AdminService adminService;
    private final AnalyticsService analytics;
    private final AnomalyService anomalies;
    private final AuditService audit;
    private final ReportService reports;
    private final DonationService donationService;
    private final PredictionService predictionService;
    private final PredictionRepository predictions;
    private final MealRepository meals;
    private final MessRepository messes;
    private final UserRepository users;
    private final MlClient mlClient;
    private final MessScope messScope;

    public AdminController(AdminService adminService,
                           AnalyticsService analytics,
                           AnomalyService anomalies,
                           AuditService audit,
                           ReportService reports,
                           DonationService donationService,
                           PredictionService predictionService,
                           PredictionRepository predictions,
                           MealRepository meals,
                           MessRepository messes,
                           UserRepository users,
                           MlClient mlClient,
                           MessScope messScope) {
        this.adminService = adminService;
        this.analytics = analytics;
        this.anomalies = anomalies;
        this.audit = audit;
        this.reports = reports;
        this.donationService = donationService;
        this.predictionService = predictionService;
        this.predictions = predictions;
        this.meals = meals;
        this.messes = messes;
        this.users = users;
        this.mlClient = mlClient;
        this.messScope = messScope;
    }

    // ---- The cross-mess overview ----

    @Operation(summary = "Every mess's figures, the combined total, the impact so far and the league table")
    @GetMapping("/overview")
    public AdminOverviewDto overview(@RequestParam(required = false) Long messId,
                                     @RequestParam(required = false)
                                     @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
                                     @RequestParam(required = false)
                                     @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        LocalDate from = AnalyticsWindow.from(start, AnalyticsWindow.DEFAULT_DAYS);
        LocalDate to = AnalyticsWindow.to(end);
        // No mess named means the whole campus; one named narrows every block below to it, so the
        // dashboard answers the mess selector rather than ignoring it.
        List<Mess> all = messId == null
                ? messes.findAll()
                : messes.findById(messId).map(List::of).orElseGet(List::of);
        List<Long> messIds = all.stream().map(Mess::getId).toList();

        // Years of meals, read once. Each mess's impact is then filtered out of it in memory; asking
        // per mess instead made this endpoint re-read the whole history once for every card on screen.
        AnalyticsService.History history = analytics.history(messIds);

        List<MessOverviewDto> perMess = new ArrayList<>(all.size());
        for (Mess mess : all) {
            perMess.add(new MessOverviewDto(mess.getId(), mess.getName(),
                    analytics.overview(List.of(mess.getId()), from, to,
                            analytics.impactOf(history, mess.getId()))));
        }
        ImpactDto impact = analytics.impactOf(history);
        List<PredictionDto> recent = (messId == null
                ? predictions.findRecent(PageRequest.of(0, RECENT_PREDICTIONS))
                : predictions.findRecentForMess(messId, PageRequest.of(0, RECENT_PREDICTIONS)))
                .stream()
                .map(predictionService::toDto)
                .toList();

        return new AdminOverviewDto(
                perMess,
                analytics.overview(messIds, from, to, impact),
                recent,
                impact,
                analytics.leaderboard());
    }

    @Operation(summary = "Waste and its cost by month, across every mess")
    @GetMapping("/analytics/monthly-trend")
    public List<MonthlyTrendPoint> monthlyTrend(@RequestParam(required = false) Long messId) {
        return analytics.monthlyTrend(messId == null ? allMessIds() : List.of(messId),
                AnalyticsWindow.from(null, AnalyticsWindow.TREND_DAYS),
                AnalyticsWindow.to(null));
    }

    @Operation(summary = "Forecast attendance against what turned up, across every mess")
    @GetMapping("/analytics/predicted-vs-actual")
    public List<AttendancePoint> predictedVsActual(@RequestParam(required = false) Long messId,
                                                   @RequestParam(required = false) Integer days) {
        int horizon = days == null || days < 1 ? AnalyticsWindow.DEFAULT_DAYS : Math.min(days, 365);
        return analytics.predictedVsActual(messId == null ? allMessIds() : List.of(messId),
                AnalyticsWindow.from(null, horizon), AnalyticsWindow.to(null));
    }

    // ---- Registers ----

    @Operation(summary = "Every mess")
    @GetMapping("/messes")
    public List<MessDto> messes() {
        return adminService.messes();
    }

    @Operation(summary = "Add a mess")
    @PostMapping("/messes")
    public MessDto createMess(@AuthenticationPrincipal AuthenticatedUser principal,
                              @RequestBody CreateMessRequest request) {
        MessDto created = adminService.createMess(request);
        audit.record(actor(principal), "CREATE_MESS", "Mess", created.id(), created.name());
        return created;
    }

    @Operation(summary = "Change a mess's details")
    @PutMapping("/messes/{messId}")
    public MessDto updateMess(@AuthenticationPrincipal AuthenticatedUser principal,
                              @PathVariable Long messId,
                              @RequestBody UpdateMessRequest request) {
        MessDto updated = adminService.updateMess(messId, request);
        audit.record(actor(principal), "UPDATE_MESS", "Mess", messId, updated.name());
        return updated;
    }

    @Operation(summary = "Every student, or only one mess's")
    @GetMapping("/students")
    public List<StudentDto> students(@RequestParam(required = false) Long messId) {
        List<StudentDto> rows = adminService.students();
        return messId == null ? rows : rows.stream().filter(row -> messId.equals(row.messId())).toList();
    }

    @Operation(summary = "Enrol a student")
    @PostMapping("/students")
    public StudentDto createStudent(@AuthenticationPrincipal AuthenticatedUser principal,
                                    @RequestBody CreateStudentRequest request) {
        StudentDto created = adminService.createStudent(request);
        // The roll number identifies the student in the log; the password never appears in it.
        audit.record(actor(principal), "CREATE_STUDENT", "Student", created.studentId(),
                created.rollNumber());
        return created;
    }

    @Operation(summary = "Reassign or deactivate a student")
    @PutMapping("/students/{studentId}")
    public StudentDto updateStudent(@AuthenticationPrincipal AuthenticatedUser principal,
                                    @PathVariable Long studentId,
                                    @RequestBody UpdateStudentRequest request) {
        StudentDto updated = adminService.updateStudent(studentId, request);
        audit.record(actor(principal), "UPDATE_STUDENT", "Student", studentId,
                "mess=" + updated.messId() + ", active=" + updated.active());
        return updated;
    }

    // ---- Forecasts across messes ----

    @Operation(summary = "The forecasts most recently requested anywhere")
    @GetMapping("/predictions")
    public List<PredictionDto> predictions(@RequestParam(required = false) Long messId,
                                           @RequestParam(required = false) String risk,
                                           @RequestParam(required = false) String source,
                                           @RequestParam(required = false)
                                           @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                                           LocalDate date) {
        List<PredictionDto> rows = (messId == null
                ? predictions.findRecent(PageRequest.of(0, 500))
                : predictions.findRecentForMess(messId, PageRequest.of(0, 500)))
                .stream()
                .map(predictionService::toDto)
                .toList();
        return rows.stream()
                .filter(row -> risk == null || risk.isBlank() || risk.equalsIgnoreCase(row.risk()))
                .filter(row -> source == null || source.isBlank()
                        || source.equalsIgnoreCase(row.source()))
                .filter(row -> date == null || date.toString().equals(row.mealDate()))
                .toList();
    }

    @Operation(summary = "The forecast grid for one mess, or for all of them")
    @GetMapping("/forecast")
    public List<ForecastCellDto> forecast(@RequestParam(required = false) Long messId,
                                          @RequestParam(required = false) Integer days) {
        int horizon = days == null || days < 1 ? DEFAULT_FORECAST_DAYS : Math.min(days, 30);
        LocalDate today = LocalDate.now();
        List<Meal> window = new ArrayList<>();
        for (Long id : messId == null ? allMessIds() : List.of(messId)) {
            window.addAll(meals.findWindowWithMess(id, today, today.plusDays(horizon - 1L)));
        }
        return predictionService.forecast(window);
    }

    @Operation(summary = "Meals that wasted far more than their mess and slot usually does")
    @GetMapping("/anomalies")
    public List<AnomalyDto> anomalies(@RequestParam(required = false) Long messId,
                                      @RequestParam(required = false)
                                      @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
                                      @RequestParam(required = false)
                                      @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        return anomalies.detect(messId == null ? allMessIds() : List.of(messId),
                AnalyticsWindow.from(start, AnalyticsWindow.ADVICE_DAYS),
                AnalyticsWindow.to(end));
    }

    // ---- The model ----

    @Operation(summary = "The model service's own training metrics")
    @GetMapping("/ml/metrics")
    public Map<String, Object> mlMetrics() {
        return mlClient.metrics().orElseGet(AdminController::modelUnavailable);
    }

    @Operation(summary = "Ask the model service to retrain")
    @PostMapping("/ml/retrain")
    public Map<String, Object> retrain(@AuthenticationPrincipal AuthenticatedUser principal) {
        Map<String, Object> metrics = mlClient.retrain().orElseThrow(() -> new BusinessRuleException(
                "The prediction service did not answer, so nothing was retrained. "
                        + "Forecasts continue to use the rule-based estimate."));
        audit.record(actor(principal), "RETRAIN_MODEL", "Model", null,
                String.valueOf(metrics.get("trained_at")));
        return metrics;
    }

    @Operation(summary = "Whether the services are up, how fast they answer and how much data there is")
    @GetMapping("/system-health")
    public SystemHealthDto systemHealth() {
        return adminService.systemHealth();
    }

    // ---- The audit trail ----

    @Operation(summary = "What has been done in the system, newest first")
    @GetMapping("/audit-log")
    public List<AuditEntryDto> auditLog(@RequestParam(required = false) String action,
                                        @RequestParam(required = false) String entity,
                                        @RequestParam(required = false) String role,
                                        @RequestParam(required = false) Integer limit) {
        return audit.recent(action, entity, role, limit == null ? DEFAULT_AUDIT_LIMIT : limit);
    }

    // ---- Donations and reports ----

    @Operation(summary = "Every mess's surplus-food offers, or only one mess's")
    @GetMapping("/donations")
    public List<DonationDto> donations(@RequestParam(required = false) Long messId) {
        List<DonationDto> rows = donationService.all();
        return messId == null ? rows : rows.stream().filter(row -> messId.equals(row.messId())).toList();
    }

    @Operation(summary = "Move any mess's donation to its next stage")
    @PatchMapping("/donations/{donationId}/status")
    public DonationDto updateDonation(@AuthenticationPrincipal AuthenticatedUser principal,
                                      @PathVariable Long donationId,
                                      @RequestBody UpdateStatusRequest request) {
        // An admin is not scoped to a mess, so no mess id is passed to check against.
        DonationDto updated = donationService.updateStatus(donationId, null, request);
        audit.record(actor(principal), "UPDATE_DONATION", "Donation", donationId, updated.status());
        return updated;
    }

    @Operation(summary = "The operational or financial report as a CSV file")
    @GetMapping(value = "/reports/{kind}.csv", produces = "text/csv")
    public ResponseEntity<byte[]> report(@AuthenticationPrincipal AuthenticatedUser principal,
                                         @PathVariable String kind,
                                         @RequestParam(required = false) Long messId,
                                         @RequestParam(required = false)
                                         @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
                                         @RequestParam(required = false)
                                         @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        LocalDate from = AnalyticsWindow.from(start, AnalyticsWindow.DEFAULT_DAYS);
        LocalDate to = AnalyticsWindow.to(end);
        byte[] csv = reports.csv(kind, messScope.visible(principal, messId), from, to)
                .getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + kind + "-report-" + from + "-to-" + to + ".csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv);
    }

    /**
     * What the metrics page shows while the model service is unreachable or has never trained. The
     * shape matches the service's own so the page renders dashes instead of failing.
     */
    private static Map<String, Object> modelUnavailable() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("trained_at", null);
        body.put("training_rows", 0);
        body.put("attendance_within_5pct_percent", null);
        body.put("targets", Map.of());
        body.put("training_history", List.of());
        body.put("message", "The prediction service is not reachable, so no model metrics are "
                + "available. Forecasts are using the rule-based estimate.");
        return body;
    }

    private List<Long> allMessIds() {
        return messes.findAll().stream().map(Mess::getId).toList();
    }

    private User actor(AuthenticatedUser principal) {
        return principal == null ? null : users.findById(principal.id()).orElse(null);
    }
}
