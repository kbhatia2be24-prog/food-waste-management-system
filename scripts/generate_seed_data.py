"""Generate the synthetic seed data set for the food waste management system.

The script models three university messes over fifteen months of history plus the
coming week and writes every CSV named in the Sprint 0 seed contract into
``database/seed``. The data carries the operational patterns the demand model has
to learn: weekday and weekend rhythm, weather, an academic and festival calendar,
dish popularity, booking noise, a change in preparation behaviour at go-live,
plate waste, rare spoilage anomalies and surplus donations.

Output is reproducible. Every random draw comes from a single ``random.Random(42)``
instance and the only value read from the clock is the default for ``--end-date``.
Only the Python standard library is used, so the script runs before any virtual
environment exists.

Usage::

    python scripts/generate_seed_data.py
    python scripts/generate_seed_data.py --end-date 2026-09-17 --out database/seed
"""

import argparse
import csv
from collections import defaultdict
from dataclasses import dataclass, field
from datetime import date, datetime, time, timedelta
from pathlib import Path
from random import Random

REPO_ROOT = Path(__file__).resolve().parent.parent

RANDOM_SEED = 42
HISTORY_MONTHS = 15
FUTURE_DAYS = 7
ATTENDANCE_WINDOW_PAST_DAYS = 14
GO_LIVE_MONTHS_BEFORE_END = 6
BOOKING_CUTOFF_HOURS = 4

MEAL_TYPES = ("BREAKFAST", "LUNCH", "DINNER")
MEAL_START_TIMES = {
    "BREAKFAST": time(7, 30),
    "LUNCH": time(12, 30),
    "DINNER": time(19, 30),
}
BASE_ATTENDANCE_RATE = {"BREAKFAST": 0.62, "LUNCH": 0.78, "DINNER": 0.88}
BASE_SERVED_KG_PER_STUDENT = {"BREAKFAST": 0.14, "LUNCH": 0.22, "DINNER": 0.21}

WEEKDAY_NAMES = (
    "Monday",
    "Tuesday",
    "Wednesday",
    "Thursday",
    "Friday",
    "Saturday",
    "Sunday",
)

ADMIN_USER_ID = 1
ADMIN_NAME = "Priya Menon"
ADMIN_EMAIL = "admin@fwms.local"
ADMIN_PASSWORD = "Admin@123"
MANAGER_PASSWORD = "Manager@123"
STUDENT_PASSWORD = "Student@123"

# id, name, location, registered students, hostel, roll number prefix, manager user id, manager name, manager email
MESS_DEFS = (
    (1, "Hostel A Mess", "Hostel A block, north campus, Patiala", 800, "Hostel A",
     "1024030", 2, "Rajesh Khurana", "manager.a@fwms.local"),
    (2, "Hostel B Mess", "Hostel B block, east campus, Patiala", 650, "Hostel B",
     "1024031", 3, "Sunita Bedi", "manager.b@fwms.local"),
    (3, "Hostel C Mess", "Hostel C block, west campus, Patiala", 500, "Hostel C",
     "1024032", 4, "Harpreet Gill", "manager.c@fwms.local"),
)

# mess id, email, full name
DEMO_STUDENT_DEFS = (
    (1, "student.a1@fwms.local", "Aarav Sharma"),
    (1, "student.a2@fwms.local", "Diya Kapoor"),
    (1, "student.a3@fwms.local", "Rohan Verma"),
    (2, "student.b1@fwms.local", "Ananya Iyer"),
    (2, "student.b2@fwms.local", "Kabir Bansal"),
    (2, "student.b3@fwms.local", "Meera Pillai"),
    (3, "student.c1@fwms.local", "Ishaan Gupta"),
    (3, "student.c2@fwms.local", "Sanya Bhatia"),
    (3, "student.c3@fwms.local", "Vihaan Reddy"),
)

FIRST_NAMES = (
    "Aarav", "Vivaan", "Aditya", "Arjun", "Reyansh", "Shaurya", "Atharv", "Advik",
    "Rudra", "Ayaan", "Dhruv", "Yuvraj", "Karan", "Naman", "Parth", "Manav",
    "Rehan", "Tanish", "Harsh", "Nikhil", "Aniket", "Siddharth", "Gaurav", "Varun",
    "Rajat", "Ankit", "Deepak", "Manish", "Sahil", "Tarun", "Vikram", "Abhinav",
    "Pranav", "Sameer", "Jaskaran", "Arnav", "Devansh", "Kunal", "Rishabh", "Yash",
    "Ananya", "Aadhya", "Saanvi", "Aarohi", "Anika", "Navya", "Myra", "Kiara",
    "Riya", "Isha", "Sneha", "Pooja", "Neha", "Shreya", "Kritika", "Simran",
    "Jasleen", "Gurleen", "Harleen", "Tanvi", "Nidhi", "Payal", "Ritika", "Sakshi",
    "Swati", "Vanshika", "Aditi", "Bhavna", "Divya", "Esha", "Garima", "Juhi",
    "Kavya", "Lavanya", "Manvi", "Nandini", "Prisha", "Radhika", "Sonal", "Trisha",
)

LAST_NAMES = (
    "Sharma", "Verma", "Gupta", "Singh", "Kaur", "Bansal", "Aggarwal", "Chawla",
    "Sethi", "Malhotra", "Kapoor", "Khanna", "Arora", "Bhatia", "Sood", "Mehta",
    "Shah", "Desai", "Patel", "Joshi", "Nair", "Pillai", "Menon", "Iyer",
    "Reddy", "Rao", "Naidu", "Chauhan", "Rathore", "Yadav", "Jain", "Goel",
    "Mittal", "Tandon", "Sachdeva", "Ahuja", "Grover", "Dhillon", "Sandhu", "Gill",
    "Brar", "Sidhu", "Bedi", "Chopra", "Dua", "Kohli", "Saini", "Thakur",
    "Bisht", "Negi",
)

# name, category, hidden popularity score in the range -1 to 1
FOOD_ITEM_DEFS = (
    ("Aloo Paratha", "BREAKFAST", 0.60),
    ("Poha", "BREAKFAST", 0.05),
    ("Idli Sambar", "BREAKFAST", 0.30),
    ("Bread Omelette", "BREAKFAST", 0.35),
    ("Upma", "BREAKFAST", -0.35),
    ("Chole Bhature", "BREAKFAST", 0.85),
    ("Paneer Butter Masala", "MAIN", 0.90),
    ("Dal Makhani", "MAIN", 0.50),
    ("Yellow Dal", "MAIN", -0.05),
    ("Rajma", "MAIN", 0.40),
    ("Chole", "MAIN", 0.35),
    ("Mixed Veg", "SIDE", -0.10),
    ("Bottle Gourd Curry", "SIDE", -0.80),
    ("Kadhi", "SIDE", -0.50),
    ("Aloo Gobi", "SIDE", 0.10),
    ("Veg Biryani", "MAIN", 0.80),
    ("Jeera Rice", "STAPLE", 0.20),
    ("Plain Rice", "STAPLE", 0.00),
    ("Roti", "STAPLE", 0.00),
    ("Khichdi", "MAIN", -0.70),
    ("Kheer", "DESSERT", 0.50),
    ("Gulab Jamun", "DESSERT", 0.70),
)

INGREDIENT_DEFS = (
    ("rice", "kg"),
    ("wheat flour", "kg"),
    ("pulses", "kg"),
    ("paneer", "kg"),
    ("milk", "litre"),
    ("vegetables", "kg"),
    ("potatoes", "kg"),
    ("cooking oil", "litre"),
    ("sugar", "kg"),
)

# Raw ingredient drawn per student served, in kg or litre.
RECIPES = {
    "Aloo Paratha": (("wheat flour", 0.090), ("potatoes", 0.080), ("cooking oil", 0.015)),
    "Poha": (("rice", 0.070), ("potatoes", 0.020), ("vegetables", 0.015), ("cooking oil", 0.008)),
    "Idli Sambar": (("rice", 0.070), ("pulses", 0.035), ("vegetables", 0.030), ("cooking oil", 0.006)),
    "Bread Omelette": (("wheat flour", 0.060), ("vegetables", 0.010), ("cooking oil", 0.010)),
    "Upma": (("wheat flour", 0.070), ("vegetables", 0.020), ("cooking oil", 0.010)),
    "Chole Bhature": (("wheat flour", 0.085), ("pulses", 0.055), ("vegetables", 0.015), ("cooking oil", 0.020)),
    "Paneer Butter Masala": (("paneer", 0.060), ("milk", 0.030), ("vegetables", 0.040), ("cooking oil", 0.012)),
    "Dal Makhani": (("pulses", 0.055), ("milk", 0.025), ("cooking oil", 0.010)),
    "Yellow Dal": (("pulses", 0.050), ("vegetables", 0.010), ("cooking oil", 0.008)),
    "Rajma": (("pulses", 0.060), ("vegetables", 0.020), ("cooking oil", 0.010)),
    "Chole": (("pulses", 0.060), ("vegetables", 0.020), ("cooking oil", 0.012)),
    "Mixed Veg": (("vegetables", 0.110), ("potatoes", 0.030), ("cooking oil", 0.012)),
    "Bottle Gourd Curry": (("vegetables", 0.120), ("cooking oil", 0.010)),
    "Kadhi": (("pulses", 0.025), ("milk", 0.050), ("cooking oil", 0.010)),
    "Aloo Gobi": (("potatoes", 0.070), ("vegetables", 0.070), ("cooking oil", 0.012)),
    "Veg Biryani": (("rice", 0.110), ("vegetables", 0.060), ("potatoes", 0.020), ("cooking oil", 0.015)),
    "Jeera Rice": (("rice", 0.100), ("cooking oil", 0.008)),
    "Plain Rice": (("rice", 0.100),),
    "Roti": (("wheat flour", 0.080), ("cooking oil", 0.004)),
    "Khichdi": (("rice", 0.070), ("pulses", 0.030), ("vegetables", 0.020), ("cooking oil", 0.008)),
    "Kheer": (("milk", 0.120), ("rice", 0.020), ("sugar", 0.030)),
    "Gulab Jamun": (("milk", 0.050), ("wheat flour", 0.020), ("sugar", 0.055), ("cooking oil", 0.015)),
}

# Stock held per registered student, reorder trigger factor and INR unit cost.
INVENTORY_PROFILE = {
    "rice": (0.35, 0.35, 52.0),
    "wheat flour": (0.30, 0.35, 38.0),
    "pulses": (0.18, 0.40, 110.0),
    "paneer": (0.05, 0.45, 340.0),
    "milk": (0.12, 0.45, 58.0),
    "vegetables": (0.25, 0.40, 42.0),
    "potatoes": (0.15, 0.35, 28.0),
    "cooking oil": (0.06, 0.40, 145.0),
    "sugar": (0.08, 0.35, 46.0),
}

NGO_DEFS = (
    (1, "Patiala Community Kitchen", "Gurpreet Sandhu", "+91 98140 22145",
     "contact@patialacommunitykitchen.org", "Patiala"),
    (2, "Second Serve Foundation", "Nisha Bansal", "+91 98729 51138",
     "outreach@secondservefoundation.org", "Patiala"),
    (3, "Punjab Hunger Relief Network", "Amanpreet Kaur", "+91 99155 30472",
     "help@punjabhungerrelief.org", "Patiala"),
)

# Dishes that rotate as the vegetable curry of a lunch or dinner service.
CURRY_POOL = ("Paneer Butter Masala", "Mixed Veg", "Aloo Gobi", "Bottle Gourd Curry", "Chole")
# Dishes that rotate as the pulse dish alongside the curry.
DAL_POOL = ("Yellow Dal", "Dal Makhani", "Rajma", "Kadhi")
RICE_POOL = ("Plain Rice", "Jeera Rice")
BREAKFAST_POOL = ("Aloo Paratha", "Poha", "Idli Sambar", "Bread Omelette", "Upma", "Chole Bhature")
DESSERT_POOL = ("Kheer", "Gulab Jamun")
FESTIVE_MAIN_POOL = ("Paneer Butter Masala", "Veg Biryani", "Chole Bhature")

# How strongly each category pulls the menu popularity score of a service.
CATEGORY_POPULARITY_WEIGHT = {
    "MAIN": 1.0,
    "BREAKFAST": 1.0,
    "SIDE": 0.6,
    "DESSERT": 0.5,
    "STAPLE": 0.2,
}
# Relative share of the cooked mass that each category accounts for.
CATEGORY_MASS_WEIGHT = {
    "MAIN": 0.34,
    "BREAKFAST": 0.75,
    "SIDE": 0.22,
    "DESSERT": 0.10,
    "STAPLE": 0.30,
}

WEATHER_BY_MONTH = {
    1: {"COLD": 0.55, "CLOUDY": 0.20, "SUNNY": 0.20, "RAINY": 0.05},
    2: {"COLD": 0.30, "SUNNY": 0.40, "CLOUDY": 0.25, "RAINY": 0.05},
    3: {"SUNNY": 0.55, "CLOUDY": 0.25, "HOT": 0.10, "RAINY": 0.10},
    4: {"SUNNY": 0.45, "HOT": 0.35, "CLOUDY": 0.15, "RAINY": 0.05},
    5: {"HOT": 0.65, "SUNNY": 0.25, "CLOUDY": 0.05, "RAINY": 0.05},
    6: {"HOT": 0.60, "SUNNY": 0.15, "CLOUDY": 0.10, "RAINY": 0.15},
    7: {"RAINY": 0.45, "CLOUDY": 0.25, "HOT": 0.20, "SUNNY": 0.10},
    8: {"RAINY": 0.45, "CLOUDY": 0.30, "HOT": 0.15, "SUNNY": 0.10},
    9: {"RAINY": 0.35, "CLOUDY": 0.25, "HOT": 0.20, "SUNNY": 0.20},
    10: {"SUNNY": 0.55, "CLOUDY": 0.25, "RAINY": 0.10, "HOT": 0.10},
    11: {"SUNNY": 0.45, "CLOUDY": 0.30, "COLD": 0.20, "RAINY": 0.05},
    12: {"COLD": 0.55, "CLOUDY": 0.20, "SUNNY": 0.20, "RAINY": 0.05},
}

WEATHER_ATTENDANCE_FACTOR = {
    "SUNNY": {"BREAKFAST": 1.00, "LUNCH": 1.00, "DINNER": 1.00},
    "CLOUDY": {"BREAKFAST": 1.00, "LUNCH": 1.00, "DINNER": 1.00},
    "RAINY": {"BREAKFAST": 1.04, "LUNCH": 1.05, "DINNER": 1.05},
    "HOT": {"BREAKFAST": 0.99, "LUNCH": 0.92, "DINNER": 0.98},
    "COLD": {"BREAKFAST": 0.88, "LUNCH": 1.01, "DINNER": 1.01},
}

# Weekday index 0 is Monday. Only the deviations from a plain weekday are listed.
WEEKDAY_ATTENDANCE_FACTOR = {
    (4, "DINNER"): 0.93,
    (5, "BREAKFAST"): 0.93,
    (5, "LUNCH"): 0.97,
    (5, "DINNER"): 0.80,
    (6, "BREAKFAST"): 0.72,
    (6, "LUNCH"): 1.06,
    (6, "DINNER"): 0.97,
}

# Academic calendar. Ranges are inclusive on both ends.
SEMESTER_BREAKS = (
    ("2025-05-16", "2025-07-20", "Summer break"),
    ("2025-12-14", "2026-01-06", "Winter break"),
    ("2026-05-16", "2026-07-19", "Summer break"),
)
EXAM_WEEKS = (
    ("2025-09-15", "2025-09-20", "Mid-semester examinations"),
    ("2025-12-01", "2025-12-06", "End-semester examinations"),
    ("2026-03-09", "2026-03-14", "Mid-semester examinations"),
    ("2026-05-04", "2026-05-09", "End-semester examinations"),
    ("2026-09-07", "2026-09-12", "Mid-semester examinations"),
)
CAMPUS_FESTS = (
    ("2026-02-19", "2026-02-21", "Tarang cultural fest"),
)
PUBLIC_HOLIDAYS = (
    ("2025-08-09", "Raksha Bandhan"),
    ("2025-08-15", "Independence Day"),
    ("2025-08-16", "Janmashtami"),
    ("2025-08-27", "Ganesh Chaturthi"),
    ("2025-10-02", "Gandhi Jayanti and Dussehra"),
    ("2025-10-20", "Diwali"),
    ("2025-10-21", "Govardhan Puja"),
    ("2025-10-23", "Bhai Dooj"),
    ("2025-11-05", "Guru Nanak Jayanti"),
    ("2025-12-25", "Christmas Day"),
    ("2026-01-01", "New Year Day"),
    ("2026-01-13", "Lohri"),
    ("2026-01-14", "Makar Sankranti"),
    ("2026-01-23", "Vasant Panchami"),
    ("2026-01-26", "Republic Day"),
    ("2026-02-15", "Maha Shivaratri"),
    ("2026-03-03", "Holika Dahan"),
    ("2026-03-04", "Holi"),
    ("2026-03-20", "Eid al-Fitr"),
    ("2026-03-27", "Ram Navami"),
    ("2026-04-03", "Good Friday"),
    ("2026-04-14", "Baisakhi"),
    ("2026-05-01", "Buddha Purnima"),
    ("2026-08-15", "Independence Day"),
    ("2026-08-28", "Raksha Bandhan"),
    ("2026-09-04", "Janmashtami"),
    ("2026-09-14", "Ganesh Chaturthi"),
)

DONATION_STAGES = (
    "REPORTED",
    "NGO_NOTIFIED",
    "ACCEPTED",
    "PICKUP_SCHEDULED",
    "PICKED_UP",
    "COMPLETED",
)
SETTLED_DONATION_OUTCOMES = {
    "COMPLETED": 0.72,
    "PICKED_UP": 0.06,
    "CANCELLED": 0.09,
    "EXPIRED": 0.13,
}
RECENT_DONATION_OUTCOMES = {
    "REPORTED": 0.12,
    "NGO_NOTIFIED": 0.18,
    "ACCEPTED": 0.22,
    "PICKUP_SCHEDULED": 0.20,
    "PICKED_UP": 0.16,
    "COMPLETED": 0.12,
}
DONATION_NOTES = {
    "CANCELLED": "NGO could not send a vehicle before the food stopped being safe to serve.",
    "EXPIRED": "No NGO confirmed pickup before the collection window closed.",
}

CSV_COLUMNS = {
    "mess.csv": ("id", "name", "location", "cost_per_kg", "active"),
    "users.csv": ("id", "full_name", "email", "password", "role", "mess_id", "active"),
    "students.csv": ("id", "user_id", "roll_number", "hostel", "mess_id", "year_of_study", "active"),
    "food_items.csv": ("id", "name", "category", "active"),
    "ingredients.csv": ("id", "name", "unit"),
    "food_item_ingredients.csv": ("id", "food_item_id", "ingredient_id", "qty_per_student"),
    "ngos.csv": ("id", "name", "contact_person", "phone", "email", "city", "active"),
    "inventory.csv": ("id", "mess_id", "ingredient_id", "current_stock", "reorder_level",
                      "unit_cost", "updated_at"),
    "meal.csv": ("id", "mess_id", "meal_date", "meal_type", "weather", "event_type",
                 "event_name", "registered_students", "booking_cutoff_at"),
    "menu.csv": ("id", "meal_id", "notes", "created_by"),
    "menu_items.csv": ("id", "menu_id", "food_item_id"),
    "daily_food_preparation.csv": ("id", "meal_id", "food_item_id", "prepared_qty_kg", "recorded_by"),
    "food_consumption.csv": ("id", "meal_id", "students_served", "bookings_count",
                             "served_qty_kg", "recorded_by"),
    "food_waste.csv": ("id", "meal_id", "food_item_id", "waste_type", "quantity_kg",
                       "reason", "recorded_by"),
    "meal_attendance.csv": ("id", "meal_id", "student_id", "will_attend", "marked_at"),
    "donations.csv": ("id", "mess_id", "meal_id", "food_description", "quantity_kg",
                      "available_until", "pickup_location", "ngo_id", "status", "reported_at",
                      "notified_at", "accepted_at", "pickup_scheduled_at", "picked_up_at",
                      "completed_at", "reported_by", "notes"),
    "meal_history.csv": ("mess_id", "meal_date", "meal_type", "day_of_week", "menu_items",
                         "registered_students", "bookings", "attendance", "prepared_kg",
                         "served_kg", "plate_waste_kg", "kitchen_leftover_kg", "spoilage_kg",
                         "weather", "event_type", "event_name"),
}

FILE_ORDER = (
    "mess.csv",
    "users.csv",
    "students.csv",
    "food_items.csv",
    "ingredients.csv",
    "food_item_ingredients.csv",
    "ngos.csv",
    "inventory.csv",
    "meal.csv",
    "menu.csv",
    "menu_items.csv",
    "daily_food_preparation.csv",
    "food_consumption.csv",
    "food_waste.csv",
    "meal_attendance.csv",
    "donations.csv",
    "meal_history.csv",
)


@dataclass(frozen=True)
class Mess:
    """A mess and the roster size it serves."""

    id: int
    name: str
    location: str
    registered: int
    hostel: str
    roll_prefix: str
    manager_user_id: int
    cost_per_kg: float


@dataclass(frozen=True)
class FoodItem:
    """A dish with its database category and its hidden popularity score."""

    id: int
    name: str
    category: str
    popularity: float


@dataclass(frozen=True)
class Student:
    """A student roster entry plus the weight used to pick who eats at a service."""

    id: int
    user_id: int
    roll_number: str
    hostel: str
    mess_id: int
    year_of_study: int
    appetite: float


@dataclass
class Meal:
    """One mess service instance and everything simulated for it."""

    id: int
    mess_id: int
    meal_date: date
    meal_type: str
    weather: str
    event_type: str
    event_name: str
    registered: int
    cutoff_at: datetime
    menu: tuple
    menu_note: str
    popularity: float
    attendance: int
    bookings: int
    is_history: bool
    served_kg: float = 0.0
    prepared_kg: float = 0.0
    leftover_kg: float = 0.0
    plate_waste_kg: float = 0.0
    spoilage_kg: float = 0.0
    prepared_by_item: dict = field(default_factory=dict)
    leftover_by_item: dict = field(default_factory=dict)


def parse_args(argv=None):
    """Read the command line flags."""
    parser = argparse.ArgumentParser(
        description="Generate the FWMS synthetic seed CSV files.",
    )
    parser.add_argument(
        "--end-date",
        type=date.fromisoformat,
        default=date.today(),
        help="Last day of the simulated present, in ISO format. History ends the day before.",
    )
    parser.add_argument(
        "--out",
        default="database/seed",
        help="Output directory. A relative path is resolved against the repository root.",
    )
    return parser.parse_args(argv)


def resolve_output_dir(raw_out):
    """Turn the --out value into an absolute directory and create it."""
    out_dir = Path(raw_out)
    if not out_dir.is_absolute():
        out_dir = REPO_ROOT / out_dir
    out_dir.mkdir(parents=True, exist_ok=True)
    return out_dir


def shift_months(anchor, months):
    """Return the date the given number of calendar months from anchor."""
    total = anchor.year * 12 + (anchor.month - 1) + months
    year, month_index = divmod(total, 12)
    month = month_index + 1
    if month == 12:
        first_of_next = date(year + 1, 1, 1)
    else:
        first_of_next = date(year, month + 1, 1)
    last_day = (first_of_next - timedelta(days=1)).day
    return date(year, month, min(anchor.day, last_day))


def date_range(start, end):
    """Yield every date from start to end inclusive."""
    current = start
    while current <= end:
        yield current
        current += timedelta(days=1)


def weighted_choice(rng, weights):
    """Pick one key from a mapping of key to weight using a single draw."""
    threshold = rng.random() * sum(weights.values())
    running = 0.0
    chosen = None
    for key, weight in weights.items():
        chosen = key
        running += weight
        if running >= threshold:
            return key
    return chosen


def clamp(value, low, high):
    """Keep a value inside an inclusive range."""
    return max(low, min(high, value))


def fmt_kg(value):
    """Format a kilogram or rupee amount for a DECIMAL(10,2) column."""
    return "{:.2f}".format(round(value, 2))


def fmt_ratio(value):
    """Format a per-student ratio for a DECIMAL(6,3) column."""
    return "{:.3f}".format(value)


def fmt_ts(moment):
    """Format a timestamp the way the seed contract requires."""
    return moment.strftime("%Y-%m-%d %H:%M:%S")


def build_event_calendar(start, end):
    """Map every date in the window to an (event_type, event_name) pair.

    Ranges are applied from weakest to strongest so that a semester break wins
    over a festival, a festival wins over the campus fest and the fest wins over
    an exam week.
    """
    calendar = {day: ("NONE", "") for day in date_range(start, end)}

    def apply_range(first, last, event_type, event_name):
        for day in date_range(date.fromisoformat(first), date.fromisoformat(last)):
            if day in calendar:
                calendar[day] = (event_type, event_name)

    for first, last, name in EXAM_WEEKS:
        apply_range(first, last, "EXAM", name)
    for first, last, name in CAMPUS_FESTS:
        apply_range(first, last, "FEST", name)
    for day_iso, name in PUBLIC_HOLIDAYS:
        apply_range(day_iso, day_iso, "HOLIDAY", name)
    for first, last, name in SEMESTER_BREAKS:
        apply_range(first, last, "BREAK", name)
    return calendar


def build_weather(rng, start, end):
    """Draw the weather for every service in the window.

    Patiala has one climate, so all three messes share a day. Morning and midday
    are drawn apart in winter and summer because that is where the attendance
    signal actually lives.
    """
    weather = {}
    for day in date_range(start, end):
        day_weather = weighted_choice(rng, WEATHER_BY_MONTH[day.month])
        for meal_type in MEAL_TYPES:
            value = day_weather
            if day.month in (12, 1) and meal_type == "BREAKFAST" and rng.random() < 0.80:
                value = "COLD"
            elif day.month in (12, 1) and meal_type == "LUNCH" and value == "COLD" and rng.random() < 0.50:
                value = "SUNNY"
            elif day.month in (5, 6) and meal_type == "LUNCH" and rng.random() < 0.80:
                value = "HOT"
            elif day.month in (5, 6) and meal_type == "BREAKFAST" and value == "HOT" and rng.random() < 0.45:
                value = "SUNNY"
            weather[(day, meal_type)] = value
    return weather


def build_messes(rng):
    """Create the three messes with a cost per kilogram between 55 and 70 INR."""
    messes = []
    for mess_id, name, location, registered, hostel, prefix, manager_id, _, _ in MESS_DEFS:
        messes.append(
            Mess(
                id=mess_id,
                name=name,
                location=location,
                registered=registered,
                hostel=hostel,
                roll_prefix=prefix,
                manager_user_id=manager_id,
                cost_per_kg=round(rng.uniform(55.0, 70.0), 2),
            )
        )
    return messes


def build_food_items():
    """Create the fixed dish catalogue in contract order."""
    return [
        FoodItem(index + 1, name, category, popularity)
        for index, (name, category, popularity) in enumerate(FOOD_ITEM_DEFS)
    ]


def build_people(rng, messes):
    """Create the user and student rosters, demo accounts first inside each mess."""
    users = []
    students = []
    used_emails = set()

    users.append((ADMIN_USER_ID, ADMIN_NAME, ADMIN_EMAIL, ADMIN_PASSWORD, "ADMIN", "", "true"))
    used_emails.add(ADMIN_EMAIL)
    for mess_id, _, _, _, _, _, manager_id, manager_name, manager_email in MESS_DEFS:
        users.append((manager_id, manager_name, manager_email, MANAGER_PASSWORD,
                      "MESS_MANAGER", str(mess_id), "true"))
        used_emails.add(manager_email)

    next_user_id = len(MESS_DEFS) + 2
    next_student_id = 1
    for mess in messes:
        demo_names = [(email, name) for demo_mess, email, name in DEMO_STUDENT_DEFS
                      if demo_mess == mess.id]
        for index in range(mess.registered):
            roll_number = "{}{:03d}".format(mess.roll_prefix, index + 1)
            if index < len(demo_names):
                email, full_name = demo_names[index]
            else:
                full_name = "{} {}".format(rng.choice(FIRST_NAMES), rng.choice(LAST_NAMES))
                email = unique_email(full_name, used_emails)
            used_emails.add(email)
            year_of_study = weighted_choice(rng, {1: 0.28, 2: 0.27, 3: 0.24, 4: 0.21})
            users.append((next_user_id, full_name, email, STUDENT_PASSWORD, "STUDENT", "", "true"))
            students.append(
                Student(
                    id=next_student_id,
                    user_id=next_user_id,
                    roll_number=roll_number,
                    hostel=mess.hostel,
                    mess_id=mess.id,
                    year_of_study=year_of_study,
                    # Weight for the without-replacement draw of who eats at a service.
                    appetite=rng.uniform(0.45, 1.75),
                )
            )
            next_user_id += 1
            next_student_id += 1
    return users, students


def unique_email(full_name, used_emails):
    """Build a first.last address, adding a counter when the name is already taken."""
    first, last = full_name.lower().split(" ", 1)
    base = "{}.{}".format(first, last.replace(" ", ""))
    candidate = "{}@fwms.local".format(base)
    suffix = 2
    while candidate in used_emails:
        candidate = "{}{}@fwms.local".format(base, suffix)
        suffix += 1
    return candidate


def build_menu_cycle(rng, messes):
    """Build the weekly menu rotation each mess falls back on.

    Every mess gets its own rotation so the three of them are not identical, which
    is what lets a per-mess model learn different popularity mixes.
    """
    cycle = {}
    for mess in messes:
        breakfast = [rng.choice(BREAKFAST_POOL) for _ in range(7)]
        lunch_curry = rng.sample(CURRY_POOL, len(CURRY_POOL)) + rng.sample(CURRY_POOL, 2)
        dinner_curry = rng.sample(CURRY_POOL, len(CURRY_POOL)) + rng.sample(CURRY_POOL, 2)
        lunch_dal = [rng.choice(DAL_POOL) for _ in range(7)]
        dinner_dal = [rng.choice(DAL_POOL) for _ in range(7)]
        for weekday in range(7):
            cycle[(mess.id, weekday, "BREAKFAST")] = (breakfast[weekday],)
            cycle[(mess.id, weekday, "LUNCH")] = (lunch_curry[weekday], lunch_dal[weekday])
            cycle[(mess.id, weekday, "DINNER")] = (dinner_curry[weekday], dinner_dal[weekday])
    return cycle


def compose_menu(rng, cycle, mess, day, meal_type, event_type, items_by_name):
    """Pick the dishes served at one meal and the optional menu note."""
    weekday = day.weekday()
    base = cycle[(mess.id, weekday, meal_type)]
    festive = event_type in ("HOLIDAY", "FEST")
    note = ""

    if meal_type == "BREAKFAST":
        main_dish = base[0]
        if festive and rng.random() < 0.45:
            main_dish = "Chole Bhature"
            note = "Festival special menu"
        elif rng.random() < 0.25:
            main_dish = rng.choice(BREAKFAST_POOL)
        names = [main_dish]
        if rng.random() < 0.35:
            second = rng.choice(BREAKFAST_POOL)
            if second != main_dish:
                names.append(second)
    else:
        curry, dal = base
        roll = rng.random()
        if festive and rng.random() < 0.50:
            names = [rng.choice(FESTIVE_MAIN_POOL), dal]
            note = "Festival special menu"
            if names[0] != "Veg Biryani":
                names.append(rng.choice(RICE_POOL))
        elif roll < 0.12:
            names = ["Veg Biryani", dal]
        elif roll < 0.20:
            names = ["Khichdi", "Kadhi"]
        else:
            if rng.random() < 0.28:
                curry = rng.choice(CURRY_POOL)
            if rng.random() < 0.22:
                dal = rng.choice(DAL_POOL)
            names = [curry, dal, rng.choice(RICE_POOL)]
        if rng.random() < 0.80:
            names.append("Roti")

    dessert_chance = 0.80 if festive else (0.65 if weekday == 6 else 0.06)
    if rng.random() < dessert_chance:
        names.append(rng.choice(DESSERT_POOL))
        if festive and not note:
            note = "Festival special menu"

    deduped = []
    for name in names:
        if name not in deduped:
            deduped.append(name)
    return tuple(items_by_name[name] for name in deduped), note


def menu_popularity(menu):
    """Average the dish popularity scores, weighted by how much each course matters."""
    total_weight = 0.0
    total_score = 0.0
    for item in menu:
        weight = CATEGORY_POPULARITY_WEIGHT[item.category]
        total_weight += weight
        total_score += weight * item.popularity
    if total_weight == 0.0:
        return 0.0
    return total_score / total_weight


def event_attendance_factor(rng, event_type, meal_type):
    """Scale attendance for holidays, breaks, exams and the campus fest."""
    if event_type == "HOLIDAY":
        return rng.uniform(0.30, 0.60)
    if event_type == "BREAK":
        return rng.uniform(0.20, 0.30)
    if event_type == "EXAM":
        return rng.uniform(1.04, 1.08)
    if event_type == "FEST":
        return rng.uniform(0.62, 0.75) if meal_type == "DINNER" else rng.uniform(0.90, 1.00)
    return 1.0


def simulate_meal(rng, mess, day, meal_type, weather, event_type, event_name,
                  cycle, items_by_name, meal_id, is_history):
    """Run the attendance and booking model for one service."""
    menu, note = compose_menu(rng, cycle, mess, day, meal_type, event_type, items_by_name)
    popularity = menu_popularity(menu)

    rate = BASE_ATTENDANCE_RATE[meal_type]
    rate *= WEEKDAY_ATTENDANCE_FACTOR.get((day.weekday(), meal_type), 1.0)
    rate *= WEATHER_ATTENDANCE_FACTOR[weather][meal_type]
    rate *= event_attendance_factor(rng, event_type, meal_type)
    rate *= 1.0 + 0.08 * popularity
    rate *= rng.gauss(1.0, 0.035)
    rate = clamp(rate, 0.04, 0.98)

    attendance = int(round(mess.registered * rate))
    # Students book ahead, then some skip and a few walk in without booking.
    realisation = rng.uniform(0.93, 1.02)
    bookings = int(round(attendance / realisation))
    bookings = int(clamp(bookings, 1, mess.registered))

    cutoff_at = (datetime.combine(day, MEAL_START_TIMES[meal_type])
                 - timedelta(hours=BOOKING_CUTOFF_HOURS))

    return Meal(
        id=meal_id,
        mess_id=mess.id,
        meal_date=day,
        meal_type=meal_type,
        weather=weather,
        event_type=event_type,
        event_name=event_name,
        registered=mess.registered,
        cutoff_at=cutoff_at,
        menu=menu,
        menu_note=note,
        popularity=popularity,
        attendance=attendance,
        bookings=bookings,
        is_history=is_history,
    )


def distribute(total, weights):
    """Split a total across weights so the rounded parts add back to the total."""
    weight_sum = sum(weights)
    if weight_sum <= 0.0 or not weights:
        return [0.0 for _ in weights]
    parts = [round(total * weight / weight_sum, 2) for weight in weights]
    drift = round(total - sum(parts), 2)
    parts[0] = max(0.0, round(parts[0] + drift, 2))
    return parts


def simulate_service(rng, meal, before_go_live):
    """Fill in preparation, serving and waste for a historical service."""
    per_student = BASE_SERVED_KG_PER_STUDENT[meal.meal_type]
    per_student *= 1.0 + 0.10 * meal.popularity
    per_student *= rng.gauss(1.0, 0.04)
    per_student = clamp(per_student, 0.06, 0.34)
    true_demand = meal.attendance * per_student

    if before_go_live:
        # Manual estimating: a deliberate cushion on most days, an occasional shortfall.
        if rng.random() < 0.05:
            prepared = true_demand * rng.uniform(0.88, 0.97)
        else:
            prepared = true_demand * rng.uniform(1.15, 1.30)
    else:
        # Forecast driven: the estimate carries model error, the cushion on top is small.
        forecast = true_demand * rng.gauss(1.0, 0.05)
        prepared = max(forecast, 1.0) * rng.uniform(1.03, 1.08)

    prepared = max(prepared, 1.0)
    spoilage = 0.0
    if rng.random() < 0.01:
        spoilage = prepared * rng.uniform(0.08, 0.22)

    available = max(prepared - spoilage, 0.0)
    served = min(true_demand, available * 0.995)
    leftover = max(available - served, 0.0)

    plate_rate = clamp(0.065 - 0.020 * meal.popularity + rng.gauss(0.0, 0.006), 0.04, 0.09)
    plate_waste = served * plate_rate

    meal.served_kg = round(served, 2)
    meal.prepared_kg = round(prepared, 2)
    meal.leftover_kg = round(leftover, 2)
    meal.spoilage_kg = round(spoilage, 2)
    meal.plate_waste_kg = round(plate_waste, 2)

    mass_weights = [CATEGORY_MASS_WEIGHT[item.category] for item in meal.menu]
    prepared_parts = distribute(meal.prepared_kg, mass_weights)
    # Unpopular dishes come back from the counter in larger quantities.
    leftover_weights = [
        CATEGORY_MASS_WEIGHT[item.category] * (1.0 + 0.30 * (-item.popularity))
        for item in meal.menu
    ]
    leftover_parts = distribute(meal.leftover_kg, leftover_weights)

    meal.prepared_by_item = {}
    meal.leftover_by_item = {}
    for index, item in enumerate(meal.menu):
        meal.prepared_by_item[item.id] = prepared_parts[index]
        meal.leftover_by_item[item.id] = min(leftover_parts[index], prepared_parts[index])


def build_attendance_rows(rng, meal, roster, next_id, marked_ceiling):
    """Create per-student booking rows for one service inside the attendance window.

    The students who booked are drawn without replacement using the Efraimidis and
    Spirakis weighted sampling key, so the regular eaters show up more often while
    the count still matches the meal's booking total exactly.
    """
    keyed = []
    for student in roster:
        draw = rng.random()
        keyed.append((draw ** (1.0 / student.appetite), student))
    keyed.sort(key=lambda pair: pair[0], reverse=True)

    booked_count = min(meal.bookings, len(roster))
    decisions = {}
    for _, student in keyed[:booked_count]:
        decisions[student.id] = True
    remaining = [student for _, student in keyed[booked_count:]]
    decline_count = min(len(remaining), int(round(len(remaining) * 0.12)))
    for student in rng.sample(remaining, decline_count) if decline_count else []:
        decisions[student.id] = False

    latest = min(meal.cutoff_at - timedelta(minutes=10), marked_ceiling)
    earliest = latest - timedelta(hours=48)
    span_minutes = int((latest - earliest).total_seconds() // 60)

    rows = []
    for student in roster:
        if student.id not in decisions:
            continue
        marked_at = earliest + timedelta(minutes=rng.randint(0, span_minutes))
        rows.append((
            next_id,
            meal.id,
            student.id,
            "true" if decisions[student.id] else "false",
            fmt_ts(marked_at),
        ))
        next_id += 1
    return rows, next_id


def build_donation(rng, meal, mess, donation_id, history_end):
    """Turn a large kitchen surplus into a donation record with a realistic timeline."""
    service_end = datetime.combine(meal.meal_date, MEAL_START_TIMES[meal.meal_type]) + timedelta(hours=1, minutes=30)
    reported_at = service_end + timedelta(minutes=rng.randint(5, 45))
    available_until = reported_at + timedelta(hours=rng.randint(3, 5))

    recent = (history_end - meal.meal_date).days <= 2
    status = weighted_choice(rng, RECENT_DONATION_OUTCOMES if recent else SETTLED_DONATION_OUTCOMES)

    if status in DONATION_STAGES:
        reached = DONATION_STAGES.index(status)
    elif status == "CANCELLED":
        reached = DONATION_STAGES.index("ACCEPTED")
    else:
        reached = DONATION_STAGES.index("NGO_NOTIFIED")

    stamps = {"REPORTED": reported_at}
    if reached >= 1:
        stamps["NGO_NOTIFIED"] = reported_at + timedelta(minutes=rng.randint(2, 12))
    if reached >= 2:
        stamps["ACCEPTED"] = stamps["NGO_NOTIFIED"] + timedelta(minutes=rng.randint(8, 45))
    if reached >= 3:
        stamps["PICKUP_SCHEDULED"] = stamps["ACCEPTED"] + timedelta(minutes=rng.randint(5, 25))
    if reached >= 4:
        stamps["PICKED_UP"] = stamps["PICKUP_SCHEDULED"] + timedelta(minutes=rng.randint(30, 95))
    if reached >= 5:
        stamps["COMPLETED"] = stamps["PICKED_UP"] + timedelta(minutes=rng.randint(15, 40))

    ngo_id = "" if status == "REPORTED" else str(rng.randint(1, len(NGO_DEFS)))
    dish_names = ", ".join(item.name for item in meal.menu[:3])
    description = "Surplus cooked {} from {} service: {}".format(
        "breakfast" if meal.meal_type == "BREAKFAST" else meal.meal_type.lower(),
        meal.meal_date.isoformat(),
        dish_names,
    )
    quantity = round(meal.leftover_kg * rng.uniform(0.85, 1.00), 2)

    return (
        donation_id,
        mess.id,
        meal.id,
        description,
        fmt_kg(quantity),
        fmt_ts(available_until),
        "{} service counter, {}".format(mess.name, mess.location),
        ngo_id,
        status,
        fmt_ts(stamps["REPORTED"]),
        fmt_ts(stamps["NGO_NOTIFIED"]) if "NGO_NOTIFIED" in stamps else "",
        fmt_ts(stamps["ACCEPTED"]) if "ACCEPTED" in stamps else "",
        fmt_ts(stamps["PICKUP_SCHEDULED"]) if "PICKUP_SCHEDULED" in stamps else "",
        fmt_ts(stamps["PICKED_UP"]) if "PICKED_UP" in stamps else "",
        fmt_ts(stamps["COMPLETED"]) if "COMPLETED" in stamps else "",
        mess.manager_user_id,
        DONATION_NOTES.get(status, ""),
    )


def build_inventory(rng, messes, ingredient_ids, end_date):
    """Create a current stock position per mess and ingredient."""
    rows = []
    row_id = 1
    for mess in messes:
        for name, unit in INGREDIENT_DEFS:
            stock_factor, reorder_factor, unit_cost = INVENTORY_PROFILE[name]
            reorder_level = mess.registered * stock_factor * reorder_factor
            stock = mess.registered * stock_factor * rng.uniform(0.85, 1.15)
            if rng.random() < 0.20:
                # A fifth of the lines sit below the reorder level so the low stock view has content.
                stock = reorder_level * rng.uniform(0.40, 0.90)
            updated_at = datetime.combine(end_date, time(6, 30)) - timedelta(
                hours=rng.randint(0, 36), minutes=rng.randint(0, 59)
            )
            rows.append((
                row_id,
                mess.id,
                ingredient_ids[name],
                fmt_kg(stock),
                fmt_kg(reorder_level),
                fmt_kg(unit_cost * rng.uniform(0.94, 1.06)),
                fmt_ts(updated_at),
            ))
            row_id += 1
    return rows


def write_csv(out_dir, filename, rows):
    """Write one seed CSV with its contract header and return the row count."""
    path = out_dir / filename
    with path.open("w", newline="", encoding="utf-8") as handle:
        writer = csv.writer(handle, lineterminator="\n")
        writer.writerow(CSV_COLUMNS[filename])
        writer.writerows(rows)
    return len(rows)


def print_report(out_dir, counts, meals, history_start, history_end, go_live, future_end):
    """Print the row counts and the sanity checks the sprint contract asks for."""
    print("Seed data written to {}".format(out_dir))
    print("History {} to {}, future {} to {}, go-live {}".format(
        history_start.isoformat(), history_end.isoformat(),
        (history_end + timedelta(days=1)).isoformat(), future_end.isoformat(),
        go_live.isoformat(),
    ))
    print("")
    print("Rows per file")
    for filename in FILE_ORDER:
        print("  {:<30} {:>8}".format(filename, counts[filename]))

    buckets = {
        meal_type: {"weekday": [0, 0], "regular": [0, 0], "all": [0, 0]}
        for meal_type in MEAL_TYPES
    }
    for meal in meals:
        if not meal.is_history:
            continue
        bucket = buckets[meal.meal_type]
        bucket["all"][0] += meal.attendance
        bucket["all"][1] += meal.registered
        if meal.event_type == "NONE":
            bucket["regular"][0] += meal.attendance
            bucket["regular"][1] += meal.registered
            if meal.meal_date.weekday() < 5:
                bucket["weekday"][0] += meal.attendance
                bucket["weekday"][1] += meal.registered

    print("")
    print("Attendance rate by meal type")
    print("  {:<12}{:>18}{:>16}{:>18}".format(
        "meal type", "regular weekdays", "regular days", "all history days"))
    for meal_type in MEAL_TYPES:
        bucket = buckets[meal_type]
        values = []
        for key in ("weekday", "regular", "all"):
            served, registered = bucket[key]
            values.append(served / registered if registered else 0.0)
        print("  {:<12}{:>18.3f}{:>16.3f}{:>18.3f}".format(meal_type, *values))

    periods = {
        "Before go-live": [0, 0.0, 0.0],
        "After go-live": [0, 0.0, 0.0],
    }
    for meal in meals:
        if not meal.is_history:
            continue
        key = "Before go-live" if meal.meal_date < go_live else "After go-live"
        bucket = periods[key]
        bucket[0] += 1
        bucket[1] += meal.attendance
        bucket[2] += meal.leftover_kg + meal.plate_waste_kg + meal.spoilage_kg

    print("")
    print("Waste per student served")
    print("  {:<16}{:>8}{:>18}{:>16}{:>24}".format(
        "period", "meals", "students served", "waste kg", "kg per student served"))
    per_student = {}
    for key in ("Before go-live", "After go-live"):
        meals_count, students_served, waste_kg = periods[key]
        ratio = waste_kg / students_served if students_served else 0.0
        per_student[key] = ratio
        print("  {:<16}{:>8}{:>18}{:>16.2f}{:>24.4f}".format(
            key, meals_count, int(students_served), waste_kg, ratio))
    before = per_student["Before go-live"]
    after = per_student["After go-live"]
    reduction = (before - after) / before * 100.0 if before else 0.0
    print("  Reduction after go-live: {:.1f} percent".format(reduction))


def main(argv=None):
    """Generate every seed CSV and print the sanity report."""
    args = parse_args(argv)
    out_dir = resolve_output_dir(args.out)
    rng = Random(RANDOM_SEED)

    end_date = args.end_date
    history_end = end_date - timedelta(days=1)
    history_start = shift_months(history_end, -HISTORY_MONTHS) + timedelta(days=1)
    future_end = end_date + timedelta(days=FUTURE_DAYS)
    go_live = shift_months(end_date, -GO_LIVE_MONTHS_BEFORE_END)
    attendance_window_start = end_date - timedelta(days=ATTENDANCE_WINDOW_PAST_DAYS)
    # Nobody can have marked a booking later than the simulated present.
    marked_ceiling = datetime.combine(end_date, time(9, 0))

    messes = build_messes(rng)
    users, students = build_people(rng, messes)
    food_items = build_food_items()
    items_by_name = {item.name: item for item in food_items}
    ingredient_ids = {name: index + 1 for index, (name, _) in enumerate(INGREDIENT_DEFS)}
    cycle = build_menu_cycle(rng, messes)
    calendar = build_event_calendar(history_start, future_end)
    weather = build_weather(rng, history_start, future_end)

    roster_by_mess = defaultdict(list)
    for student in students:
        roster_by_mess[student.mess_id].append(student)

    meals = []
    meal_rows = []
    menu_rows = []
    menu_item_rows = []
    preparation_rows = []
    consumption_rows = []
    waste_rows = []
    attendance_rows = []
    donation_rows = []
    history_rows = []

    meal_id = 1
    menu_id = 1
    menu_item_id = 1
    preparation_id = 1
    consumption_id = 1
    waste_id = 1
    attendance_id = 1
    donation_id = 1

    for day in date_range(history_start, future_end):
        event_type, event_name = calendar[day]
        is_history = day <= history_end
        for mess in messes:
            for meal_type in MEAL_TYPES:
                meal = simulate_meal(
                    rng, mess, day, meal_type, weather[(day, meal_type)],
                    event_type, event_name, cycle, items_by_name, meal_id, is_history,
                )
                meals.append(meal)
                meal_id += 1

                meal_rows.append((
                    meal.id, meal.mess_id, meal.meal_date.isoformat(), meal.meal_type,
                    meal.weather, meal.event_type, meal.event_name, meal.registered,
                    fmt_ts(meal.cutoff_at),
                ))
                menu_rows.append((menu_id, meal.id, meal.menu_note, mess.manager_user_id))
                for item in meal.menu:
                    menu_item_rows.append((menu_item_id, menu_id, item.id))
                    menu_item_id += 1
                menu_id += 1

                if not is_history:
                    continue

                simulate_service(rng, meal, meal.meal_date < go_live)

                for item in meal.menu:
                    preparation_rows.append((
                        preparation_id, meal.id, item.id,
                        fmt_kg(meal.prepared_by_item[item.id]), mess.manager_user_id,
                    ))
                    preparation_id += 1

                consumption_rows.append((
                    consumption_id, meal.id, meal.attendance, meal.bookings,
                    fmt_kg(meal.served_kg), mess.manager_user_id,
                ))
                consumption_id += 1

                for item in meal.menu:
                    quantity = meal.leftover_by_item[item.id]
                    if quantity < 0.05:
                        continue
                    waste_rows.append((
                        waste_id, meal.id, item.id, "KITCHEN_LEFTOVER", fmt_kg(quantity),
                        "Prepared quantity above the demand actually served",
                        mess.manager_user_id,
                    ))
                    waste_id += 1

                if meal.plate_waste_kg >= 0.05:
                    least_liked = min(meal.menu, key=lambda item: item.popularity)
                    waste_rows.append((
                        waste_id, meal.id, least_liked.id, "PLATE_WASTE",
                        fmt_kg(meal.plate_waste_kg),
                        "Food returned on plates after service",
                        mess.manager_user_id,
                    ))
                    waste_id += 1

                if meal.spoilage_kg >= 0.05:
                    spoiled_item = rng.choice(meal.menu)
                    waste_rows.append((
                        waste_id, meal.id, spoiled_item.id, "SPOILAGE",
                        fmt_kg(meal.spoilage_kg),
                        "Batch spoiled in storage before service",
                        mess.manager_user_id,
                    ))
                    waste_id += 1

                history_rows.append((
                    meal.mess_id, meal.meal_date.isoformat(), meal.meal_type,
                    WEEKDAY_NAMES[meal.meal_date.weekday()],
                    "|".join(item.name for item in meal.menu),
                    meal.registered, meal.bookings, meal.attendance,
                    fmt_kg(meal.prepared_kg), fmt_kg(meal.served_kg),
                    fmt_kg(meal.plate_waste_kg), fmt_kg(meal.leftover_kg),
                    fmt_kg(meal.spoilage_kg), meal.weather, meal.event_type, meal.event_name,
                ))

                if meal.meal_date >= go_live and meal.leftover_kg > 15.0 and rng.random() < 0.60:
                    donation_rows.append(build_donation(rng, meal, mess, donation_id, history_end))
                    donation_id += 1

    for meal in meals:
        if not (attendance_window_start <= meal.meal_date <= future_end):
            continue
        rows, attendance_id = build_attendance_rows(
            rng, meal, roster_by_mess[meal.mess_id], attendance_id, marked_ceiling
        )
        attendance_rows.extend(rows)

    inventory_rows = build_inventory(rng, messes, ingredient_ids, end_date)

    food_item_ingredient_rows = []
    link_id = 1
    for item in food_items:
        for ingredient_name, qty in RECIPES[item.name]:
            food_item_ingredient_rows.append((
                link_id, item.id, ingredient_ids[ingredient_name], fmt_ratio(qty),
            ))
            link_id += 1

    payloads = {
        "mess.csv": [(m.id, m.name, m.location, fmt_kg(m.cost_per_kg), "true") for m in messes],
        "users.csv": users,
        "students.csv": [(s.id, s.user_id, s.roll_number, s.hostel, s.mess_id,
                          s.year_of_study, "true") for s in students],
        "food_items.csv": [(i.id, i.name, i.category, "true") for i in food_items],
        "ingredients.csv": [(index + 1, name, unit)
                            for index, (name, unit) in enumerate(INGREDIENT_DEFS)],
        "food_item_ingredients.csv": food_item_ingredient_rows,
        "ngos.csv": [(n[0], n[1], n[2], n[3], n[4], n[5], "true") for n in NGO_DEFS],
        "inventory.csv": inventory_rows,
        "meal.csv": meal_rows,
        "menu.csv": menu_rows,
        "menu_items.csv": menu_item_rows,
        "daily_food_preparation.csv": preparation_rows,
        "food_consumption.csv": consumption_rows,
        "food_waste.csv": waste_rows,
        "meal_attendance.csv": attendance_rows,
        "donations.csv": donation_rows,
        "meal_history.csv": history_rows,
    }

    counts = {}
    for filename in FILE_ORDER:
        counts[filename] = write_csv(out_dir, filename, payloads[filename])

    print_report(out_dir, counts, meals, history_start, history_end, go_live, future_end)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
