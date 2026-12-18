package com.fitslot.controller;

import com.fitslot.dto.MonthlyReportResponse;
import com.fitslot.service.BookingService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
public class ReportController {
  private final BookingService bookingService;

  public ReportController(BookingService bookingService) {
    this.bookingService = bookingService;
  }

  @GetMapping("/monthly")
  public MonthlyReportResponse getMonthlyReport(@RequestParam(required = false) String month) {
    return bookingService.getMonthlyReport(month);
  }
}
