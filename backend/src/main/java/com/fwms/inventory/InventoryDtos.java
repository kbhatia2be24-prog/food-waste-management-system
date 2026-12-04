package com.fwms.inventory;

import java.util.List;

/** Stock on hand, what the next week needs, and what to buy. */
public final class InventoryDtos {

    private InventoryDtos() {
    }

    public record InventoryDto(
            Long id,
            String ingredient,
            String unit,
            double currentStock,
            double reorderLevel,
            double kgPerStudent) {
    }

    public record AddStockRequest(double quantity) {
    }

    public record ForecastItem(
            Long id,
            String ingredient,
            String unit,
            double currentStock,
            double reorderLevel,
            double next7DaysNeedKg,
            double suggestedReorderKg,
            boolean belowReorderLevel,
            double daysOfCover) {
    }

    public record ProjectionPoint(String date, double stock) {
    }

    public record IngredientProjection(
            Long id,
            String ingredient,
            String unit,
            List<ProjectionPoint> projection) {
    }
}
