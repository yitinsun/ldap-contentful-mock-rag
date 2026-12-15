package com.agenticai.accessrag.recordstore;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

@Service
public class RecordStoreService {

    static final String USER_ID = "userId must be a positive number";
    static final String EMAIL = "email is required";
    static final String STATUS = "status is required";
    static final String APP_PAIR = "appName and accessLevel must both be set";
    static final String LAST_LOGIN = "lastLogin must be an ISO-8601 timestamp";
    static final String SAM = "samAccountName is required";
    static final String DEPARTMENT = "department is required";
    static final String GROUPS = "groups must be simple names";
    static final String ENTRY_ID = "id is required";
    static final String CONTENT_TYPE = "contentType is required";
    static final String TITLE = "title is required";
    static final String BODY = "body is required";
    static final String SCOPE = "departmentScope is required";

    private static final Pattern SIMPLE_NAME = Pattern.compile("[A-Za-z0-9_-]{1,128}");
    private static final Pattern CONTENT_TYPE_NAME = Pattern.compile("[A-Za-z][A-Za-z0-9]{0,63}");

    private final JdbcTemplate postgres;
    private final JdbcTemplate mysql;
    private final TransactionTemplate postgresTx;
    private final TransactionTemplate mysqlTx;

    public RecordStoreService(
            @Qualifier("jdbcTemplate") JdbcTemplate postgres,
            @Qualifier("mysqlJdbcTemplate") JdbcTemplate mysql,
            @Qualifier("transactionManager") PlatformTransactionManager postgresTx,
            @Qualifier("mysqlTx") PlatformTransactionManager mysqlTx) {
        this.postgres = postgres;
        this.mysql = mysql;
        this.postgresTx = new TransactionTemplate(postgresTx);
        this.mysqlTx = new TransactionTemplate(mysqlTx);
    }

    public Records.UserAccess saveUser(Records.UserWrite write) {
        long userId = requireUserId(write.userId());
        String email = requireEmail(write.email());
        String status = requireText(write.status(), STATUS);
        String appName = blankToNull(write.appName());
        String accessLevel = blankToNull(write.accessLevel());
        if ((appName == null) != (accessLevel == null)) {
            throw new IllegalArgumentException(APP_PAIR);
        }
        Timestamp lastLogin = parseLastLogin(write.lastLogin());
        String lastLoginText = lastLogin == null ? null : lastLogin.toInstant().toString();

        postgresTx.executeWithoutResult(statusTx -> {
            postgres.update("""
                    INSERT INTO users (user_id, email, status, last_login)
                    VALUES (?, ?, ?, ?)
                    ON CONFLICT (user_id) DO UPDATE
                    SET email = EXCLUDED.email, status = EXCLUDED.status, last_login = EXCLUDED.last_login
                    """, userId, email, status, lastLogin);
            if (appName != null) {
                postgres.update("DELETE FROM app_permissions WHERE user_id = ? AND app_name = ?", userId, appName);
                postgres.update(
                        "INSERT INTO app_permissions (user_id, app_name, access_level) VALUES (?, ?, ?)",
                        userId, appName, accessLevel);
            }
        });
        return new Records.UserAccess(userId, email, status, lastLoginText, appName, accessLevel);
    }

    public List<Records.UserAccess> listUsers() {
        return postgres.query("""
                SELECT u.user_id, u.email, u.status, u.last_login, a.app_name, a.access_level
                FROM users u
                LEFT JOIN app_permissions a ON a.user_id = u.user_id
                ORDER BY u.user_id, a.app_name
                """, (rs, row) -> new Records.UserAccess(
                rs.getLong("user_id"),
                rs.getString("email"),
                rs.getString("status"),
                rs.getTimestamp("last_login") == null ? null : rs.getTimestamp("last_login").toInstant().toString(),
                rs.getString("app_name"),
                rs.getString("access_level")));
    }

    public Records.DirectoryPerson savePerson(Records.PersonWrite write) {
        String sam = requireSimple(write.samAccountName(), SAM);
        String email = requireEmail(write.email());
        String department = requireText(write.department(), DEPARTMENT);
        String title = write.title() == null ? "" : write.title().trim();
        String ouName = blankToNull(write.ouName());
        if (ouName == null) {
            ouName = department;
        }
        List<String> groups = normalizeGroups(write.groups());
        String ouDn = "OU=" + ouName + ",DC=corp,DC=example,DC=com";
        String storedOu = ouName;

        mysqlTx.executeWithoutResult(statusTx -> {
            mysql.update("""
                    INSERT INTO ldap_directory.organizational_units (dn, ou_name) VALUES (?, ?)
                    ON DUPLICATE KEY UPDATE ou_name = VALUES(ou_name)
                    """, ouDn, storedOu);
            mysql.update("""
                    INSERT INTO ldap_directory.persons (sam_account_name, email, department, title, ou_dn)
                    VALUES (?, ?, ?, ?, ?)
                    ON DUPLICATE KEY UPDATE email = VALUES(email), department = VALUES(department),
                        title = VALUES(title), ou_dn = VALUES(ou_dn)
                    """, sam, email, department, title, ouDn);
            mysql.update("DELETE FROM ldap_directory.group_membership WHERE sam_account_name = ?", sam);
            for (String group : groups) {
                String groupDn = "CN=" + group + ",OU=Groups,DC=corp,DC=example,DC=com";
                mysql.update("""
                        INSERT INTO ldap_directory.security_groups (cn, dn) VALUES (?, ?)
                        ON DUPLICATE KEY UPDATE dn = VALUES(dn)
                        """, group, groupDn);
                mysql.update(
                        "INSERT INTO ldap_directory.group_membership (sam_account_name, group_cn) VALUES (?, ?)",
                        sam, group);
            }
        });
        return new Records.DirectoryPerson(sam, email, department, title, storedOu, groups);
    }

    public List<Records.DirectoryPerson> listPersons() {
        return mysql.query("""
                SELECT p.sam_account_name, p.email, p.department, p.title,
                       COALESCE(ou.ou_name, '') AS ou_name,
                       GROUP_CONCAT(m.group_cn ORDER BY m.group_cn SEPARATOR ', ') AS `groups`
                FROM ldap_directory.persons p
                LEFT JOIN ldap_directory.organizational_units ou ON ou.dn = p.ou_dn
                LEFT JOIN ldap_directory.group_membership m ON m.sam_account_name = p.sam_account_name
                GROUP BY p.sam_account_name, p.email, p.department, p.title, ou.ou_name
                ORDER BY p.sam_account_name
                """, (rs, row) -> new Records.DirectoryPerson(
                rs.getString("sam_account_name"),
                rs.getString("email"),
                rs.getString("department"),
                rs.getString("title"),
                rs.getString("ou_name"),
                splitGroups(rs.getString("groups"))));
    }

    public Records.CmsEntry saveEntry(Records.EntryWrite write) {
        String id = requireSimple(write.id(), ENTRY_ID);
        String contentType = requireContentType(write.contentType());
        String title = requireText(write.title(), TITLE);
        String body = requireText(write.body(), BODY);
        String scope = requireText(write.departmentScope(), SCOPE);
        boolean published = write.published() == null || write.published();
        String typeName = contentType;

        mysqlTx.executeWithoutResult(statusTx -> {
            mysql.update("""
                    INSERT INTO contentful_cms.content_types (id, name) VALUES (?, ?)
                    ON DUPLICATE KEY UPDATE name = VALUES(name)
                    """, contentType, typeName);
            mysql.update("""
                    INSERT INTO contentful_cms.entries (id, content_type, title, body, department_scope, published)
                    VALUES (?, ?, ?, ?, ?, ?)
                    ON DUPLICATE KEY UPDATE content_type = VALUES(content_type), title = VALUES(title),
                        body = VALUES(body), department_scope = VALUES(department_scope), published = VALUES(published)
                    """, id, contentType, title, body, scope, published);
        });
        return new Records.CmsEntry(id, contentType, title, body, scope, published);
    }

    public List<Records.CmsEntry> listEntries() {
        return mysql.query("""
                SELECT id, content_type, title, body, department_scope, published
                FROM contentful_cms.entries
                ORDER BY id
                """, (rs, row) -> new Records.CmsEntry(
                rs.getString("id"),
                rs.getString("content_type"),
                rs.getString("title"),
                rs.getString("body"),
                rs.getString("department_scope"),
                rs.getBoolean("published")));
    }

    public List<Records.CmsEntry> listPublishedAccessPolicies() {
        return listEntries().stream()
                .filter(entry -> entry.published() && "accessPolicy".equals(entry.contentType()))
                .toList();
    }

    private static long requireUserId(Long userId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException(USER_ID);
        }
        return userId;
    }

    private static String requireEmail(String email) {
        if (email == null || !email.contains("@") || email.isBlank()) {
            throw new IllegalArgumentException(EMAIL);
        }
        return email.trim();
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    private static String requireSimple(String value, String message) {
        if (value == null || !SIMPLE_NAME.matcher(value.trim()).matches()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    private static String requireContentType(String value) {
        if (value == null || !CONTENT_TYPE_NAME.matcher(value.trim()).matches()) {
            throw new IllegalArgumentException(RecordStoreService.CONTENT_TYPE);
        }
        return value.trim();
    }

    private static List<String> normalizeGroups(List<String> groups) {
        if (groups == null || groups.isEmpty()) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        for (String group : groups) {
            if (group == null || group.isBlank()) {
                continue;
            }
            for (String part : group.split(",")) {
                String name = part.trim();
                if (name.isEmpty()) {
                    continue;
                }
                if (!SIMPLE_NAME.matcher(name).matches()) {
                    throw new IllegalArgumentException(GROUPS);
                }
                names.add(name);
            }
        }
        return List.copyOf(names);
    }

    private static List<String> splitGroups(String groups) {
        if (groups == null || groups.isBlank()) {
            return List.of();
        }
        return Arrays.stream(groups.split(", ")).filter(part -> !part.isBlank()).toList();
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static Timestamp parseLastLogin(String lastLogin) {
        if (lastLogin == null || lastLogin.isBlank()) {
            return null;
        }
        try {
            return Timestamp.from(OffsetDateTime.parse(lastLogin.trim()).toInstant());
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(LAST_LOGIN);
        }
    }
}
