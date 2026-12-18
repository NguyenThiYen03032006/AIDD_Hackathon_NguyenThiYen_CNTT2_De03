package com.fitslot.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitslot.exception.ApiException;
import com.fitslot.model.Booking;
import com.fitslot.model.BookingStatus;
import com.fitslot.model.ClassCategory;
import com.fitslot.model.Trainer;
import com.fitslot.service.BookingService;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(BookingController.class)
class BookingControllerWebMvcTest {

  @Autowired
  private MockMvc mockMvc;

  @MockBean
  private BookingService bookingService;

  @Test
  void listBookings_bindsClassTypeAndStatusQueryParamsAndSerializesTrainerCategory() throws Exception {
    Trainer yogaTrainer = new Trainer();
    yogaTrainer.setId(1L);
    yogaTrainer.setName("Nguyen Thu Ha");
    yogaTrainer.setCategory(ClassCategory.YOGA);
    yogaTrainer.setSessionPrice(185000);
    yogaTrainer.setSessionMinutes(60);

    Booking yogaBooking = new Booking();
    yogaBooking.setId(1L);
    yogaBooking.setTrainer(yogaTrainer);
    yogaBooking.setMemberName("Nguyen Minh Anh");
    yogaBooking.setSessionDate(LocalDate.of(2026, 12, 22));
    yogaBooking.setStartTime(LocalTime.of(7, 0));
    yogaBooking.setPrice(185000);
    yogaBooking.setStatus(BookingStatus.BOOKED);

    when(bookingService.listBookings("BOOKED", "YOGA")).thenReturn(List.of(yogaBooking));

    mockMvc.perform(get("/api/bookings")
            .param("status", "BOOKED")
            .param("classType", "YOGA"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.bookings", hasSize(1)))
        .andExpect(jsonPath("$.bookings[*].id").value(contains(1)))
        .andExpect(jsonPath("$.bookings[0].trainer.category").value("YOGA"));

    verify(bookingService).listBookings("BOOKED", "YOGA");
  }

  @Test
  void listBookings_returnsBadRequestJsonWhenServiceRejectsInvalidClassType() throws Exception {
    when(bookingService.listBookings(null, "INVALID"))
        .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "Invalid classType filter"));

    mockMvc.perform(get("/api/bookings").param("classType", "INVALID"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value(not(emptyString())));
  }
}
