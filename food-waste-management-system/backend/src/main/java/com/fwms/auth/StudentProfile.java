package com.fwms.auth;

/** The student record attached to a profile, present only for the STUDENT role. */
public record StudentProfile(
        Long id,
        String rollNumber,
        String hostel,
        Integer yearOfStudy) {
}
