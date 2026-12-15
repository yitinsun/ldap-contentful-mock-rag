package com.agenticai.accessrag.recordstore;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.ResultSet;
import java.sql.Timestamp;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RecordStoreServiceTest {

    private JdbcTemplate postgres;
    private JdbcTemplate mysql;
    private RecordStoreService service;

    @BeforeEach
    void setUp() {
        postgres = mock(JdbcTemplate.class);
        mysql = mock(JdbcTemplate.class);
        when(postgres.update(anyString(), any(Object[].class))).thenReturn(1);
        when(mysql.update(anyString(), any(Object[].class))).thenReturn(1);
        service = new RecordStoreService(postgres, mysql, immediate(), immediate());
    }

    @Test
    void rejectsANonPositiveUserId() {
        assertThatThrownBy(() -> service.saveUser(new Records.UserWrite(0L, "a@b.co", "Active", null, null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(RecordStoreService.USER_ID);
    }

    @Test
    void rejectsAnEmailWithoutAt() {
        assertThatThrownBy(() -> service.saveUser(new Records.UserWrite(4L, "not-an-email", "Active", null, null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(RecordStoreService.EMAIL);
    }

    @Test
    void rejectsAHalfFilledAppGrant() {
        assertThatThrownBy(() -> service.saveUser(new Records.UserWrite(4L, "a@b.co", "Active", null, "CRM", " ")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(RecordStoreService.APP_PAIR);
    }

    @Test
    void savesAUserAndReturnsTheStoredShape() {
        Records.UserAccess saved = service.saveUser(new Records.UserWrite(
                42L, " jdoe@example.com ", "Active", "2026-12-01T09:00:00Z", "Basic CRM", "Level 1"));

        assertThat(saved.userId()).isEqualTo(42L);
        assertThat(saved.email()).isEqualTo("jdoe@example.com");
        assertThat(saved.appName()).isEqualTo("Basic CRM");
        verify(postgres, atLeastOnce()).update(anyString(), any(Object[].class));
    }

    @Test
    void rejectsABadGroupName() {
        assertThatThrownBy(() -> service.savePerson(new Records.PersonWrite(
                "jdoe", "jdoe@example.com", "Marketing", "Specialist", "Marketing", List.of("bad group"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(RecordStoreService.GROUPS);
    }

    @Test
    void savesAPerson() {
        Records.DirectoryPerson saved = service.savePerson(new Records.PersonWrite(
                "jdoe", "jdoe@example.com", "Marketing", "Specialist", null, List.of("SG-Marketing-Users")));

        assertThat(saved.ouName()).isEqualTo("Marketing");
        assertThat(saved.groups()).containsExactly("SG-Marketing-Users");
        verify(mysql, atLeastOnce()).update(anyString(), any(Object[].class));
    }

    @Test
    void savesAPublishedEntryByDefault() {
        Records.CmsEntry saved = service.saveEntry(new Records.EntryWrite(
                "policy-finance", "accessPolicy", "Finance", "Need SG-Finance-Read", "Global", null));

        assertThat(saved.published()).isTrue();
        assertThat(saved.contentType()).isEqualTo("accessPolicy");
    }

    @Test
    void rejectsBlankStatusBadTimestampAndBadContentType() {
        assertThatThrownBy(() -> service.saveUser(new Records.UserWrite(4L, "a@b.co", " ", null, null, null)))
                .hasMessage(RecordStoreService.STATUS);
        assertThatThrownBy(() -> service.saveUser(new Records.UserWrite(4L, "a@b.co", "Active", "yesterday", null, null)))
                .hasMessage(RecordStoreService.LAST_LOGIN);
        assertThatThrownBy(() -> service.saveEntry(new Records.EntryWrite("ok", "1bad", "T", "B", "Global", false)))
                .hasMessage(RecordStoreService.CONTENT_TYPE);
    }

    @Test
    void mapsListedRows() throws Exception {
        ResultSet users = mock(ResultSet.class);
        when(users.getLong("user_id")).thenReturn(7L);
        when(users.getString("email")).thenReturn("a@b.co");
        when(users.getString("status")).thenReturn("Active");
        when(users.getTimestamp("last_login")).thenReturn(Timestamp.from(java.time.Instant.parse("2026-12-01T09:00:00Z")));
        when(users.getString("app_name")).thenReturn("CRM");
        when(users.getString("access_level")).thenReturn("Read");
        when(postgres.query(anyString(), any(RowMapper.class))).thenAnswer(invocation -> {
            RowMapper<?> mapper = invocation.getArgument(1);
            return List.of(mapper.mapRow(users, 0));
        });

        ResultSet people = mock(ResultSet.class);
        when(people.getString("sam_account_name")).thenReturn("jdoe");
        when(people.getString("email")).thenReturn("a@b.co");
        when(people.getString("department")).thenReturn("Marketing");
        when(people.getString("title")).thenReturn("Specialist");
        when(people.getString("ou_name")).thenReturn("Marketing");
        when(people.getString("groups")).thenReturn("SG-Marketing-Users");
        ResultSet entries = mock(ResultSet.class);
        when(entries.getString("id")).thenReturn("p1");
        when(entries.getString("content_type")).thenReturn("accessPolicy");
        when(entries.getString("title")).thenReturn("Policy");
        when(entries.getString("body")).thenReturn("Rule");
        when(entries.getString("department_scope")).thenReturn("Global");
        when(entries.getBoolean("published")).thenReturn(true);
        when(mysql.query(anyString(), any(RowMapper.class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            RowMapper<?> mapper = invocation.getArgument(1);
            if (sql.contains("contentful_cms")) {
                return List.of(mapper.mapRow(entries, 0));
            }
            return List.of(mapper.mapRow(people, 0));
        });

        assertThat(service.listUsers()).hasSize(1);
        assertThat(service.listPersons().getFirst().groups()).containsExactly("SG-Marketing-Users");
        assertThat(service.listEntries()).hasSize(1);
    }

    @Test
    void listsPublishedAccessPoliciesOnly() {
        when(mysql.query(anyString(), any(RowMapper.class))).thenReturn(List.of(
                new Records.CmsEntry("draft", "accessPolicy", "Hidden", "x", "Global", false),
                new Records.CmsEntry("guide", "onboardingGuide", "Guide", "x", "Global", true),
                new Records.CmsEntry("live", "accessPolicy", "Live", "rule", "Global", true)));

        assertThat(service.listPublishedAccessPolicies()).extracting(Records.CmsEntry::id).containsExactly("live");
    }

    private static PlatformTransactionManager immediate() {
        return new AbstractPlatformTransactionManager() {
            @Override
            protected Object doGetTransaction() {
                return new Object();
            }

            @Override
            protected void doBegin(Object transaction, TransactionDefinition definition) {
            }

            @Override
            protected void doCommit(DefaultTransactionStatus status) {
            }

            @Override
            protected void doRollback(DefaultTransactionStatus status) {
            }
        };
    }
}
