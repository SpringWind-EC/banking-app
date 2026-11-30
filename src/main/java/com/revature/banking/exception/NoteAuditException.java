package com.revature.banking.exception;

public class NoteAuditException extends DataAccessException {
    private final String noteId;

    public NoteAuditException(String noteId, Throwable cause) {
        super("Account note " + noteId + " was saved. Its activity log could not be confirmed.", cause);
        this.noteId = noteId;
    }

    public String getNoteId() {
        return noteId;
    }
}
