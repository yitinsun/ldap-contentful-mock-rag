package com.agenticai.accessrag.recordstore;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RecordControllerTest {

    private final RecordStoreService records = mock(RecordStoreService.class);
    private final RecordController controller = new RecordController(records);

    @Test
    void listsAndSavesEachStore() {
        var user = new Records.UserAccess(4L, "a@b.co", "Active", null, null, null);
        var person = new Records.DirectoryPerson("jdoe", "a@b.co", "Marketing", "", "Marketing", List.of());
        var entry = new Records.CmsEntry("p1", "accessPolicy", "T", "B", "Global", true);
        when(records.listUsers()).thenReturn(List.of(user));
        when(records.listPersons()).thenReturn(List.of(person));
        when(records.listEntries()).thenReturn(List.of(entry));
        when(records.saveUser(org.mockito.ArgumentMatchers.any())).thenReturn(user);
        when(records.savePerson(org.mockito.ArgumentMatchers.any())).thenReturn(person);
        when(records.saveEntry(org.mockito.ArgumentMatchers.any())).thenReturn(entry);

        assertThat(controller.users()).containsExactly(user);
        assertThat(controller.persons()).containsExactly(person);
        assertThat(controller.entries()).containsExactly(entry);
        assertThat(controller.saveUser(new Records.UserWrite(4L, "a@b.co", "Active", null, null, null)).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
        assertThat(controller.savePerson(new Records.PersonWrite("jdoe", "a@b.co", "Marketing", "", null, List.of())).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
        assertThat(controller.saveEntry(new Records.EntryWrite("p1", "accessPolicy", "T", "B", "Global", true)).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
    }
}
