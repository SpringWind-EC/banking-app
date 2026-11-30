package com.revature.banking.service;

import com.revature.banking.dao.ActivityLogDAO;
import com.revature.banking.model.ActivityLog;
import com.revature.banking.model.LogSearch;
import com.revature.banking.exception.DataAccessException;
import com.revature.banking.model.ActivityLog;
import com.revature.banking.model.ActivityLog.Action;

import java.time.Instant;
import java.util.*;

public class ActivityLogService {

    private final ActivityLogDAO activityLogDAO;

    public ActivityLogService(ActivityLogDAO activityLogDAO) {
        this.activityLogDAO = activityLogDAO;
    }

    public String createActivityLog(ActivityLog activityLog) {
        return activityLogDAO.createAcctivityLog(activityLog);
    }

    public List<ActivityLog> searchLogs(LogSearch search) {
        return activityLogDAO.searchLogs(search);
    }
}
