package com.revature.banking.dao;

import com.revature.banking.model.AccountNote;
import com.revature.banking.model.NoteSearch;

import java.util.List;

public interface AccountNoteDAO {

    String createAccountNote(AccountNote accountNote);

    List<AccountNote> getAccountNote();

    List<AccountNote> getAccountNoteById(Long id);

    List<AccountNote> getAccountNoteByTag(String... tags);

    List<AccountNote> searchNotes(NoteSearch search);

    List<String> findDistinctTags();

    List<Long> findOpenFlag();
}
