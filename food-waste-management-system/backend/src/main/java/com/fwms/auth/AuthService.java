package com.fwms.auth;

import com.fwms.audit.AuditService;
import com.fwms.common.UnauthorizedException;
import com.fwms.mess.Mess;
import com.fwms.student.Student;
import com.fwms.student.StudentRepository;
import com.fwms.user.Role;
import com.fwms.user.User;
import com.fwms.user.UserRepository;
import java.time.Instant;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Signs users in and assembles the profile both {@code /login} and {@code /me} return. */
@Service
public class AuthService {

    /**
     * A wrong email, a wrong password and a deactivated account all produce this one message, so the
     * endpoint cannot be used to discover which accounts exist.
     */
    private static final String REJECTED = "Email or password is incorrect.";

    private final UserRepository users;
    private final StudentRepository students;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuditService audit;

    public AuthService(UserRepository users,
                       StudentRepository students,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       AuditService audit) {
        this.users = users;
        this.students = students;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        User user = users.findByEmailIgnoreCase(request.email().strip())
                .orElseThrow(() -> new UnauthorizedException(REJECTED));
        // The password is still checked for an inactive account so that both paths cost the same.
        boolean passwordMatches = passwordEncoder.matches(request.password(), user.getPasswordHash());
        if (!passwordMatches || !user.isActive()) {
            throw new UnauthorizedException(REJECTED);
        }
        Instant issuedAt = Instant.now();
        String token = jwtService.issue(user.getId(), user.getRole(), issuedAt);
        // Only successful sign-ins are logged, and never the submitted credentials: a log of
        // failed attempts with emails in it would itself be a list of accounts worth attacking.
        audit.record(user, "LOGIN", "User", user.getId(), null);
        return new LoginResponse(token, jwtService.expiryFrom(issuedAt), toProfile(user));
    }

    @Transactional(readOnly = true)
    public UserProfile profile(Long userId) {
        User user = users.findById(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new UnauthorizedException("Your session is no longer valid. Sign in again."));
        return toProfile(user);
    }

    /** Looks up the principal a verified token refers to, or empty when the account cannot sign in. */
    @Transactional(readOnly = true)
    public Optional<AuthenticatedUser> principal(Long userId) {
        return users.findById(userId)
                .filter(User::isActive)
                .map(user -> new AuthenticatedUser(user.getId(), user.getEmail(), user.getRole(), messIdOf(user)));
    }

    private UserProfile toProfile(User user) {
        Student student = user.getRole() == Role.STUDENT
                ? students.findByUserId(user.getId()).orElse(null)
                : null;
        // A manager is scoped by the mess on their own record; a student by the mess on theirs.
        // An admin is scoped to none, so the mess fields stay null.
        Mess mess = student != null ? student.getMess() : user.getMess();
        StudentProfile studentProfile = student == null
                ? null
                : new StudentProfile(student.getId(), student.getRollNumber(), student.getHostel(),
                        student.getYearOfStudy());
        return new UserProfile(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole(),
                mess == null ? null : mess.getId(),
                mess == null ? null : mess.getName(),
                mess == null ? null : mess.getLocation(),
                studentProfile);
    }

    private Long messIdOf(User user) {
        if (user.getRole() == Role.STUDENT) {
            return students.findByUserId(user.getId()).map(student -> student.getMess().getId()).orElse(null);
        }
        return user.getMess() == null ? null : user.getMess().getId();
    }
}
