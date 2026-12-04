package com.fwms.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Holds the API to the contract the React client depends on.
 *
 * <p>The client calls these paths by hand-written string, so a path renamed on this side does not
 * break a compile - it breaks a page at runtime, which is exactly how the two halves of this
 * project came apart once before. Listing every call the client makes here turns that into a
 * failing build instead.
 *
 * <p>The list is the complete set of request paths in {@code frontend/src}. When the client starts
 * calling something new, add it here and the endpoint will be required to exist.
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Every endpoint the React client calls is mapped")
class ApiSurfaceIntegrationTest {

    /** method + path, exactly as the client asks for it, less the /api prefix the client's base URL adds. */
    private static final List<String> CLIENT_CALLS = List.of(
            "POST /api/auth/login",
            "GET /api/auth/me",

            "GET /api/student/menu",
            "PUT /api/student/meals/{mealId}/attendance",
            "POST /api/student/meals/{mealId}/feedback",
            "GET /api/student/history",
            "GET /api/student/mess-summary",

            "GET /api/notifications",
            "GET /api/notifications/unread-count",
            "PATCH /api/notifications/{id}/read",

            "GET /api/manager/today",
            "GET /api/manager/dashboard/tomorrow",
            "GET /api/manager/meals",
            "GET /api/manager/menu",
            "PUT /api/manager/menu/{mealId}",
            "POST /api/manager/menu/{mealId}/impact-preview",
            "GET /api/manager/food-items",
            "POST /api/manager/daily-entry",
            "GET /api/manager/forecast",
            "GET /api/manager/predictions/recent",
            "POST /api/manager/predictions/request",
            "POST /api/manager/predictions/simulate",
            "GET /api/manager/inventory",
            "GET /api/manager/inventory/forecast",
            "GET /api/manager/inventory/projection",
            "GET /api/manager/inventory/purchase-list.csv",
            "POST /api/manager/inventory/{id}/add-stock",
            "GET /api/manager/donations",
            "POST /api/manager/donations",
            "PATCH /api/manager/donations/{id}/status",
            "GET /api/manager/issues",
            "PATCH /api/manager/issues/{id}/resolve",
            "GET /api/manager/analytics/overview",
            "GET /api/manager/analytics/overview-comparison",
            "GET /api/manager/analytics/monthly-trend",
            "GET /api/manager/analytics/predicted-vs-actual",
            "GET /api/manager/analytics/top-wasted-dishes",
            "GET /api/manager/analytics/waste-split",
            "GET /api/manager/analytics/heatmap",
            "GET /api/manager/analytics/recommendations",

            "GET /api/admin/overview",
            "GET /api/admin/messes",
            "POST /api/admin/messes",
            "PUT /api/admin/messes/{id}",
            "GET /api/admin/students",
            "POST /api/admin/students",
            "PUT /api/admin/students/{id}",
            "GET /api/admin/predictions",
            "GET /api/admin/forecast",
            "GET /api/admin/anomalies",
            "GET /api/admin/audit-log",
            "GET /api/admin/system-health",
            "GET /api/admin/ml/metrics",
            "POST /api/admin/ml/retrain",
            "GET /api/admin/reports/{kind}.csv",
            "GET /api/admin/analytics/predicted-vs-actual",
            "GET /api/admin/analytics/monthly-trend",
            "GET /api/admin/donations",
            "PATCH /api/admin/donations/{id}/status");

    /** Actuator contributes a second mapping of this type, so the MVC one is named explicitly. */
    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Test
    void everyClientCallHasAnEndpoint() {
        Set<String> mapped = mappedEndpoints();
        List<String> missing = CLIENT_CALLS.stream()
                .filter(call -> !mapped.contains(normalise(call)))
                .toList();
        assertThat(missing)
                .as("the React client calls these, but nothing on the server answers them:%n%s%n"
                        + "what the server does map:%n%s", missing, mapped)
                .isEmpty();
    }

    /**
     * The path variable's name is the server's business, so both sides are compared with the names
     * stripped: {@code /menu/{mealId}} and {@code /menu/{id}} are the same endpoint to a client.
     */
    private Set<String> mappedEndpoints() {
        Set<String> mapped = new TreeSet<>();
        handlerMapping.getHandlerMethods().keySet().forEach(info -> {
            Set<String> patterns = patternsOf(info);
            info.getMethodsCondition().getMethods().forEach(method ->
                    patterns.forEach(pattern -> mapped.add(normalise(method.name() + " " + pattern))));
        });
        return mapped;
    }

    private static Set<String> patternsOf(RequestMappingInfo info) {
        Set<String> patterns = new TreeSet<>();
        if (info.getPathPatternsCondition() != null) {
            info.getPathPatternsCondition().getPatterns()
                    .forEach(pattern -> patterns.add(pattern.getPatternString()));
        }
        if (info.getPatternsCondition() != null) {
            patterns.addAll(info.getPatternsCondition().getPatterns());
        }
        return patterns;
    }

    private static String normalise(String methodAndPath) {
        return methodAndPath.replaceAll("[{][^}]*[}]", "{}");
    }
}
