package com.fwms.student;

import com.fwms.auth.AuthenticatedUser;
import com.fwms.student.StudentDtos.AttendanceRequest;
import com.fwms.student.StudentDtos.BookingHistoryEntry;
import com.fwms.student.StudentDtos.FeedbackDto;
import com.fwms.student.StudentDtos.FeedbackRequest;
import com.fwms.student.StudentDtos.MessSummaryDto;
import com.fwms.student.StudentDtos.WeekMealDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Student", description = "The week's menu, bookings and feedback.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/student")
@PreAuthorize("hasRole('STUDENT')")
public class StudentController {

    private final StudentService studentService;

    public StudentController(StudentService studentService) {
        this.studentService = studentService;
    }

    @Operation(summary = "The coming week's meals, with this student's booking on each")
    @GetMapping("/menu")
    public List<WeekMealDto> menu(@AuthenticationPrincipal AuthenticatedUser principal) {
        return studentService.week(principal.id());
    }

    @Operation(summary = "Book or cancel a meal, until the cutoff")
    @PutMapping("/meals/{mealId}/attendance")
    public WeekMealDto setAttendance(@AuthenticationPrincipal AuthenticatedUser principal,
                                     @PathVariable Long mealId,
                                     @Valid @RequestBody AttendanceRequest request) {
        return studentService.setAttendance(principal.id(), mealId, request.willAttend());
    }

    @Operation(summary = "Rate a served meal, or report a problem with it")
    @PostMapping("/meals/{mealId}/feedback")
    public FeedbackDto addFeedback(@AuthenticationPrincipal AuthenticatedUser principal,
                                   @PathVariable Long mealId,
                                   @Valid @RequestBody FeedbackRequest request) {
        return studentService.addFeedback(principal.id(), mealId, request);
    }

    @Operation(summary = "This student's bookings over the last month")
    @GetMapping("/history")
    public List<BookingHistoryEntry> history(@AuthenticationPrincipal AuthenticatedUser principal) {
        return studentService.history(principal.id());
    }

    @Operation(summary = "This student's own ratings and reported issues")
    @GetMapping("/feedback")
    public List<FeedbackDto> myFeedback(@AuthenticationPrincipal AuthenticatedUser principal) {
        return studentService.myFeedback(principal.id());
    }

    @Operation(summary = "The student's mess: its measured impact and its standing")
    @GetMapping("/mess-summary")
    public MessSummaryDto messSummary(@AuthenticationPrincipal AuthenticatedUser principal) {
        return studentService.messSummary(principal.id());
    }
}
