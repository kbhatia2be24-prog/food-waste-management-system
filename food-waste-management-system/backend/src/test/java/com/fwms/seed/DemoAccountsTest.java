package com.fwms.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assumptions.assumeThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The sign-in screen offers one-click demo accounts with the credentials written into the page. They
 * only work if the seed actually creates those accounts, and nothing else checks that: a chip
 * pointing at an address the seed never creates looks fine in review and fails only when a marker
 * clicks it. One of the four did exactly that — the student chip asked for student@fwms.local while
 * the seed enrols student.a1@fwms.local — which left the student portal unreachable by its own
 * button. This reads both files and compares them.
 */
@DisplayName("The sign-in screen's demo accounts")
class DemoAccountsTest {

    /** Tests run from the backend module, so the rest of the repository is one level up. */
    private static final Path REPO = Path.of("..").toAbsolutePath().normalize();
    private static final Path LOGIN_PAGE = REPO.resolve("frontend/src/pages/Login.jsx");
    private static final Path SEEDED_USERS = REPO.resolve("database/seed/users.csv");

    private record DemoAccount(String label, String email, String password) {
    }

    @Test
    @DisplayName("every advertised account is one the seed really creates")
    void advertisedAccountsExist() throws IOException {
        // A backend-only checkout has neither file; there is then nothing to disagree about.
        assumeThat(Files.exists(LOGIN_PAGE)).isTrue();
        assumeThat(Files.exists(SEEDED_USERS)).isTrue();

        List<DemoAccount> advertised = demoAccounts();
        assertThat(advertised)
                .as("the sign-in screen's DEMO_ACCOUNTS list, parsed from %s", LOGIN_PAGE.getFileName())
                .isNotEmpty();

        Map<String, String[]> seeded = seededUsers();

        List<String> wrong = new ArrayList<>();
        for (DemoAccount account : advertised) {
            String[] row = seeded.get(account.email());
            if (row == null) {
                wrong.add(account.label() + " offers " + account.email()
                        + ", which the seed does not create");
            } else if (!row[0].equals(account.password())) {
                wrong.add(account.label() + " offers the wrong password for " + account.email());
            } else if (!"true".equalsIgnoreCase(row[2])) {
                wrong.add(account.label() + " offers " + account.email() + ", which the seed deactivates");
            }
        }
        assertThat(wrong)
                .as("one-click sign-in buttons that cannot sign in")
                .isEmpty();
    }

    @Test
    @DisplayName("covers all three roles, so each portal has a way in")
    void everyRoleCanBeReached() throws IOException {
        assumeThat(Files.exists(LOGIN_PAGE)).isTrue();
        assumeThat(Files.exists(SEEDED_USERS)).isTrue();

        Map<String, String[]> seeded = seededUsers();
        List<String> roles = demoAccounts().stream()
                .map(account -> seeded.containsKey(account.email()) ? seeded.get(account.email())[1] : "MISSING")
                .distinct()
                .toList();
        assertThat(roles).contains("ADMIN", "MESS_MANAGER", "STUDENT");
    }

    /** The email, password, icon and tone entries the page hard-codes. */
    private static List<DemoAccount> demoAccounts() throws IOException {
        String page = Files.readString(LOGIN_PAGE, StandardCharsets.UTF_8);
        int start = page.indexOf("const DEMO_ACCOUNTS");
        assertThat(start).as("DEMO_ACCOUNTS in the sign-in page").isNotNegative();
        String block = page.substring(start, page.indexOf(']', start) + 1);

        Pattern entry = Pattern.compile(
                "label:\s*'([^']*)'[^}]*?email:\s*'([^']*)'[^}]*?password:\s*'([^']*)'");
        Matcher matcher = entry.matcher(block);
        List<DemoAccount> accounts = new ArrayList<>();
        while (matcher.find()) {
            accounts.add(new DemoAccount(matcher.group(1), matcher.group(2), matcher.group(3)));
        }
        return accounts;
    }

    /** email -> {password, role, active}, read straight from the seed the loader uses. */
    private static Map<String, String[]> seededUsers() throws IOException {
        List<String> lines = Files.readAllLines(SEEDED_USERS, StandardCharsets.UTF_8);
        List<String> header = splitCsv(lines.get(0));
        int email = header.indexOf("email");
        int password = header.indexOf("password");
        int role = header.indexOf("role");
        int active = header.indexOf("active");
        assertThat(List.of(email, password, role, active)).doesNotContain(-1);

        Map<String, String[]> users = new LinkedHashMap<>();
        for (String line : lines.subList(1, lines.size())) {
            if (line.isBlank()) {
                continue;
            }
            List<String> row = splitCsv(line);
            users.put(row.get(email), new String[] {row.get(password), row.get(role), row.get(active)});
        }
        return users;
    }

    /** Enough CSV for this file: quoted fields may hold commas, and quotes are doubled inside them. */
    private static List<String> splitCsv(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char character = line.charAt(i);
            if (character == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    field.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (character == ',' && !quoted) {
                fields.add(field.toString().trim());
                field.setLength(0);
            } else {
                field.append(character);
            }
        }
        fields.add(field.toString().trim());
        return fields;
    }
}
