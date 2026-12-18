package com.fitslot.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitslot.controller.BookingController;
import com.fitslot.exception.GlobalExceptionHandler;
import com.fitslot.model.Booking;
import com.fitslot.model.BookingStatus;
import com.fitslot.model.ClassCategory;
import com.fitslot.model.RescheduleLog;
import com.fitslot.model.Trainer;
import com.fitslot.repository.BookingRepository;
import com.fitslot.repository.RescheduleLogRepository;
import com.fitslot.repository.TrainerRepository;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.repository.query.parser.PartTree;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class BookingServiceRescheduleTest {

  private static final LocalDate CONFIGURED_TODAY = LocalDate.of(2026, 12, 22);

  private Map<Long, Booking> bookingStore;
  private List<RescheduleLog> logStore;
  private Trainer yoga60;
  private Trainer yoga90;
  private Trainer fitness60OddPrice;
  private Trainer customRoundDownTrainer;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    bookingStore = new LinkedHashMap<>();
    logStore = new ArrayList<>();
    BookingRepository bookingRepository = createInMemoryBookingRepository(bookingStore);
    RescheduleLogRepository rescheduleLogRepository = createInMemoryLogRepository(logStore);
    TrainerRepository trainerRepository = mock(TrainerRepository.class);
    BookingService bookingService = new BookingService(
        bookingRepository, trainerRepository, rescheduleLogRepository, CONFIGURED_TODAY.toString());
    mockMvc = MockMvcBuilders
        .standaloneSetup(new BookingController(bookingService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();

    yoga60 = trainer(1L, "Nguyen Thu Ha", ClassCategory.YOGA, 185000, 60);
    yoga90 = trainer(2L, "Le Minh Chau", ClassCategory.YOGA, 150000, 90);
    fitness60OddPrice = trainer(6L, "Dang Mai Linh", ClassCategory.FITNESS, 175000, 60);
    customRoundDownTrainer = trainer(7L, "Round Down Trainer", ClassCategory.FITNESS, 123000, 60);

    // Booking #10: eligible BOOKED booking on 2026-12-25 09:00 (trainer 1, 185,000, 60 min)
    bookingStore.put(10L, booking(10L, yoga60, "Nguyen Minh Anh",
        LocalDate.of(2026, 12, 25), LocalTime.of(9, 0), BookingStatus.BOOKED, 0, 0));

    // Booking #11: eligible BOOKED booking with 90-min trainer (150,000)
    bookingStore.put(11L, booking(11L, yoga90, "Le Minh",
        LocalDate.of(2026, 12, 25), LocalTime.of(9, 0), BookingStatus.BOOKED, 0, 0));

    // Booking #12: eligible BOOKED booking with 175,000 price (60 min)
    bookingStore.put(12L, booking(12L, fitness60OddPrice, "Hoang Duc Anh",
        LocalDate.of(2026, 12, 25), LocalTime.of(9, 0), BookingStatus.BOOKED, 0, 0));

    // Booking #13: eligible BOOKED booking with 123,000 price (tests rounding down when remainder < 500)
    bookingStore.put(13L, booking(13L, customRoundDownTrainer, "Round Down Member",
        LocalDate.of(2026, 12, 25), LocalTime.of(9, 0), BookingStatus.BOOKED, 0, 0));

    // Booking #14: already rescheduled 2 times
    bookingStore.put(14L, booking(14L, yoga90, "Dang Quang Vinh",
        LocalDate.of(2026, 12, 27), LocalTime.of(8, 0), BookingStatus.BOOKED, 2, 45000));

    // Booking #15: CHECKED_IN
    bookingStore.put(15L, booking(15L, yoga60, "Checked In Member",
        LocalDate.of(2026, 12, 25), LocalTime.of(14, 0), BookingStatus.CHECKED_IN, 0, 0));

    // Booking #16: CANCELLED
    bookingStore.put(16L, booking(16L, yoga60, "Cancelled Member",
        LocalDate.of(2026, 12, 26), LocalTime.of(11, 0), BookingStatus.CANCELLED, 0, 0));

    // Booking #17: sessionDate == TODAY (2026-12-22)
    bookingStore.put(17L, booking(17L, yoga60, "Today Member",
        CONFIGURED_TODAY, LocalTime.of(15, 0), BookingStatus.BOOKED, 0, 0));

    // Booking #18: sessionDate < TODAY (2026-12-19)
    bookingStore.put(18L, booking(18L, yoga60, "Past Member",
        CONFIGURED_TODAY.minusDays(3), LocalTime.of(19, 0), BookingStatus.BOOKED, 0, 0));

    // Existing trainer schedules on 2026-12-26 for conflict/adjacency tests (trainer 1: yoga60)
    bookingStore.put(20L, booking(20L, yoga60, "Booked Blocker",
        LocalDate.of(2026, 12, 26), LocalTime.of(10, 0), BookingStatus.BOOKED, 0, 0));
    bookingStore.put(21L, booking(21L, yoga60, "CheckedIn Blocker",
        LocalDate.of(2026, 12, 26), LocalTime.of(14, 0), BookingStatus.CHECKED_IN, 0, 0));
    bookingStore.put(22L, booking(22L, yoga60, "Cancelled Slot",
        LocalDate.of(2026, 12, 26), LocalTime.of(16, 0), BookingStatus.CANCELLED, 0, 0));

    // Existing 90-min schedule on 2026-12-26 for trainer 2 (yoga90): 09:00-10:30
    bookingStore.put(23L, booking(23L, yoga90, "Yoga90 Blocker",
        LocalDate.of(2026, 12, 26), LocalTime.of(9, 0), BookingStatus.BOOKED, 0, 0));
  }

  private String payload(String newDate, String newStartTime) {
    String datePart = newDate == null ? "null" : "\"" + newDate + "\"";
    String timePart = newStartTime == null ? "null" : "\"" + newStartTime + "\"";
    return "{\"newDate\":" + datePart + ",\"newStartTime\":" + timePart + "}";
  }

  @Test
  void reschedule_updatesScheduleCountsFeeAndPreservesTrainerAndPrice() throws Exception {
    mockMvc.perform(post("/api/bookings/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-27", "07:00")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.id").value(10))
        .andExpect(jsonPath("$.booking.sessionDate").value("2026-12-27"))
        .andExpect(jsonPath("$.booking.startTime").value("07:00"))
        .andExpect(jsonPath("$.booking.endTime").value("08:00"))
        .andExpect(jsonPath("$.booking.price").value(185000))
        .andExpect(jsonPath("$.booking.trainer.id").value(1))
        .andExpect(jsonPath("$.booking.status").value("BOOKED"))
        .andExpect(jsonPath("$.booking.rescheduleCount").value(1))
        .andExpect(jsonPath("$.booking.rescheduleFee").value(19000))
        .andExpect(jsonPath("$.fee").value(19000))
        .andExpect(jsonPath("$.history", hasSize(1)));

    Booking updated = bookingStore.get(10L);
    assertThat(updated.getSessionDate()).isEqualTo(LocalDate.of(2026, 12, 27));
    assertThat(updated.getStartTime()).isEqualTo(LocalTime.of(7, 0));
    assertThat(updated.getPrice()).isEqualTo(185000);
    assertThat(updated.getTrainer().getId()).isEqualTo(1L);
    assertThat(updated.getRescheduleCount()).isEqualTo(1);
    assertThat(updated.getRescheduleFee()).isEqualTo(19000);
  }

  @Test
  void reschedule_calculatesFeeCorrectlyForEachTimePeriodBoundary() throws Exception {
    // Before 12:00 -> 10%: 150,000 * 10% = 15,000
    mockMvc.perform(post("/api/bookings/11/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-27", "11:30")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(15000));

    // From 12:00 to before 17:00 -> 20%: 150,000 * 20% = 30,000
    mockMvc.perform(post("/api/bookings/11/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-27", "12:00")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(30000));

    // Reset a fresh booking for 16:30 and 17:00 boundary checks
    bookingStore.put(30L, booking(30L, yoga90, "Boundary 1630",
        LocalDate.of(2026, 12, 25), LocalTime.of(9, 0), BookingStatus.BOOKED, 0, 0));
    mockMvc.perform(post("/api/bookings/30/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-27", "16:30")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(30000));

    // From 17:00 onward -> 30%: 150,000 * 30% = 45,000
    mockMvc.perform(post("/api/bookings/30/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-27", "17:00")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(45000));
  }

  @Test
  void reschedule_roundsFeeToNearestThousandWithHalfUp() throws Exception {
    // 175,000 * 10% = 17,500 -> 18,000
    mockMvc.perform(post("/api/bookings/12/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-27", "08:00")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(18000));

    // 175,000 * 30% = 52,500 -> 53,000
    mockMvc.perform(post("/api/bookings/12/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-27", "17:00")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(53000));

    // 123,000 * 10% = 12,300 -> 12,000 (remainder 300 < 500 rounds down)
    mockMvc.perform(post("/api/bookings/13/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-27", "08:00")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(12000));

    // 124,900 * 10% = 12,490 -> 12,000 (remainder 490 < 500 rounds down)
    Trainer trainer124900 = trainer(8L, "T124900", ClassCategory.FITNESS, 124900, 60);
    bookingStore.put(31L, booking(31L, trainer124900, "Edge 490",
        LocalDate.of(2026, 12, 25), LocalTime.of(9, 0), BookingStatus.BOOKED, 0, 0));
    mockMvc.perform(post("/api/bookings/31/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-27", "08:00")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(12000));
  }

  @Test
  void reschedule_accumulatesRescheduleFeeAndCountAcrossTwoReschedules() throws Exception {
    // 1st reschedule: 185,000 @ 07:00 (10% = 18,500 -> 19,000)
    mockMvc.perform(post("/api/bookings/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-27", "07:00")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(19000))
        .andExpect(jsonPath("$.booking.rescheduleCount").value(1))
        .andExpect(jsonPath("$.booking.rescheduleFee").value(19000));

    // 2nd reschedule: 185,000 @ 17:00 (30% = 55,500 -> 56,000), cumulative = 75,000
    mockMvc.perform(post("/api/bookings/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-28", "17:00")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(56000))
        .andExpect(jsonPath("$.booking.rescheduleCount").value(2))
        .andExpect(jsonPath("$.booking.rescheduleFee").value(75000))
        .andExpect(jsonPath("$.history", hasSize(2)));
  }

  @Test
  void reschedule_rejectsThirdRescheduleWithConflict() throws Exception {
    mockMvc.perform(post("/api/bookings/14/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-28", "10:00")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    assertThat(bookingStore.get(14L).getRescheduleCount()).isEqualTo(2);
    assertThat(logStore).isEmpty();
  }

  @Test
  void reschedule_rejectsInvalidDateFormatAndImpossibleDateWithBadRequest() throws Exception {
    for (String badDate : List.of("2026/12/27", "27-12-2026", "2026-02-29", "2026-02-30", "2026-04-31", "not-a-date", "")) {
      mockMvc.perform(post("/api/bookings/10/reschedule")
              .contentType(MediaType.APPLICATION_JSON)
              .content(payload(badDate, "10:00")))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.error").value(not(emptyString())));
    }

    mockMvc.perform(post("/api/bookings/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload(null, "10:00")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value(not(emptyString())));
  }

  @Test
  void reschedule_rejectsNewDateOnOrBeforeTodayWithBadRequest() throws Exception {
    // newDate == TODAY (2026-12-22)
    mockMvc.perform(post("/api/bookings/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-22", "10:00")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    // newDate < TODAY (2026-12-21)
    mockMvc.perform(post("/api/bookings/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-21", "10:00")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value(not(emptyString())));
  }

  @Test
  void reschedule_enforcesSevenDayWindowFromOriginalDateAndRejectsUnchangedSchedule() throws Exception {
    // Booking #10 original sessionDate = 2026-12-25. +8 days = 2027-01-02 -> 400
    mockMvc.perform(post("/api/bookings/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2027-01-02", "10:00")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    // Identical date and time -> 400
    mockMvc.perform(post("/api/bookings/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-25", "09:00")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    // Exactly +7 days = 2027-01-01 -> 200 OK
    mockMvc.perform(post("/api/bookings/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2027-01-01", "10:00")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.sessionDate").value("2027-01-01"));
  }

  @Test
  void reschedule_rejectsInvalidTimeFormatAndNonHalfHourMinutesWithBadRequest() throws Exception {
    for (String badTime : List.of("9:00", "09:00:00", "25:00", "09:15", "09:45", "ab:cd", "")) {
      mockMvc.perform(post("/api/bookings/10/reschedule")
              .contentType(MediaType.APPLICATION_JSON)
              .content(payload("2026-12-27", badTime)))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.error").value(not(emptyString())));
    }

    mockMvc.perform(post("/api/bookings/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-27", null)))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value(not(emptyString())));
  }

  @Test
  void reschedule_enforcesOperatingHours0600To2200For60And90MinuteTrainers() throws Exception {
    // Before 06:00 -> 400
    mockMvc.perform(post("/api/bookings/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-27", "05:30")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    // 60-minute trainer at 21:30 (ends 22:30) -> 400
    mockMvc.perform(post("/api/bookings/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-27", "21:30")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    // 60-minute trainer at 21:00 (ends 22:00) -> 200
    mockMvc.perform(post("/api/bookings/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-27", "21:00")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.endTime").value("22:00"));

    // 90-minute trainer at 21:00 (ends 22:30) -> 400
    mockMvc.perform(post("/api/bookings/11/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-27", "21:00")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    // 90-minute trainer at 20:30 (ends 22:00) -> 200
    mockMvc.perform(post("/api/bookings/11/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-27", "20:30")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.endTime").value("22:00"));
  }

  @Test
  void reschedule_rejectsOverlapWithBookedBooking() throws Exception {
    // Blocker #20 on 2026-12-26 is 10:00-11:00 (BOOKED). 10:30-11:30 overlaps -> 409
    mockMvc.perform(post("/api/bookings/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-26", "10:30")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value(not(emptyString())));
  }

  @Test
  void reschedule_rejectsOverlapWithCheckedInBooking() throws Exception {
    // Blocker #21 on 2026-12-26 is 14:00-15:00 (CHECKED_IN). 13:30-14:30 overlaps -> 409
    mockMvc.perform(post("/api/bookings/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-26", "13:30")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value(not(emptyString())));
  }

  @Test
  void reschedule_allowsSlotOccupiedOnlyByCancelledBooking() throws Exception {
    // Booking #22 on 2026-12-26 is 16:00-17:00 (CANCELLED) -> allowed
    mockMvc.perform(post("/api/bookings/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-26", "16:00")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.sessionDate").value("2026-12-26"))
        .andExpect(jsonPath("$.booking.startTime").value("16:00"));
  }

  @Test
  void reschedule_allowsAdjacentSessionsWithoutOverlap() throws Exception {
    // Blocker #20 is 10:00-11:00 (60 min) -> 09:00-10:00 and 11:00-12:00 are adjacent and allowed
    mockMvc.perform(post("/api/bookings/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-26", "09:00")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.startTime").value("09:00"));

    mockMvc.perform(post("/api/bookings/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-26", "11:00")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.startTime").value("11:00"));

    // Blocker #23 (yoga90) is 09:00-10:30 -> 07:30-09:00 and 10:30-12:00 are adjacent and allowed
    mockMvc.perform(post("/api/bookings/11/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-26", "07:30")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.startTime").value("07:30"));

    mockMvc.perform(post("/api/bookings/11/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-26", "10:30")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.startTime").value("10:30"));
  }

  @Test
  void reschedule_ignoresCurrentBookingDuringConflictCheck() throws Exception {
    // Booking #10 is on 2026-12-25 09:00-10:00. Moving to 09:30-10:30 overlaps its own old slot -> allowed
    mockMvc.perform(post("/api/bookings/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-25", "09:30")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.sessionDate").value("2026-12-25"))
        .andExpect(jsonPath("$.booking.startTime").value("09:30"));
  }

  @Test
  void reschedule_rejectsCheckedInCancelledAndMissingBookings() throws Exception {
    mockMvc.perform(post("/api/bookings/9999/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-27", "10:00")))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    mockMvc.perform(post("/api/bookings/15/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-27", "10:00")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    mockMvc.perform(post("/api/bookings/16/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-27", "10:00")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value(not(emptyString())));
  }

  @Test
  void reschedule_rejectsOriginalDateOnOrBeforeTodayWithConflict() throws Exception {
    // Booking #17 sessionDate == TODAY (2026-12-22)
    mockMvc.perform(post("/api/bookings/17/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-24", "10:00")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    // Booking #18 sessionDate < TODAY (2026-12-19)
    mockMvc.perform(post("/api/bookings/18/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-24", "10:00")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value(not(emptyString())));
  }

  @Test
  void reschedule_persistsAndReturnsChronologicalHistoryAndBookingDetailEndpoint() throws Exception {
    mockMvc.perform(post("/api/bookings/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-27", "07:00")))
        .andExpect(status().isOk());

    mockMvc.perform(post("/api/bookings/10/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2026-12-28", "17:00")))
        .andExpect(status().isOk());

    mockMvc.perform(get("/api/bookings/10"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.id").value(10))
        .andExpect(jsonPath("$.booking.rescheduleCount").value(2))
        .andExpect(jsonPath("$.booking.rescheduleFee").value(75000))
        .andExpect(jsonPath("$.history", hasSize(2)))
        .andExpect(jsonPath("$.history[0].bookingId").value(10))
        .andExpect(jsonPath("$.history[0].oldDate").value("2026-12-25"))
        .andExpect(jsonPath("$.history[0].oldStartTime").value("09:00"))
        .andExpect(jsonPath("$.history[0].newDate").value("2026-12-27"))
        .andExpect(jsonPath("$.history[0].newStartTime").value("07:00"))
        .andExpect(jsonPath("$.history[0].fee").value(19000))
        .andExpect(jsonPath("$.history[0].executedDate").value("2026-12-22"))
        .andExpect(jsonPath("$.history[1].bookingId").value(10))
        .andExpect(jsonPath("$.history[1].oldDate").value("2026-12-27"))
        .andExpect(jsonPath("$.history[1].oldStartTime").value("07:00"))
        .andExpect(jsonPath("$.history[1].newDate").value("2026-12-28"))
        .andExpect(jsonPath("$.history[1].newStartTime").value("17:00"))
        .andExpect(jsonPath("$.history[1].fee").value(56000))
        .andExpect(jsonPath("$.history[1].executedDate").value("2026-12-22"));

    mockMvc.perform(get("/api/bookings/9999"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    mockMvc.perform(get("/api/bookings/abc"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value(not(emptyString())));
  }

  @Test
  void reschedule_usesConfiguredTodayRatherThanHardcodedExamDate() throws Exception {
    LocalDate customToday = LocalDate.of(2027, 2, 15);
    Map<Long, Booking> customBookings = new LinkedHashMap<>();
    List<RescheduleLog> customLogs = new ArrayList<>();
    customBookings.put(50L, booking(50L, yoga60, "Custom Today Booking",
        LocalDate.of(2027, 2, 18), LocalTime.of(10, 0), BookingStatus.BOOKED, 0, 0));
    customBookings.put(51L, booking(51L, yoga60, "Same As Custom Today",
        customToday, LocalTime.of(10, 0), BookingStatus.BOOKED, 0, 0));

    BookingService customService = new BookingService(
        createInMemoryBookingRepository(customBookings),
        mock(TrainerRepository.class),
        createInMemoryLogRepository(customLogs),
        customToday.toString());
    MockMvc customMvc = MockMvcBuilders
        .standaloneSetup(new BookingController(customService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();

    // Original date == customToday -> 409
    customMvc.perform(post("/api/bookings/51/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2027-02-20", "10:00")))
        .andExpect(status().isConflict());

    // newDate == customToday -> 400
    customMvc.perform(post("/api/bookings/50/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2027-02-15", "10:00")))
        .andExpect(status().isBadRequest());

    // Valid reschedule -> executedDate == customToday
    customMvc.perform(post("/api/bookings/50/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload("2027-02-20", "12:00")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fee").value(37000))
        .andExpect(jsonPath("$.history[0].executedDate").value("2027-02-15"));
  }

  @SuppressWarnings("unchecked")
  private static BookingRepository createInMemoryBookingRepository(Map<Long, Booking> backingStore) {
    return (BookingRepository) Proxy.newProxyInstance(
        BookingRepository.class.getClassLoader(),
        new Class<?>[] {BookingRepository.class},
        (proxy, method, args) -> switch (method.getName()) {
          case "findById" -> Optional.ofNullable(backingStore.get(args[0]));
          case "save" -> {
            Booking saved = (Booking) args[0];
            backingStore.put(saved.getId(), saved);
            yield saved;
          }
          case "findByTrainerIdAndSessionDateAndStatusIn" -> {
            Long trainerId = (Long) args[0];
            LocalDate sessionDate = (LocalDate) args[1];
            Collection<BookingStatus> statuses = (Collection<BookingStatus>) args[2];
            yield backingStore.values().stream()
                .filter(b -> b.getTrainer().getId().equals(trainerId))
                .filter(b -> b.getSessionDate().equals(sessionDate))
                .filter(b -> statuses.contains(b.getStatus()))
                .toList();
          }
          default -> throw new UnsupportedOperationException("Unexpected BookingRepository method: " + method.getName());
        });
  }

  private static RescheduleLogRepository createInMemoryLogRepository(List<RescheduleLog> backingStore) {
    AtomicLong seq = new AtomicLong(1L);
    return (RescheduleLogRepository) Proxy.newProxyInstance(
        RescheduleLogRepository.class.getClassLoader(),
        new Class<?>[] {RescheduleLogRepository.class},
        (proxy, method, args) -> {
          if ("save".equals(method.getName())) {
            RescheduleLog log = (RescheduleLog) args[0];
            if (log.getId() == null) {
              log.setId(seq.getAndIncrement());
            }
            backingStore.add(log);
            return log;
          }
          if ("findByBookingIdOrderByIdAsc".equals(method.getName())) {
            // Validate Spring Data derived query property names against RescheduleLog
            new PartTree(method.getName(), RescheduleLog.class);
            Long bookingId = (Long) args[0];
            return backingStore.stream()
                .filter(l -> bookingId.equals(l.getBookingId()))
                .sorted(Comparator.comparing(RescheduleLog::getId))
                .toList();
          }
          throw new UnsupportedOperationException("Unexpected RescheduleLogRepository method: " + method.getName());
        });
  }

  private static Trainer trainer(Long id, String name, ClassCategory category, int price, int minutes) {
    Trainer trainer = new Trainer();
    trainer.setId(id);
    trainer.setName(name);
    trainer.setCategory(category);
    trainer.setSessionPrice(price);
    trainer.setSessionMinutes(minutes);
    return trainer;
  }

  private static Booking booking(
      Long id,
      Trainer trainer,
      String memberName,
      LocalDate sessionDate,
      LocalTime startTime,
      BookingStatus status,
      int rescheduleCount,
      int rescheduleFee) {
    Booking booking = new Booking();
    booking.setId(id);
    booking.setTrainer(trainer);
    booking.setMemberName(memberName);
    booking.setSessionDate(sessionDate);
    booking.setStartTime(startTime);
    booking.setPrice(trainer.getSessionPrice());
    booking.setStatus(status);
    booking.setRescheduleCount(rescheduleCount);
    booking.setRescheduleFee(rescheduleFee);
    return booking;
  }
}
