package com.revature.banking.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

public record NoteSearch(
        Long accountId,
        Long employeeId,
        Instant fromInclusive,
        Instant toExclusive,
        List<String> tags,
        TagMatch match) {

    public NoteSearch {
        tags = List.copyOf(tags);
        Objects.requireNonNull(match, "match");
    }

    public enum TagMatch {
        ANY, ALL
    }
}