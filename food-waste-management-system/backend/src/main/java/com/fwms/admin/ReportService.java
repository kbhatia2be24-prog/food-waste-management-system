package com.fwms.admin;

import com.fwms.analytics.AnalyticsDtos.OverviewDto;
import com.fwms.analytics.AnalyticsService;
import com.fwms.common.NotFoundException;
import com.fwms.manager.ManagerBoardService;
import com.fwms.manager.ManagerDtos.MealSummaryDto;
import com.fwms.mess.Mess;
import com.fwms.mess.MessRepository;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The two CSV exports the report asks for. Values are quoted and embedded quotes doubled, so a
 * dish name with a comma in it does not shift the columns.
 */
@Service
@Transactional(readOnly = true)
public class ReportService {

    public enum Kind {
        OPERATIONAL,
        FINANCIAL;

        static Kind parse(String value) {
            for (Kind kind : values()) {
                if (kind.name().equalsIgnoreCase(value)) {
                    return kind;
                }
            }
            throw new NotFoundException("There is no report of that kind.");
        }
    }

    private final ManagerBoardService board;
    private final AnalyticsService analytics;
    private final MessRepository messes;

    public ReportService(ManagerBoardService board,
                         AnalyticsService analytics,
                         MessRepository messes) {
        this.board = board;
        this.analytics = analytics;
        this.messes = messes;
    }

    public String csv(String kind, Collection<Long> messIds, LocalDate from, LocalDate to) {
        return switch (Kind.parse(kind)) {
            case OPERATIONAL -> operational(messIds, from, to);
            case FINANCIAL -> financial(messIds, from, to);
        };
    }

    /** One row per meal: what was cooked, served and wasted, and who turned up. */
    private String operational(Collection<Long> messIds, LocalDate from, LocalDate to) {
        StringBuilder csv = new StringBuilder(
                "mess,date,meal,weather,event,registered,bookings,prepared_kg,served_kg,"
                        + "waste_kg,waste_percent,students_served\n");
        for (Long messId : messIds) {
            Mess mess = messes.findById(messId).orElse(null);
            if (mess == null) {
                continue;
            }
            for (MealSummaryDto meal : board.mealHistory(messId, from, to)) {
                double wastePercent = meal.preparedKg() <= 0 ? 0
                        : meal.wasteKg() / meal.preparedKg() * 100;
                csv.append(quote(mess.getName())).append(',')
                        .append(quote(meal.mealDate())).append(',')
                        .append(quote(meal.mealType())).append(',')
                        .append(quote(meal.weather())).append(',')
                        .append(quote(meal.eventType())).append(',')
                        .append(meal.registeredStudents()).append(',')
                        .append(meal.bookings() == null ? "" : meal.bookings()).append(',')
                        .append(round(meal.preparedKg())).append(',')
                        .append(round(meal.servedKg())).append(',')
                        .append(round(meal.wasteKg())).append(',')
                        .append(round(wastePercent)).append(',')
                        .append(meal.studentsServed() == null ? "" : meal.studentsServed())
                        .append('\n');
            }
        }
        return csv.toString();
    }

    /** One row per mess: the cost of the waste and what the reduction is worth. */
    private String financial(Collection<Long> messIds, LocalDate from, LocalDate to) {
        StringBuilder csv = new StringBuilder(
                "mess,cost_per_kg_inr,prepared_kg,served_kg,waste_kg,waste_percent,"
                        + "waste_cost_inr,waste_reduction_percent\n");
        for (Long messId : messIds) {
            Mess mess = messes.findById(messId).orElse(null);
            if (mess == null) {
                continue;
            }
            OverviewDto overview = analytics.overview(List.of(messId), from, to);
            csv.append(quote(mess.getName())).append(',')
                    .append(mess.getCostPerKg() == null ? "0" : mess.getCostPerKg().toPlainString())
                    .append(',')
                    .append(round(overview.preparedKg())).append(',')
                    .append(round(overview.servedKg())).append(',')
                    .append(round(overview.wastedKg())).append(',')
                    .append(round(overview.wastePercent())).append(',')
                    .append(round(overview.wasteCostInr())).append(',')
                    .append(round(overview.wasteReductionPercent()))
                    .append('\n');
        }
        return csv.toString();
    }

    private static String quote(String value) {
        if (value == null) {
            return "";
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }

    private static String round(double value) {
        return String.format("%.2f", value);
    }
}
