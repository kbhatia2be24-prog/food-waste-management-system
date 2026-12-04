package com.fwms.seed;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads the generated seed CSVs into an empty database on first start, so a fresh clone has 15
 * months of history to analyse and accounts to sign in with. Enabled by FWMS_SEED_ENABLED, and it
 * does nothing once the users table holds rows, which makes a restart safe.
 *
 * <p>Rows are written with multi-row INSERT statements rather than one statement per row: attendance
 * alone is over a hundred thousand rows, and a round trip each would turn first start into minutes.
 */
@Component
@ConditionalOnProperty(name = "fwms.seed.enabled", havingValue = "true")
public class DataSeeder implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(DataSeeder.class);

    /** Rows per INSERT. Large enough to be fast, small enough to stay under packet limits. */
    private static final int BATCH_ROWS = 500;

    private static final DateTimeFormatter TIMESTAMP_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm[:ss]");

    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;
    private final Path seedDir;

    public DataSeeder(JdbcTemplate jdbcTemplate,
                      PasswordEncoder passwordEncoder,
                      @Value("${fwms.seed.dir}") String seedDir) {
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
        this.seedDir = Path.of(seedDir);
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Integer existing = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users", Integer.class);
        if (existing != null && existing > 0) {
            LOG.info("Seed skipped: the users table already holds {} rows.", existing);
            return;
        }
        if (!Files.isDirectory(seedDir)) {
            LOG.warn("Seed skipped: no seed directory at {}. Run scripts/generate_seed_data.py to create it.",
                    seedDir.toAbsolutePath());
            return;
        }

        long startedAt = System.currentTimeMillis();
        LOG.info("Seeding an empty database from {}", seedDir.toAbsolutePath());

        // Parent tables first: every insert below depends only on tables already loaded.
        int messes = load("mess.csv", "mess",
                "id, name, location, cost_per_kg, active",
                row -> new Object[]{id(row, "id"), row.get("name"), row.get("location"),
                        decimal(row, "cost_per_kg"), flag(row.get("active"))});

        int users = loadUsers();

        int students = load("students.csv", "students",
                "id, user_id, roll_number, hostel, mess_id, year_of_study, active",
                row -> new Object[]{id(row, "id"), id(row, "user_id"), row.get("roll_number"),
                        row.get("hostel"), id(row, "mess_id"), integer(row, "year_of_study"),
                        flag(row.get("active"))});

        int foodItems = load("food_items.csv", "food_items",
                "id, name, category, active",
                row -> new Object[]{id(row, "id"), row.get("name"), row.get("category"),
                        flag(row.get("active"))});

        int ingredients = load("ingredients.csv", "ingredients",
                "id, name, unit",
                row -> new Object[]{id(row, "id"), row.get("name"), row.get("unit")});

        int recipes = load("food_item_ingredients.csv", "food_item_ingredients",
                "id, food_item_id, ingredient_id, qty_per_student",
                row -> new Object[]{id(row, "id"), id(row, "food_item_id"), id(row, "ingredient_id"),
                        decimal(row, "qty_per_student")});

        int ngos = load("ngos.csv", "ngos",
                "id, name, contact_person, phone, email, city, active",
                row -> new Object[]{id(row, "id"), row.get("name"), row.get("contact_person"),
                        row.get("phone"), row.get("email"), row.get("city"), flag(row.get("active"))});

        int inventory = load("inventory.csv", "inventory",
                "id, mess_id, ingredient_id, current_stock, reorder_level, unit_cost",
                row -> new Object[]{id(row, "id"), id(row, "mess_id"), id(row, "ingredient_id"),
                        decimal(row, "current_stock"), decimal(row, "reorder_level"),
                        decimal(row, "unit_cost")});

        int meals = load("meal.csv", "meal",
                "id, mess_id, meal_date, meal_type, weather, event_type, event_name,"
                        + " registered_students, booking_cutoff_at",
                row -> new Object[]{id(row, "id"), id(row, "mess_id"), date(row, "meal_date"),
                        row.get("meal_type"), blankToNull(row.get("weather")), row.get("event_type"),
                        blankToNull(row.get("event_name")), integer(row, "registered_students"),
                        timestamp(row, "booking_cutoff_at")});

        int menus = load("menu.csv", "menu",
                "id, meal_id, notes, created_by",
                row -> new Object[]{id(row, "id"), id(row, "meal_id"), blankToNull(row.get("notes")),
                        id(row, "created_by")});

        int menuItems = load("menu_items.csv", "menu_items",
                "id, menu_id, food_item_id",
                row -> new Object[]{id(row, "id"), id(row, "menu_id"), id(row, "food_item_id")});

        int preparation = load("daily_food_preparation.csv", "daily_food_preparation",
                "id, meal_id, food_item_id, prepared_qty_kg, recorded_by",
                row -> new Object[]{id(row, "id"), id(row, "meal_id"), id(row, "food_item_id"),
                        decimal(row, "prepared_qty_kg"), id(row, "recorded_by")});

        int attendance = load("meal_attendance.csv", "meal_attendance",
                "id, meal_id, student_id, will_attend, marked_at",
                row -> new Object[]{id(row, "id"), id(row, "meal_id"), id(row, "student_id"),
                        flag(row.get("will_attend")), timestamp(row, "marked_at")});

        int consumption = load("food_consumption.csv", "food_consumption",
                "id, meal_id, students_served, bookings_count, served_qty_kg, recorded_by",
                row -> new Object[]{id(row, "id"), id(row, "meal_id"), integer(row, "students_served"),
                        integer(row, "bookings_count"), decimal(row, "served_qty_kg"),
                        id(row, "recorded_by")});

        int waste = load("food_waste.csv", "food_waste",
                "id, meal_id, food_item_id, waste_type, quantity_kg, reason, recorded_by",
                row -> new Object[]{id(row, "id"), id(row, "meal_id"), id(row, "food_item_id"),
                        row.get("waste_type"), decimal(row, "quantity_kg"),
                        blankToNull(row.get("reason")), id(row, "recorded_by")});

        int donations = load("donations.csv", "donations",
                "id, mess_id, meal_id, food_description, quantity_kg, available_until, pickup_location,"
                        + " ngo_id, status, reported_at, notified_at, accepted_at, pickup_scheduled_at,"
                        + " picked_up_at, completed_at, reported_by, notes",
                row -> new Object[]{id(row, "id"), id(row, "mess_id"), id(row, "meal_id"),
                        row.get("food_description"), decimal(row, "quantity_kg"),
                        timestamp(row, "available_until"), row.get("pickup_location"), id(row, "ngo_id"),
                        row.get("status"), timestamp(row, "reported_at"), timestamp(row, "notified_at"),
                        timestamp(row, "accepted_at"), timestamp(row, "pickup_scheduled_at"),
                        timestamp(row, "picked_up_at"), timestamp(row, "completed_at"),
                        id(row, "reported_by"), blankToNull(row.get("notes"))});

        // mess.registered_students is the live roll strength the scheduler stamps onto new
        // meals. The CSV does not carry it, so it is derived from the students enrolled.
        jdbcTemplate.update("UPDATE mess m SET registered_students = COALESCE(("
                + " SELECT COUNT(*) FROM students s WHERE s.mess_id = m.id AND s.active = TRUE"
                + "), 0)");

        LOG.info("Seed complete in {} ms: {} messes, {} users, {} students, {} food items, {} ingredients,"
                        + " {} recipe rows, {} NGOs, {} inventory rows, {} meals, {} menus, {} menu items,"
                        + " {} preparation rows, {} attendance rows, {} consumption rows, {} waste rows,"
                        + " {} donations.",
                System.currentTimeMillis() - startedAt, messes, users, students, foodItems, ingredients,
                recipes, ngos, inventory, meals, menus, menuItems, preparation, attendance, consumption,
                waste, donations);
    }

    /** Users are separate because the CSV carries plaintext demo passwords that must be hashed. */
    private int loadUsers() {
        // Every student shares one demo password, so hashing by distinct plaintext turns roughly two
        // thousand BCrypt rounds into three and keeps first start to a few seconds.
        Map<String, String> hashes = new HashMap<>();
        return load("users.csv", "users",
                "id, full_name, email, password_hash, role, mess_id, active",
                row -> new Object[]{
                        id(row, "id"),
                        row.get("full_name"),
                        row.get("email"),
                        hashes.computeIfAbsent(row.get("password"), passwordEncoder::encode),
                        row.get("role"),
                        id(row, "mess_id"),
                        flag(row.get("active"))});
    }

    /**
     * Streams one CSV into one table. {@code columns} is the insert list without the audit columns,
     * which are appended here so that every seeded row carries a created_at and updated_at.
     */
    private int load(String fileName, String table, String columns,
                     Function<Map<String, String>, Object[]> mapper) {
        Path file = seedDir.resolve(fileName);
        if (!Files.isRegularFile(file)) {
            LOG.warn("Seed file {} is missing; {} left empty.", file.getFileName(), table);
            return 0;
        }

        int columnCount = columns.split(",").length + 2;
        String sql = "INSERT INTO " + table + " (" + columns + ", created_at, updated_at) VALUES ";
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());

        List<Object[]> buffer = new ArrayList<>(BATCH_ROWS);
        int[] total = {0};
        CsvReader.forEachRow(file, row -> {
            Object[] values = mapper.apply(row);
            Object[] withAudit = new Object[values.length + 2];
            System.arraycopy(values, 0, withAudit, 0, values.length);
            withAudit[values.length] = now;
            withAudit[values.length + 1] = now;
            buffer.add(withAudit);
            if (buffer.size() >= BATCH_ROWS) {
                total[0] += flush(sql, columnCount, buffer);
            }
        });
        total[0] += flush(sql, columnCount, buffer);
        return total[0];
    }

    private int flush(String insertPrefix, int columnCount, List<Object[]> buffer) {
        if (buffer.isEmpty()) {
            return 0;
        }
        String placeholders = "(" + "?, ".repeat(columnCount - 1) + "?)";
        StringBuilder sql = new StringBuilder(insertPrefix);
        for (int i = 0; i < buffer.size(); i++) {
            sql.append(i == 0 ? "" : ", ").append(placeholders);
        }
        Object[] flat = new Object[buffer.size() * columnCount];
        int at = 0;
        for (Object[] row : buffer) {
            System.arraycopy(row, 0, flat, at, columnCount);
            at += columnCount;
        }
        jdbcTemplate.update(sql.toString(), flat);
        int written = buffer.size();
        buffer.clear();
        return written;
    }

    private static Long id(Map<String, String> row, String column) {
        String value = row.get(column);
        return value == null || value.isBlank() ? null : Long.valueOf(value);
    }

    private static Integer integer(Map<String, String> row, String column) {
        String value = row.get(column);
        return value == null || value.isBlank() ? null : Integer.valueOf(value);
    }

    private static BigDecimal decimal(Map<String, String> row, String column) {
        String value = row.get(column);
        return value == null || value.isBlank() ? null : new BigDecimal(value);
    }

    private static LocalDate date(Map<String, String> row, String column) {
        String value = row.get(column);
        return value == null || value.isBlank() ? null : LocalDate.parse(value);
    }

    private static Timestamp timestamp(Map<String, String> row, String column) {
        String value = row.get(column);
        if (value == null || value.isBlank()) {
            return null;
        }
        return Timestamp.valueOf(LocalDateTime.parse(value.replace('T', ' '), TIMESTAMP_FORMAT));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private static boolean flag(String value) {
        return "true".equalsIgnoreCase(value) || "1".equals(value);
    }
}
