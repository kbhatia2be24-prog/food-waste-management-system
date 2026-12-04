package com.fwms.support;

import org.springframework.jdbc.core.JdbcTemplate;

/** Shared fixture plumbing for the integration tests. */
public final class TestData {

    /**
     * Every table a test writes to, child rows before the rows they point at. One list, in one
     * place, because the integration tests share a single in-memory database and each one wipes it
     * before seeding its own fixture. A class that cleared only the tables it used left rows behind
     * for whichever class ran next, so adding a test could break an unrelated one through nothing
     * but ordering — a foreign key to a user that the next fixture was about to delete.
     */
    private static final String[] IN_DELETE_ORDER = {
        "audit_log", "notifications", "donations", "feedback", "predictions", "food_waste",
        "food_consumption", "meal_attendance", "daily_food_preparation", "menu_items",
        "menu", "meal", "inventory", "food_item_ingredients", "ingredients", "food_items",
        "students", "users", "ngos", "mess"
    };

    private TestData() {
    }

    /** Empties the database, leaving the schema and Flyway's own history alone. */
    public static void clear(JdbcTemplate jdbcTemplate) {
        for (String table : IN_DELETE_ORDER) {
            jdbcTemplate.update("DELETE FROM " + table);
        }
    }
}
