-- Core schema for the food waste management system.
-- Portable SQL only: the same file runs on MySQL 8 and on H2 in MySQL compatibility mode during tests.
-- Enum-like columns are VARCHAR; the Java enums that map them are the source of truth for the allowed values.

CREATE TABLE mess (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    location VARCHAR(180) NOT NULL,
    cost_per_kg DECIMAL(10,2) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(160) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    role VARCHAR(20) NOT NULL,
    mess_id BIGINT,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT fk_users_mess FOREIGN KEY (mess_id) REFERENCES mess (id)
);

CREATE TABLE students (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    roll_number VARCHAR(20) NOT NULL,
    hostel VARCHAR(80) NOT NULL,
    mess_id BIGINT NOT NULL,
    year_of_study INT NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_students_user UNIQUE (user_id),
    CONSTRAINT uq_students_roll_number UNIQUE (roll_number),
    CONSTRAINT fk_students_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_students_mess FOREIGN KEY (mess_id) REFERENCES mess (id)
);

CREATE TABLE food_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    category VARCHAR(20) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE ingredients (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(80) NOT NULL,
    unit VARCHAR(10) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE food_item_ingredients (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    food_item_id BIGINT NOT NULL,
    ingredient_id BIGINT NOT NULL,
    qty_per_student DECIMAL(6,3) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_food_item_ingredients_pair UNIQUE (food_item_id, ingredient_id),
    CONSTRAINT fk_food_item_ingredients_food_item FOREIGN KEY (food_item_id) REFERENCES food_items (id),
    CONSTRAINT fk_food_item_ingredients_ingredient FOREIGN KEY (ingredient_id) REFERENCES ingredients (id)
);

CREATE TABLE ngos (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(160) NOT NULL,
    contact_person VARCHAR(120) NOT NULL,
    phone VARCHAR(30) NOT NULL,
    email VARCHAR(160) NOT NULL,
    city VARCHAR(80) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE inventory (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    mess_id BIGINT NOT NULL,
    ingredient_id BIGINT NOT NULL,
    current_stock DECIMAL(10,2) NOT NULL,
    reorder_level DECIMAL(10,2) NOT NULL,
    unit_cost DECIMAL(10,2) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_inventory_mess_ingredient UNIQUE (mess_id, ingredient_id),
    CONSTRAINT fk_inventory_mess FOREIGN KEY (mess_id) REFERENCES mess (id),
    CONSTRAINT fk_inventory_ingredient FOREIGN KEY (ingredient_id) REFERENCES ingredients (id)
);

CREATE TABLE meal (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    mess_id BIGINT NOT NULL,
    meal_date DATE NOT NULL,
    meal_type VARCHAR(20) NOT NULL,
    weather VARCHAR(20),
    event_type VARCHAR(20) NOT NULL,
    event_name VARCHAR(120),
    registered_students INT NOT NULL,
    booking_cutoff_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_meal_mess_date_type UNIQUE (mess_id, meal_date, meal_type),
    CONSTRAINT fk_meal_mess FOREIGN KEY (mess_id) REFERENCES mess (id)
);

CREATE INDEX idx_meal_mess_date ON meal (mess_id, meal_date);

CREATE TABLE menu (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    meal_id BIGINT NOT NULL,
    notes VARCHAR(500),
    created_by BIGINT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_menu_meal UNIQUE (meal_id),
    CONSTRAINT fk_menu_meal FOREIGN KEY (meal_id) REFERENCES meal (id),
    CONSTRAINT fk_menu_created_by FOREIGN KEY (created_by) REFERENCES users (id)
);

CREATE TABLE menu_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    menu_id BIGINT NOT NULL,
    food_item_id BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_menu_items_menu_food_item UNIQUE (menu_id, food_item_id),
    CONSTRAINT fk_menu_items_menu FOREIGN KEY (menu_id) REFERENCES menu (id),
    CONSTRAINT fk_menu_items_food_item FOREIGN KEY (food_item_id) REFERENCES food_items (id)
);

CREATE TABLE daily_food_preparation (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    meal_id BIGINT NOT NULL,
    food_item_id BIGINT NOT NULL,
    prepared_qty_kg DECIMAL(10,2) NOT NULL,
    recorded_by BIGINT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_daily_food_preparation_meal FOREIGN KEY (meal_id) REFERENCES meal (id),
    CONSTRAINT fk_daily_food_preparation_food_item FOREIGN KEY (food_item_id) REFERENCES food_items (id),
    CONSTRAINT fk_daily_food_preparation_recorded_by FOREIGN KEY (recorded_by) REFERENCES users (id)
);

CREATE INDEX idx_daily_food_preparation_meal ON daily_food_preparation (meal_id);

CREATE TABLE meal_attendance (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    meal_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL,
    will_attend BOOLEAN NOT NULL,
    marked_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_meal_attendance_meal_student UNIQUE (meal_id, student_id),
    CONSTRAINT fk_meal_attendance_meal FOREIGN KEY (meal_id) REFERENCES meal (id),
    CONSTRAINT fk_meal_attendance_student FOREIGN KEY (student_id) REFERENCES students (id)
);

CREATE INDEX idx_meal_attendance_meal ON meal_attendance (meal_id);

CREATE TABLE food_consumption (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    meal_id BIGINT NOT NULL,
    students_served INT NOT NULL,
    bookings_count INT NOT NULL,
    served_qty_kg DECIMAL(10,2) NOT NULL,
    recorded_by BIGINT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_food_consumption_meal UNIQUE (meal_id),
    CONSTRAINT fk_food_consumption_meal FOREIGN KEY (meal_id) REFERENCES meal (id),
    CONSTRAINT fk_food_consumption_recorded_by FOREIGN KEY (recorded_by) REFERENCES users (id)
);

CREATE TABLE food_waste (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    meal_id BIGINT NOT NULL,
    food_item_id BIGINT,
    waste_type VARCHAR(30) NOT NULL,
    quantity_kg DECIMAL(10,2) NOT NULL,
    reason VARCHAR(500),
    recorded_by BIGINT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_food_waste_meal FOREIGN KEY (meal_id) REFERENCES meal (id),
    CONSTRAINT fk_food_waste_food_item FOREIGN KEY (food_item_id) REFERENCES food_items (id),
    CONSTRAINT fk_food_waste_recorded_by FOREIGN KEY (recorded_by) REFERENCES users (id)
);

CREATE INDEX idx_food_waste_meal ON food_waste (meal_id);

CREATE TABLE predictions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    meal_id BIGINT NOT NULL,
    predicted_attendance INT NOT NULL,
    recommended_qty_kg DECIMAL(10,2) NOT NULL,
    expected_waste_kg DECIMAL(10,2) NOT NULL,
    baseline_qty_kg DECIMAL(10,2) NOT NULL,
    reduction_percent DECIMAL(5,2) NOT NULL,
    waste_risk VARCHAR(20) NOT NULL,
    source VARCHAR(20) NOT NULL,
    model_version VARCHAR(60),
    input_payload VARCHAR(4000),
    top_factors VARCHAR(4000),
    message VARCHAR(500),
    requested_by BIGINT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_predictions_meal FOREIGN KEY (meal_id) REFERENCES meal (id),
    CONSTRAINT fk_predictions_requested_by FOREIGN KEY (requested_by) REFERENCES users (id)
);

CREATE INDEX idx_predictions_meal_created_at ON predictions (meal_id, created_at);

CREATE TABLE feedback (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    meal_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL,
    type VARCHAR(20) NOT NULL,
    rating INT,
    food_item_id BIGINT,
    issue_category VARCHAR(20),
    comment VARCHAR(1000),
    status VARCHAR(20),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_feedback_meal FOREIGN KEY (meal_id) REFERENCES meal (id),
    CONSTRAINT fk_feedback_student FOREIGN KEY (student_id) REFERENCES students (id),
    CONSTRAINT fk_feedback_food_item FOREIGN KEY (food_item_id) REFERENCES food_items (id)
);

CREATE INDEX idx_feedback_meal ON feedback (meal_id);

CREATE TABLE donations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    mess_id BIGINT NOT NULL,
    meal_id BIGINT,
    food_description VARCHAR(500) NOT NULL,
    quantity_kg DECIMAL(10,2) NOT NULL,
    available_until TIMESTAMP,
    pickup_location VARCHAR(255) NOT NULL,
    ngo_id BIGINT,
    status VARCHAR(30) NOT NULL,
    reported_at TIMESTAMP NOT NULL,
    notified_at TIMESTAMP,
    accepted_at TIMESTAMP,
    pickup_scheduled_at TIMESTAMP,
    picked_up_at TIMESTAMP,
    completed_at TIMESTAMP,
    reported_by BIGINT,
    notes VARCHAR(1000),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_donations_mess FOREIGN KEY (mess_id) REFERENCES mess (id),
    CONSTRAINT fk_donations_meal FOREIGN KEY (meal_id) REFERENCES meal (id),
    CONSTRAINT fk_donations_ngo FOREIGN KEY (ngo_id) REFERENCES ngos (id),
    CONSTRAINT fk_donations_reported_by FOREIGN KEY (reported_by) REFERENCES users (id)
);

CREATE INDEX idx_donations_mess_status ON donations (mess_id, status);

CREATE TABLE notifications (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    recipient_user_id BIGINT,
    recipient_ngo_id BIGINT,
    channel VARCHAR(20) NOT NULL,
    title VARCHAR(200) NOT NULL,
    body VARCHAR(2000) NOT NULL,
    related_type VARCHAR(50),
    related_id BIGINT,
    read_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_notifications_recipient_user FOREIGN KEY (recipient_user_id) REFERENCES users (id),
    CONSTRAINT fk_notifications_recipient_ngo FOREIGN KEY (recipient_ngo_id) REFERENCES ngos (id)
);

CREATE INDEX idx_notifications_recipient_read_at ON notifications (recipient_user_id, read_at);
