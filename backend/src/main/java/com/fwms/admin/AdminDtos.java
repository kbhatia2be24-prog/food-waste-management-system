package com.fwms.admin;

import java.util.List;
import java.util.Map;

/** The admin screens: records, system health and the model's state. */
public final class AdminDtos {

    private AdminDtos() {
    }

    public record MessDto(
            Long id,
            String name,
            String location,
            int registeredStudents,
            double costPerKg,
            boolean active) {
    }

    public record CreateMessRequest(
            String name,
            String location,
            Integer registeredStudents,
            Double costPerKg) {
    }

    /** Every field optional: the records table sends only what the admin changed. */
    public record UpdateMessRequest(
            String name,
            String location,
            Integer registeredStudents,
            Double costPerKg,
            Boolean active) {
    }

    public record StudentDto(
            Long studentId,
            Long userId,
            String name,
            String email,
            String rollNumber,
            String hostel,
            Long messId,
            String messName,
            Integer yearOfStudy,
            boolean active) {
    }

    public record CreateStudentRequest(
            String name,
            String email,
            String password,
            String rollNumber,
            String hostel,
            Long messId,
            Integer yearOfStudy) {
    }

    public record UpdateStudentRequest(Long messId, Boolean active, String hostel, Integer yearOfStudy) {
    }

    /**
     * What the system-health page reports. The model figures come from the live client rather than
     * a stored table, so a restart resets them; that is the honest reading of "recent".
     */
    public record SystemHealthDto(
            boolean mlServiceUp,
            String modelTrainedAt,
            double avgPredictionLatencyMs,
            List<Long> recentLatenciesMs,
            long fallbackCount,
            double fallbackRatePercent,
            long totalPredictionRequests,
            double attendanceWithinFivePercent,
            Map<String, Long> recordCounts) {
    }
}
