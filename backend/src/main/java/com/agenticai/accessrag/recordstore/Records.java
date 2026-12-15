package com.agenticai.accessrag.recordstore;

import java.util.List;

public final class Records {

    private Records() {}

    public record UserAccess(
            long userId,
            String email,
            String status,
            String lastLogin,
            String appName,
            String accessLevel) {}

    public record DirectoryPerson(
            String samAccountName,
            String email,
            String department,
            String title,
            String ouName,
            List<String> groups) {}

    public record CmsEntry(
            String id,
            String contentType,
            String title,
            String body,
            String departmentScope,
            boolean published) {}

    public record UserWrite(
            Long userId,
            String email,
            String status,
            String lastLogin,
            String appName,
            String accessLevel) {}

    public record PersonWrite(
            String samAccountName,
            String email,
            String department,
            String title,
            String ouName,
            List<String> groups) {}

    public record EntryWrite(
            String id,
            String contentType,
            String title,
            String body,
            String departmentScope,
            Boolean published) {}
}
