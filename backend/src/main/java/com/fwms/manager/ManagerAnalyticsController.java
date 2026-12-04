package com.fwms.manager;

import com.fwms.analytics.AnalyticsDtos.AttendancePoint;
import com.fwms.analytics.AnalyticsDtos.HeatmapCell;
import com.fwms.analytics.AnalyticsDtos.MenuRecommendation;
import com.fwms.analytics.AnalyticsDtos.MonthlyTrendPoint;
import com.fwms.analytics.AnalyticsDtos.OverviewComparisonDto;
import com.fwms.analytics.AnalyticsDtos.OverviewDto;
import com.fwms.analytics.AnalyticsDtos.TopWastedDish;
import com.fwms.analytics.AnalyticsDtos.WasteSplitDto;
import com.fwms.analytics.AnalyticsService;
import com.fwms.analytics.AnalyticsWindow;
import com.fwms.auth.AuthenticatedUser;
import com.fwms.auth.MessScope;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The manager's insight charts. Every figure is scoped to the signed-in manager's own mess. */
@Tag(name = "Manager analytics", description = "Waste trends, forecast accuracy and menu advice for one mess.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/manager/analytics")
@PreAuthorize("hasRole('MESS_MANAGER')")
public class ManagerAnalyticsController {

    private final AnalyticsService analytics;
    private final MessScope messScope;

    public ManagerAnalyticsController(AnalyticsService analytics, MessScope messScope) {
        this.analytics = analytics;
        this.messScope = messScope;
    }

    @Operation(summary = "Prepared, served, wasted and the cost of it, over a date range")
    @GetMapping("/overview")
    public OverviewDto overview(@AuthenticationPrincipal AuthenticatedUser principal,
                                @RequestParam(required = false)
                                @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
                                @RequestParam(required = false)
                                @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        return analytics.overview(mess(principal),
                AnalyticsWindow.from(start, AnalyticsWindow.DEFAULT_DAYS),
                AnalyticsWindow.to(end));
    }

    @Operation(summary = "The same figures against the matching earlier period, plus the impact so far")
    @GetMapping("/overview-comparison")
    public OverviewComparisonDto overviewComparison(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        return analytics.overviewComparison(mess(principal),
                AnalyticsWindow.from(start, AnalyticsWindow.DEFAULT_DAYS),
                AnalyticsWindow.to(end));
    }

    @Operation(summary = "Waste and its cost by month")
    @GetMapping("/monthly-trend")
    public List<MonthlyTrendPoint> monthlyTrend(@AuthenticationPrincipal AuthenticatedUser principal) {
        return analytics.monthlyTrend(mess(principal),
                AnalyticsWindow.from(null, AnalyticsWindow.TREND_DAYS),
                AnalyticsWindow.to(null));
    }

    @Operation(summary = "Forecast attendance against the attendance that turned up")
    @GetMapping("/predicted-vs-actual")
    public List<AttendancePoint> predictedVsActual(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return analytics.predictedVsActual(mess(principal),
                AnalyticsWindow.from(null, AnalyticsWindow.DEFAULT_DAYS),
                AnalyticsWindow.to(null));
    }

    @Operation(summary = "The dishes that get thrown away most")
    @GetMapping("/top-wasted-dishes")
    public List<TopWastedDish> topWastedDishes(@AuthenticationPrincipal AuthenticatedUser principal) {
        return analytics.topWastedDishes(mess(principal),
                AnalyticsWindow.from(null, AnalyticsWindow.DEFAULT_DAYS),
                AnalyticsWindow.to(null));
    }

    @Operation(summary = "Kitchen leftover against plate waste")
    @GetMapping("/waste-split")
    public WasteSplitDto wasteSplit(@AuthenticationPrincipal AuthenticatedUser principal,
                                    @RequestParam(required = false)
                                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
                                    @RequestParam(required = false)
                                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        return analytics.wasteSplit(mess(principal),
                AnalyticsWindow.from(start, AnalyticsWindow.DEFAULT_DAYS),
                AnalyticsWindow.to(end));
    }

    @Operation(summary = "Average waste by weekday and meal")
    @GetMapping("/heatmap")
    public List<HeatmapCell> heatmap(@AuthenticationPrincipal AuthenticatedUser principal,
                                     @RequestParam(required = false)
                                     @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
                                     @RequestParam(required = false)
                                     @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        return analytics.heatmap(mess(principal),
                AnalyticsWindow.from(start, AnalyticsWindow.DEFAULT_DAYS),
                AnalyticsWindow.to(end));
    }

    @Operation(summary = "Dishes worth keeping, reducing or dropping")
    @GetMapping("/recommendations")
    public List<MenuRecommendation> recommendations(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return analytics.recommendations(mess(principal),
                AnalyticsWindow.from(null, AnalyticsWindow.ADVICE_DAYS),
                AnalyticsWindow.to(null));
    }

    private List<Long> mess(AuthenticatedUser principal) {
        return List.of(messScope.requireOwnMess(principal));
    }
}
