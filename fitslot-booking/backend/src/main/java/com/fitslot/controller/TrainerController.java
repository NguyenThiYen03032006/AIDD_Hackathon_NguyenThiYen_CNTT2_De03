package com.fitslot.controller;

import com.fitslot.model.Trainer;
import com.fitslot.service.BookingService;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/trainers")
public class TrainerController {
  private final BookingService bookingService;

  public TrainerController(BookingService bookingService) {
    this.bookingService = bookingService;
  }

  @GetMapping
  public Map<String, List<Trainer>> listTrainers() {
    return Map.of("trainers", bookingService.listTrainers());
  }
}
