package com.fitslot.dto;

import java.util.List;

public record MonthlyReportResponse(
    String month,
    List<MonthlyCategoryReport> categories,
    int totalCheckedInCount,
    int totalCancelledCount,
    long totalRevenue) {}
