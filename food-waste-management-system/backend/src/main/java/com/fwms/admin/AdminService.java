package com.fwms.admin;

import com.fwms.admin.AdminDtos.CreateMessRequest;
import com.fwms.admin.AdminDtos.CreateStudentRequest;
import com.fwms.admin.AdminDtos.MessDto;
import com.fwms.admin.AdminDtos.StudentDto;
import com.fwms.admin.AdminDtos.SystemHealthDto;
import com.fwms.admin.AdminDtos.UpdateMessRequest;
import com.fwms.admin.AdminDtos.UpdateStudentRequest;
import com.fwms.analytics.AnalyticsDtos.AttendancePoint;
import com.fwms.analytics.AnalyticsService;
import com.fwms.common.BusinessRuleException;
import com.fwms.common.ConflictException;
import com.fwms.common.NotFoundException;
import com.fwms.donation.DonationRepository;
import com.fwms.feedback.FeedbackRepository;
import com.fwms.meal.MealRepository;
import com.fwms.mess.Mess;
import com.fwms.mess.MessRepository;
import com.fwms.operations.FoodWasteRepository;
import com.fwms.prediction.MlClient;
import com.fwms.prediction.PredictionRepository;
import com.fwms.prediction.PredictionSource;
import com.fwms.student.Student;
import com.fwms.student.StudentRepository;
import com.fwms.user.Role;
import com.fwms.user.User;
import com.fwms.user.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Administrator operations: the mess and student registers, and the health of the whole system. */
@Service
@Transactional(readOnly = true)
public class AdminService {

    /** How far back the accuracy figure on the health page looks. */
    private static final int ACCURACY_DAYS = 90;

    /** "Close enough" for the accuracy figure the report quotes. */
    private static final double ACCURACY_TOLERANCE = 0.05;

    private final MessRepository messes;
    private final StudentRepository students;
    private final UserRepository users;
    private final MealRepository meals;
    private final PredictionRepository predictions;
    private final FoodWasteRepository wastes;
    private final FeedbackRepository feedback;
    private final DonationRepository donations;
    private final AnalyticsService analytics;
    private final MlClient mlClient;
    private final PasswordEncoder passwordEncoder;

    public AdminService(MessRepository messes,
                        StudentRepository students,
                        UserRepository users,
                        MealRepository meals,
                        PredictionRepository predictions,
                        FoodWasteRepository wastes,
                        FeedbackRepository feedback,
                        DonationRepository donations,
                        AnalyticsService analytics,
                        MlClient mlClient,
                        PasswordEncoder passwordEncoder) {
        this.messes = messes;
        this.students = students;
        this.users = users;
        this.meals = meals;
        this.predictions = predictions;
        this.wastes = wastes;
        this.feedback = feedback;
        this.donations = donations;
        this.analytics = analytics;
        this.mlClient = mlClient;
        this.passwordEncoder = passwordEncoder;
    }

    // ---- Messes ----

    public List<MessDto> messes() {
        return messes.findAll().stream()
                .sorted((left, right) -> left.getName().compareToIgnoreCase(right.getName()))
                .map(AdminService::toDto)
                .toList();
    }

    @Transactional
    public MessDto createMess(CreateMessRequest request) {
        if (request.name() == null || request.name().isBlank()) {
            throw new BusinessRuleException("A mess needs a name.");
        }
        boolean duplicate = messes.findAll().stream()
                .anyMatch(existing -> existing.getName().equalsIgnoreCase(request.name().trim()));
        if (duplicate) {
            throw new ConflictException("A mess with that name already exists.");
        }
        Mess mess = new Mess();
        mess.setName(request.name().trim());
        // The records form does not ask for a location, so it defaults to the name rather than
        // failing on a NOT NULL column.
        mess.setLocation(request.location() == null || request.location().isBlank()
                ? request.name().trim() : request.location().trim());
        mess.setRegisteredStudents(request.registeredStudents() == null ? 0
                : Math.max(0, request.registeredStudents()));
        mess.setCostPerKg(BigDecimal.valueOf(request.costPerKg() == null ? 0 : request.costPerKg()));
        mess.setActive(true);
        return toDto(messes.save(mess));
    }

    @Transactional
    public MessDto updateMess(Long messId, UpdateMessRequest request) {
        Mess mess = messes.findById(messId)
                .orElseThrow(() -> new NotFoundException("That mess does not exist."));
        if (request.name() != null && !request.name().isBlank()) {
            mess.setName(request.name().trim());
        }
        if (request.location() != null && !request.location().isBlank()) {
            mess.setLocation(request.location().trim());
        }
        if (request.registeredStudents() != null) {
            mess.setRegisteredStudents(Math.max(0, request.registeredStudents()));
        }
        if (request.costPerKg() != null) {
            mess.setCostPerKg(BigDecimal.valueOf(request.costPerKg()));
        }
        if (request.active() != null) {
            mess.setActive(request.active());
        }
        return toDto(messes.save(mess));
    }

    // ---- Students ----

    public List<StudentDto> students() {
        return students.findAll().stream()
                .sorted((left, right) -> left.getRollNumber().compareToIgnoreCase(right.getRollNumber()))
                .map(AdminService::toDto)
                .toList();
    }

    @Transactional
    public StudentDto createStudent(CreateStudentRequest request) {
        if (request.name() == null || request.name().isBlank()
                || request.email() == null || request.email().isBlank()
                || request.password() == null || request.password().isBlank()
                || request.rollNumber() == null || request.rollNumber().isBlank()
                || request.messId() == null) {
            throw new BusinessRuleException(
                    "A student needs a name, an email, a password, a roll number and a mess.");
        }
        if (users.existsByEmailIgnoreCase(request.email().trim())) {
            throw new ConflictException("An account with that email already exists.");
        }
        if (students.findByRollNumber(request.rollNumber().trim()).isPresent()) {
            throw new ConflictException("A student with that roll number already exists.");
        }
        Mess mess = messes.findById(request.messId())
                .orElseThrow(() -> new NotFoundException("That mess does not exist."));

        User user = new User();
        user.setFullName(request.name().trim());
        user.setEmail(request.email().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(Role.STUDENT);
        user.setActive(true);
        User savedUser = users.save(user);

        Student student = new Student();
        student.setUser(savedUser);
        student.setRollNumber(request.rollNumber().trim());
        student.setHostel(request.hostel() == null || request.hostel().isBlank()
                ? "Unassigned" : request.hostel().trim());
        student.setMess(mess);
        // The records form does not ask for a year, so a new enrolment starts in the first.
        student.setYearOfStudy(request.yearOfStudy() == null ? 1 : request.yearOfStudy());
        student.setActive(true);
        return toDto(students.save(student));
    }

    @Transactional
    public StudentDto updateStudent(Long studentId, UpdateStudentRequest request) {
        Student student = students.findById(studentId)
                .orElseThrow(() -> new NotFoundException("That student does not exist."));
        if (request.messId() != null) {
            Mess mess = messes.findById(request.messId())
                    .orElseThrow(() -> new NotFoundException("That mess does not exist."));
            student.setMess(mess);
        }
        if (request.active() != null) {
            student.setActive(request.active());
            // The sign-in check reads the user record, so deactivating has to reach it too.
            student.getUser().setActive(request.active());
            users.save(student.getUser());
        }
        if (request.hostel() != null && !request.hostel().isBlank()) {
            student.setHostel(request.hostel().trim());
        }
        if (request.yearOfStudy() != null) {
            student.setYearOfStudy(request.yearOfStudy());
        }
        return toDto(students.save(student));
    }

    // ---- System health ----

    public SystemHealthDto systemHealth() {
        mlClient.probeHealth();
        long total = mlClient.totalCalls();
        long failed = mlClient.failedCalls();
        long fallbacks = predictions.countBySource(PredictionSource.FALLBACK);

        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("messes", messes.count());
        counts.put("students", students.count());
        counts.put("users", users.count());
        counts.put("meals", meals.count());
        counts.put("predictions", predictions.count());
        counts.put("wasteRecords", wastes.count());
        counts.put("feedback", feedback.count());
        counts.put("donations", donations.count());

        return new SystemHealthDto(
                mlClient.isUp(),
                mlClient.modelVersion().orElse(null),
                round(mlClient.averageLatencyMs()),
                mlClient.recentLatenciesMs(),
                // Every failed call to the model service produced a rule-based estimate instead,
                // so the failure count and the fallback count measure the same thing from two
                // sides: this run, and the whole stored history.
                fallbacks,
                total == 0 ? 0 : round(failed * 100.0 / total),
                total,
                accuracyWithinTolerance(),
                counts);
    }

    /** The share of forecasts that landed within five percent of the attendance that turned up. */
    private double accuracyWithinTolerance() {
        LocalDate today = LocalDate.now();
        List<AttendancePoint> points = analytics.predictedVsActual(
                messes.findAll().stream().map(Mess::getId).toList(),
                today.minusDays(ACCURACY_DAYS), today);
        List<AttendancePoint> comparable = points.stream()
                .filter(point -> point.predicted() > 0 && point.actual() > 0)
                .toList();
        if (comparable.isEmpty()) {
            return 0;
        }
        long within = comparable.stream()
                .filter(point -> Math.abs(point.actual() - point.predicted())
                        / (double) point.predicted() <= ACCURACY_TOLERANCE)
                .count();
        return round(within * 100.0 / comparable.size());
    }

    private static MessDto toDto(Mess mess) {
        return new MessDto(mess.getId(), mess.getName(), mess.getLocation(),
                mess.getRegisteredStudents(),
                mess.getCostPerKg() == null ? 0 : mess.getCostPerKg().doubleValue(),
                mess.isActive());
    }

    private static StudentDto toDto(Student student) {
        return new StudentDto(
                student.getId(),
                student.getUser().getId(),
                student.getUser().getFullName(),
                student.getUser().getEmail(),
                student.getRollNumber(),
                student.getHostel(),
                student.getMess() == null ? null : student.getMess().getId(),
                student.getMess() == null ? null : student.getMess().getName(),
                student.getYearOfStudy(),
                student.isActive());
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
