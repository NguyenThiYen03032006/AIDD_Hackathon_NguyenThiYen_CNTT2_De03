package com.fitslot.dto;

import com.fitslot.model.ClassCategory;

public record MonthlyCategoryReport(
    ClassCategory category,
    int checkedInCount,
    int cancelledCount,
    long revenue) {}
