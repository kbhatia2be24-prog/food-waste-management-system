package com.fwms.manager;

import com.fwms.auth.AuthenticatedUser;
import com.fwms.audit.AuditService;
import com.fwms.auth.MessScope;
import com.fwms.common.NotFoundException;
import com.fwms.donation.DonationDtos.CreateDonationRequest;
import com.fwms.donation.DonationDtos.DonationDto;
import com.fwms.donation.DonationDtos.UpdateStatusRequest;
import com.fwms.donation.DonationService;
import com.fwms.inventory.InventoryDtos.AddStockRequest;
import com.fwms.inventory.InventoryDtos.ForecastItem;
import com.fwms.inventory.InventoryDtos.IngredientProjection;
import com.fwms.inventory.InventoryDtos.InventoryDto;
import com.fwms.inventory.InventoryService;
import com.fwms.manager.ManagerDtos.DailyEntryRequest;
import com.fwms.manager.ManagerDtos.DailyEntryResult;
import com.fwms.manager.ManagerDtos.FoodItemOption;
import com.fwms.manager.ManagerDtos.IssueDto;
import com.fwms.manager.ManagerDtos.MenuDto;
import com.fwms.manager.ManagerDtos.MenuImpactRequest;
import com.fwms.manager.ManagerDtos.MenuImpactResponse;
import com.fwms.manager.ManagerDtos.MenuUpdateRequest;
import com.fwms.manager.ManagerDtos.TodayMealDto;
import com.fwms.meal.Meal;
import com.fwms.meal.MealRepository;
import com.fwms.menu.MenuService;
import com.fwms.prediction.PredictionDtos.ForecastCellDto;
import com.fwms.prediction.PredictionDtos.PredictRequestForm;
import com.fwms.prediction.PredictionDtos.PredictionDto;
import com.fwms.prediction.PredictionRepository;
import com.fwms.prediction.PredictionService;
import com.fwms.user.User;
import com.fwms.user.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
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

/**
 * Everything a mess manager does day to day. Every method takes the mess from the signed-in
 * account rather than from the request, so a manager cannot reach another mess's data.
 */
@Tag(name = "Manager", description = "The day board, daily entry, menus, forecasts, stock and donations.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/manager")
@PreAuthorize("hasRole('MESS_MANAGER')")
public class ManagerController {

    /** How far ahead the forecast grid looks when the client does not say. */
    private static final int DEFAULT_FORECAST_DAYS = 7;

    /** Enough recent forecasts to cover a few days of meals in the dashboard. */
    private static final int RECENT_PREDICTIONS = 20;

    private final ManagerBoardService board;
    private final MenuService menuService;
    private final DailyEntryService dailyEntry;
    private final PredictionService predictionService;
    private final PredictionRepository predictions;
    private final InventoryService inventoryService;
    private final DonationService donationService;
    private final MealRepository meals;
    private final UserRepository users;
    private final AuditService audit;
    private final MessScope messScope;

    public ManagerController(ManagerBoardService board,
                             MenuService menuService,
                             DailyEntryService dailyEntry,
                             PredictionService predictionService,
                             PredictionRepository predictions,
                             InventoryService inventoryService,
                             DonationService donationService,
                             MealRepository meals,
                             UserRepository users,
                             AuditService audit,
                             MessScope messScope) {
        this.board = board;
        this.menuService = menuService;
        this.dailyEntry = dailyEntry;
        this.predictionService = predictionService;
        this.predictions = predictions;
        this.inventoryService = inventoryService;
        this.donationService = donationService;
        this.meals = meals;
        this.users = users;
        this.audit = audit;
        this.messScope = messScope;
    }

    // ---- The day board ----

    @Operation(summary = "Today's meals with the next action outstanding on each")
    @GetMapping("/today")
    public List<TodayMealDto> today(@AuthenticationPrincipal AuthenticatedUser principal) {
        return board.board(messScope.requireOwnMess(principal), LocalDate.now());
    }

    @Operation(summary = "Tomorrow's meals and their planned menus")
    @GetMapping("/dashboard/tomorrow")
    public List<MenuDto> tomorrow(@AuthenticationPrincipal AuthenticatedUser principal) {
        return menuService.forDate(messScope.requireOwnMess(principal), LocalDate.now().plusDays(1));
    }

    @Operation(summary = "The meals on one date, with their menus")
    @GetMapping("/meals")
    public List<MenuDto> mealsOn(@AuthenticationPrincipal AuthenticatedUser principal,
                                 @RequestParam(required = false)
                                 @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return menuService.forDate(messScope.requireOwnMess(principal),
                date == null ? LocalDate.now() : date);
    }

    // ---- Menus ----

    @Operation(summary = "The coming week's menus")
    @GetMapping("/menu")
    public List<MenuDto> menu(@AuthenticationPrincipal AuthenticatedUser principal) {
        return menuService.upcoming(messScope.requireOwnMess(principal));
    }

    @Operation(summary = "Replace the dishes planned for a meal")
    @PutMapping("/menu/{mealId}")
    public MenuDto replaceMenu(@AuthenticationPrincipal AuthenticatedUser principal,
                               @PathVariable Long mealId,
                               @RequestBody MenuUpdateRequest request) {
        MenuDto saved = menuService.replace(mealId, messScope.requireOwnMess(principal),
                request.foodItemIds(), principal.id());
        audit.record(actor(principal), "UPDATE_MENU", "Meal", mealId,
                saved.items().stream().map(FoodItemOption::name).collect(Collectors.joining(", ")));
        return saved;
    }

    @Operation(summary = "What a different menu would do to the forecast, without saving it")
    @PostMapping("/menu/{mealId}/impact-preview")
    public MenuImpactResponse impactPreview(@AuthenticationPrincipal AuthenticatedUser principal,
                                            @PathVariable Long mealId,
                                            @RequestBody MenuImpactRequest request) {
        return menuService.impactPreview(mealId, messScope.requireOwnMess(principal),
                request.newFoodItemIds());
    }

    @Operation(summary = "The dish catalogue, with each dish's popularity")
    @GetMapping("/food-items")
    public List<FoodItemOption> foodItems() {
        return menuService.catalogue();
    }

    // ---- The daily entry ----

    @Operation(summary = "Record what was cooked, served and wasted at a meal")
    @PostMapping("/daily-entry")
    public DailyEntryResult submitDailyEntry(@AuthenticationPrincipal AuthenticatedUser principal,
                                             @Valid @RequestBody DailyEntryRequest request) {
        DailyEntryResult result = dailyEntry.submit(request,
                messScope.requireOwnMess(principal), principal.id());
        audit.record(actor(principal), "DAILY_ENTRY", "Meal", result.mealId(),
                String.format("prepared %.2f kg, served %.2f kg, waste %.2f kg",
                        result.preparedKg(), result.servedKg(), result.wasteKg()));
        return result;
    }

    // ---- Forecasts ----

    @Operation(summary = "The forecast grid for the days ahead")
    @GetMapping("/forecast")
    public List<ForecastCellDto> forecast(@AuthenticationPrincipal AuthenticatedUser principal,
                                          @RequestParam(required = false) Integer days) {
        int horizon = days == null || days < 1 ? DEFAULT_FORECAST_DAYS : Math.min(days, 30);
        LocalDate today = LocalDate.now();
        List<Meal> window = meals.findWindowWithMess(messScope.requireOwnMess(principal),
                today, today.plusDays(horizon - 1L));
        return predictionService.forecast(window);
    }

    @Operation(summary = "The forecasts most recently requested for this mess")
    @GetMapping("/predictions/recent")
    public List<PredictionDto> recentPredictions(@AuthenticationPrincipal AuthenticatedUser principal) {
        return predictions
                .findRecentForMess(messScope.requireOwnMess(principal),
                        PageRequest.of(0, RECENT_PREDICTIONS))
                .stream()
                .map(predictionService::toDto)
                .toList();
    }

    @Operation(summary = "Request and store a forecast for a meal")
    @PostMapping("/predictions/request")
    public PredictionDto requestPrediction(@AuthenticationPrincipal AuthenticatedUser principal,
                                           @RequestBody PredictRequestForm request) {
        Meal meal = requireOwnMeal(request.mealId(), messScope.requireOwnMess(principal));
        User requestedBy = users.findById(principal.id()).orElse(null);
        PredictionDto prediction = predictionService.predictAndStore(meal, requestedBy, request);
        audit.record(requestedBy, "REQUEST_PREDICTION", "Meal", meal.getId(),
                prediction.predictedAttendance() + " students, " + prediction.recommendedKg()
                        + " kg recommended, source " + prediction.source());
        return prediction;
    }

    @Operation(summary = "Forecast under hypothetical conditions, without saving anything")
    @PostMapping("/predictions/simulate")
    public PredictionDto simulate(@AuthenticationPrincipal AuthenticatedUser principal,
                                  @RequestBody PredictRequestForm request) {
        Meal meal = requireOwnMeal(request.mealId(), messScope.requireOwnMess(principal));
        return predictionService.simulate(meal, request, null);
    }

    // ---- Stock ----

    @Operation(summary = "Stock on hand")
    @GetMapping("/inventory")
    public List<InventoryDto> inventory(@AuthenticationPrincipal AuthenticatedUser principal) {
        return inventoryService.list(messScope.requireOwnMess(principal));
    }

    @Operation(summary = "What the coming week needs against what is in store")
    @GetMapping("/inventory/forecast")
    public List<ForecastItem> inventoryForecast(@AuthenticationPrincipal AuthenticatedUser principal) {
        return inventoryService.forecast(messScope.requireOwnMess(principal));
    }

    @Operation(summary = "How stock runs down over the coming week")
    @GetMapping("/inventory/projection")
    public List<IngredientProjection> inventoryProjection(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return inventoryService.projection(messScope.requireOwnMess(principal));
    }

    @Operation(summary = "The purchase list as a CSV file")
    @GetMapping(value = "/inventory/purchase-list.csv", produces = "text/csv")
    public ResponseEntity<byte[]> purchaseList(@AuthenticationPrincipal AuthenticatedUser principal) {
        byte[] csv = inventoryService.purchaseListCsv(messScope.requireOwnMess(principal))
                .getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"purchase-list.csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv);
    }

    @Operation(summary = "Add received stock to an ingredient")
    @PostMapping("/inventory/{inventoryId}/add-stock")
    public InventoryDto addStock(@AuthenticationPrincipal AuthenticatedUser principal,
                                 @PathVariable Long inventoryId,
                                 @RequestBody AddStockRequest request) {
        return inventoryService.addStock(messScope.requireOwnMess(principal), inventoryId,
                request.quantity());
    }

    // ---- Donations ----

    @Operation(summary = "This mess's surplus-food offers")
    @GetMapping("/donations")
    public List<DonationDto> donations(@AuthenticationPrincipal AuthenticatedUser principal) {
        return donationService.forMesses(List.of(messScope.requireOwnMess(principal)));
    }

    @Operation(summary = "Report surplus food and notify the NGOs")
    @PostMapping("/donations")
    public DonationDto reportSurplus(@AuthenticationPrincipal AuthenticatedUser principal,
                                     @RequestBody CreateDonationRequest request) {
        DonationDto donation = donationService.report(messScope.requireOwnMess(principal),
                principal.id(), request);
        audit.record(actor(principal), "REPORT_SURPLUS", "Donation", donation.id(),
                donation.quantityKg() + " kg: " + donation.description());
        return donation;
    }

    @Operation(summary = "Move a donation to its next stage")
    @PatchMapping("/donations/{donationId}/status")
    public DonationDto updateDonation(@AuthenticationPrincipal AuthenticatedUser principal,
                                      @PathVariable Long donationId,
                                      @RequestBody UpdateStatusRequest request) {
        DonationDto updated = donationService.updateStatus(donationId,
                messScope.requireOwnMess(principal), request);
        audit.record(actor(principal), "UPDATE_DONATION", "Donation", donationId, updated.status());
        return updated;
    }

    // ---- Student-reported problems ----

    @Operation(summary = "Problems students have reported about this mess's meals")
    @GetMapping("/issues")
    public List<IssueDto> issues(@AuthenticationPrincipal AuthenticatedUser principal) {
        return board.issues(messScope.requireOwnMess(principal));
    }

    @Operation(summary = "Mark a reported problem as dealt with")
    @PatchMapping("/issues/{feedbackId}/resolve")
    public IssueDto resolveIssue(@AuthenticationPrincipal AuthenticatedUser principal,
                                 @PathVariable Long feedbackId) {
        IssueDto resolved = board.resolveIssue(feedbackId, messScope.requireOwnMess(principal));
        audit.record(actor(principal), "RESOLVE_ISSUE", "Feedback", feedbackId, null);
        return resolved;
    }

    private User actor(AuthenticatedUser principal) {
        return principal == null ? null : users.findById(principal.id()).orElse(null);
    }

    private Meal requireOwnMeal(Long mealId, Long messId) {
        Meal meal = meals.findWithMess(mealId)
                .orElseThrow(() -> new NotFoundException("That meal does not exist."));
        if (!meal.getMess().getId().equals(messId)) {
            throw new NotFoundException("That meal does not exist.");
        }
        return meal;
    }
}
