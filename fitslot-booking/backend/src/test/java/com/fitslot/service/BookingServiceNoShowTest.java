package com.fitslot.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitslot.controller.BookingController;
import com.fitslot.controller.ReportController;
import com.fitslot.exception.GlobalExceptionHandler;
import com.fitslot.model.Booking;
import com.fitslot.model.BookingStatus;
import com.fitslot.model.CancelledBy;
import com.fitslot.model.ClassCategory;
import com.fitslot.model.Trainer;
import com.fitslot.repository.BookingRepository;
import com.fitslot.repository.RescheduleLogRepository;
import com.fitslot.repository.TrainerRepository;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class BookingServiceNoShowTest {

  private static final LocalDate CONFIGURED_TODAY = LocalDate.of(2026, 12, 22);

  private Map<Long, Booking> bookingStore;
  private BookingService bookingService;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    bookingStore = new LinkedHashMap<>();
    BookingRepository bookingRepository = createInMemoryBookingRepository(bookingStore);
    bookingService = new BookingService(
        bookingRepository, mock(TrainerRepository.class), mock(RescheduleLogRepository.class), CONFIGURED_TODAY.toString());
    mockMvc = MockMvcBuilders
        .standaloneSetup(new BookingController(bookingService), new ReportController(bookingService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();

    Trainer boxing60 = trainer(3L, "Pham Quoc Dung", ClassCategory.BOXING, 250000, 60);
    Trainer yoga60 = trainer(1L, "Nguyen Thu Ha", ClassCategory.YOGA, 185000, 60);

    // #14: Past BOOKED candidate (2026-12-19 < 2026-12-22)
    bookingStore.put(14L, booking(14L, boxing60, "Cao Minh Tri",
        LocalDate.of(2026, 12, 19), LocalTime.of(19, 0), BookingStatus.BOOKED, 0));

    // #1: Same-day BOOKED (2026-12-22 == TODAY)
    bookingStore.put(1L, booking(1L, yoga60, "Today Member",
        CONFIGURED_TODAY, LocalTime.of(7, 0), BookingStatus.BOOKED, 0));

    // #2: Future BOOKED (2026-12-24 > TODAY)
    bookingStore.put(2L, booking(2L, boxing60, "Future Member",
        LocalDate.of(2026, 12, 24), LocalTime.of(18, 0), BookingStatus.BOOKED, 0));

    // #11: Past CHECKED_IN
    bookingStore.put(11L, booking(11L, yoga60, "CheckedIn Member",
        LocalDate.of(2026, 12, 21), LocalTime.of(17, 0), BookingStatus.CHECKED_IN, 0));

    // #6: Past CANCELLED
    bookingStore.put(6L, booking(6L, yoga60, "Cancelled Member",
        LocalDate.of(2026, 12, 20), LocalTime.of(18, 0), BookingStatus.CANCELLED, 0));
  }

  @Test
  void noShow_doesNotAutoConvertAtStartupOrWhenListingBookings() {
    assertThat(BookingStatus.values()).containsExactly(
        BookingStatus.BOOKED, BookingStatus.CHECKED_IN, BookingStatus.CANCELLED);
    assertThat(bookingStore.get(14L).getStatus()).isEqualTo(BookingStatus.BOOKED);
    assertThat(bookingService.listBookings(null, null).stream()
        .filter(b -> b.getId().equals(14L))
        .findFirst()
        .orElseThrow()
        .getStatus()).isEqualTo(BookingStatus.BOOKED);
  }

  @Test
  void noShow_confirmsPastBookedCandidateAndBlocksSubsequentActions() throws Exception {
    mockMvc.perform(post("/api/bookings/14/no-show"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.id").value(14))
        .andExpect(jsonPath("$.booking.status").value("CANCELLED"))
        .andExpect(jsonPath("$.booking.cancelFee").value(250000))
        .andExpect(jsonPath("$.booking.refundAmount").value(0))
        .andExpect(jsonPath("$.booking.cancelledBy").value("MEMBER"))
        .andExpect(jsonPath("$.booking.cancelledDate").value("2026-12-22"));

    Booking updated = bookingStore.get(14L);
    assertThat(updated.getStatus()).isEqualTo(BookingStatus.CANCELLED);
    assertThat(updated.getCancelFee()).isEqualTo(250000);
    assertThat(updated.getRefundAmount()).isZero();
    assertThat(updated.getCancelledBy()).isEqualTo(CancelledBy.MEMBER);
    assertThat(updated.getCancelledDate()).isEqualTo(CONFIGURED_TODAY);

    // After conversion, check-in, reschedule, cancel, and no-show again must return 409
    mockMvc.perform(post("/api/bookings/14/check-in"))
        .andExpect(status().isConflict());
    mockMvc.perform(post("/api/bookings/14/reschedule")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"newDate\":\"2026-12-25\",\"newStartTime\":\"10:00\"}"))
        .andExpect(status().isConflict());
    mockMvc.perform(post("/api/bookings/14/cancel")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"cancelledBy\":\"MEMBER\"}"))
        .andExpect(status().isConflict());
    mockMvc.perform(post("/api/bookings/14/no-show"))
        .andExpect(status().isConflict());
  }

  @Test
  void noShow_rejectsSameDayAndFutureBookingsWithConflict() throws Exception {
    mockMvc.perform(post("/api/bookings/1/no-show"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    mockMvc.perform(post("/api/bookings/2/no-show"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    assertThat(bookingStore.get(1L).getStatus()).isEqualTo(BookingStatus.BOOKED);
    assertThat(bookingStore.get(2L).getStatus()).isEqualTo(BookingStatus.BOOKED);
  }

  @Test
  void noShow_rejectsCheckedInCancelledAndMissingBookings() throws Exception {
    mockMvc.perform(post("/api/bookings/11/no-show"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    mockMvc.perform(post("/api/bookings/6/no-show"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    mockMvc.perform(post("/api/bookings/9999/no-show"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").value(not(emptyString())));
  }

  @Test
  void noShow_isCountedAsCancelledInMonthlyReportBySessionDate() throws Exception {
    mockMvc.perform(post("/api/bookings/14/no-show"))
        .andExpect(status().isOk());

    mockMvc.perform(get("/api/reports/monthly").param("month", "2026-12"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.categories[?(@.category=='BOXING')].checkedInCount").value(org.hamcrest.Matchers.contains(0)))
        .andExpect(jsonPath("$.categories[?(@.category=='BOXING')].cancelledCount").value(org.hamcrest.Matchers.contains(1)))
        .andExpect(jsonPath("$.categories[?(@.category=='BOXING')].revenue").value(org.hamcrest.Matchers.contains(250000)));
  }

  @Test
  void noShow_usesConfiguredTodayRatherThanHardcodedDate() throws Exception {
    LocalDate customToday = LocalDate.of(2027, 4, 10);
    Trainer boxing60 = trainer(3L, "Pham Quoc Dung", ClassCategory.BOXING, 250000, 60);
    Map<Long, Booking> customStore = new LinkedHashMap<>();
    customStore.put(50L, booking(50L, boxing60, "Past On Custom",
        LocalDate.of(2027, 4, 9), LocalTime.of(10, 0), BookingStatus.BOOKED, 0));
    customStore.put(51L, booking(51L, boxing60, "Same Day On Custom",
        customToday, LocalTime.of(10, 0), BookingStatus.BOOKED, 0));

    BookingService customService = new BookingService(
        createInMemoryBookingRepository(customStore),
        mock(TrainerRepository.class),
        mock(RescheduleLogRepository.class),
        customToday.toString());
    MockMvc customMvc = MockMvcBuilders
        .standaloneSetup(new BookingController(customService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();

    customMvc.perform(post("/api/bookings/51/no-show"))
        .andExpect(status().isConflict());

    customMvc.perform(post("/api/bookings/50/no-show"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.cancelledDate").value("2027-04-10"));
  }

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
          case "findAllByOrderBySessionDateAscStartTimeAscIdAsc" -> backingStore.values().stream()
              .sorted(Comparator.comparing(Booking::getSessionDate)
                  .thenComparing(Booking::getStartTime)
                  .thenComparing(Booking::getId))
              .toList();
          case "findBySessionDateBetween" -> {
            LocalDate start = (LocalDate) args[0];
            LocalDate end = (LocalDate) args[1];
            yield backingStore.values().stream()
                .filter(b -> !b.getSessionDate().isBefore(start) && !b.getSessionDate().isAfter(end))
                .toList();
          }
          default -> throw new UnsupportedOperationException("Unexpected BookingRepository method: " + method.getName());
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
      int rescheduleFee) {
    Booking booking = new Booking();
    booking.setId(id);
    booking.setTrainer(trainer);
    booking.setMemberName(memberName);
    booking.setSessionDate(sessionDate);
    booking.setStartTime(startTime);
    booking.setPrice(trainer.getSessionPrice());
    booking.setStatus(status);
    booking.setRescheduleFee(rescheduleFee);
    return booking;
  }
}
