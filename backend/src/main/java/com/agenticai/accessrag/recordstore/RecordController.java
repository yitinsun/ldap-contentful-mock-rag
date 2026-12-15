package com.agenticai.accessrag.recordstore;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/records")
public class RecordController {

    private final RecordStoreService records;

    public RecordController(RecordStoreService records) {
        this.records = records;
    }

    @GetMapping("/users")
    public List<Records.UserAccess> users() {
        return records.listUsers();
    }

    @PostMapping("/users")
    public ResponseEntity<Records.UserAccess> saveUser(@RequestBody Records.UserWrite write) {
        return ResponseEntity.status(201).body(records.saveUser(write));
    }

    @GetMapping("/persons")
    public List<Records.DirectoryPerson> persons() {
        return records.listPersons();
    }

    @PostMapping("/persons")
    public ResponseEntity<Records.DirectoryPerson> savePerson(@RequestBody Records.PersonWrite write) {
        return ResponseEntity.status(201).body(records.savePerson(write));
    }

    @GetMapping("/entries")
    public List<Records.CmsEntry> entries() {
        return records.listEntries();
    }

    @PostMapping("/entries")
    public ResponseEntity<Records.CmsEntry> saveEntry(@RequestBody Records.EntryWrite write) {
        return ResponseEntity.status(201).body(records.saveEntry(write));
    }
}
