package com.revature.banking.dao;

import java.util.List;

import com.revature.banking.model.AccountNote;
import com.revature.banking.model.ActivityLog;
import com.revature.banking.model.NoteSearch;
import com.revature.banking.model.LogSearch;

public interface ActivityLogDAO {
    String createAcctivityLog(ActivityLog activityLog);

    List<ActivityLog> searchLogs(LogSearch search);
}
