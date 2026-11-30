package com.revature.banking.dao;

import com.revature.banking.model.AccountNote;
import java.util.List;

public interface AccountNoteDAO {
    String createAccountNote(AccountNote accountNote);

    List<AccountNote> getAccountNoteById(Long id);
}
