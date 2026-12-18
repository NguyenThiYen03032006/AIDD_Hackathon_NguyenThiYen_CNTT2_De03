package com.fitslot.controller;

import com.fitslot.dto.BookingDetailsResponse;
import com.fitslot.dto.CancelBookingRequest;
import com.fitslot.dto.CreateBookingRequest;
import com.fitslot.dto.RescheduleBookingRequest;
import com.fitslot.dto.RescheduleBookingResponse;
import com.fitslot.model.Booking;
import com.fitslot.service.BookingService;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {
  private final BookingService bookingService;

  public BookingController(BookingService bookingService) {
    this.bookingService = bookingService;
  }

  @GetMapping
  public Map<String, List<Booking>> listBookings(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String classType) {
    return Map.of("bookings", bookingService.listBookings(status, classType));
  }

  @PostMapping
  public ResponseEntity<Map<String, Booking>> createBooking(@RequestBody CreateBookingRequest request) {
    Booking created = bookingService.createBooking(request);
    return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("booking", created));
  }

  @GetMapping("/{id}")
  public BookingDetailsResponse getBookingDetails(@PathVariable Long id) {
    return bookingService.getBookingDetails(id);
  }

  @PostMapping("/{id}/check-in")
  public Map<String, Booking> checkInBooking(@PathVariable Long id) {
    return Map.of("booking", bookingService.checkInBooking(id));
  }

  @PostMapping("/{id}/reschedule")
  public RescheduleBookingResponse rescheduleBooking(
      @PathVariable Long id,
      @RequestBody(required = false) RescheduleBookingRequest request) {
    return bookingService.rescheduleBooking(id, request);
  }

  @PostMapping("/{id}/cancel")
  public Map<String, Booking> cancelBooking(
      @PathVariable Long id,
      @RequestBody(required = false) CancelBookingRequest request) {
    return Map.of("booking", bookingService.cancelBooking(id, request));
  }

  @PostMapping("/{id}/no-show")
  public Map<String, Booking> confirmNoShow(@PathVariable Long id) {
    return Map.of("booking", bookingService.confirmNoShow(id));
  }
}
