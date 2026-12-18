package com.fitslot.service;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.repository.query.parser.PartTree;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class BookingServiceMonthlyReportTest {

  private static final LocalDate CONFIGURED_TODAY = LocalDate.of(2026, 12, 22);

  private Map<Long, Booking> bookingStore;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    bookingStore = new LinkedHashMap<>();
    BookingRepository bookingRepository = createInMemoryBookingRepository(bookingStore);
    BookingService bookingService = new BookingService(
        bookingRepository, mock(TrainerRepository.class), mock(RescheduleLogRepository.class), CONFIGURED_TODAY.toString());
    mockMvc = MockMvcBuilders
        .standaloneSetup(new ReportController(bookingService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();

    Trainer yoga1 = trainer(1L, "Nguyen Thu Ha", ClassCategory.YOGA, 185000, 60);
    Trainer yoga2 = trainer(2L, "Le Minh Chau", ClassCategory.YOGA, 150000, 90);
    Trainer boxing3 = trainer(3L, "Pham Quoc Dung", ClassCategory.BOXING, 250000, 60);
    Trainer fitness5 = trainer(5L, "Hoang Gia Bao", ClassCategory.FITNESS, 300000, 60);
    Trainer fitness6 = trainer(6L, "Dang Mai Linh", ClassCategory.FITNESS, 175000, 60);

    // 2026-12 YOGA:
    // #1: BOOKED (with rescheduleFee 45,000) -> MUST be excluded from counts and revenue
    bookingStore.put(1L, booking(1L, yoga2, "Booked Rescheduled", LocalDate.of(2026, 12, 27),
        LocalTime.of(8, 0), BookingStatus.BOOKED, 45000, 0, 0, null, null));
    // #2: CHECKED_IN -> revenue = 185,000
    bookingStore.put(2L, booking(2L, yoga1, "Yoga CheckedIn", LocalDate.of(2026, 12, 15),
        LocalTime.of(7, 0), BookingStatus.CHECKED_IN, 0, 0, 0, null, null));
    // #3: CANCELLED by MEMBER (rescheduleFee 15,000, cancelFee 45,000, refund 105,000) -> revenue = 150,000 + 15,000 - 105,000 = 60,000
    bookingStore.put(3L, booking(3L, yoga2, "Yoga Member Cancel", LocalDate.of(2026, 12, 1),
        LocalTime.of(6, 0), BookingStatus.CANCELLED, 15000, 45000, 105000, CancelledBy.MEMBER, LocalDate.of(2026, 11, 29)));

    // 2026-12 BOXING: only BOOKED -> counts = 0, revenue = 0
    bookingStore.put(4L, booking(4L, boxing3, "Boxing Booked", LocalDate.of(2026, 12, 24),
        LocalTime.of(18, 0), BookingStatus.BOOKED, 0, 0, 0, null, null));

    // 2026-12 FITNESS:
    // #5: CHECKED_IN with rescheduleFee 35,000 -> revenue = 175,000 + 35,000 = 210,000
    bookingStore.put(5L, booking(5L, fitness6, "Fitness CheckedIn", LocalDate.of(2026, 12, 18),
        LocalTime.of(12, 0), BookingStatus.CHECKED_IN, 35000, 0, 0, null, null));
    // #6: CHECKED_IN -> revenue = 300,000
    bookingStore.put(6L, booking(6L, fitness5, "Fitness CheckedIn 2", LocalDate.of(2026, 12, 5),
        LocalTime.of(19, 30), BookingStatus.CHECKED_IN, 0, 0, 0, null, null));
    // #7: CANCELLED by GYM (with rescheduleFee 35,000, refund = 210,000) -> revenue = 175,000 + 35,000 - 210,000 = 0
    bookingStore.put(7L, booking(7L, fitness6, "Fitness Gym Cancel", LocalDate.of(2026, 12, 10),
        LocalTime.of(6, 30), BookingStatus.CANCELLED, 35000, 0, 210000, CancelledBy.GYM, LocalDate.of(2026, 12, 9)));
    // #8: CANCELLED via No-show -> revenue = 300,000 + 0 - 0 = 300,000
    bookingStore.put(8L, booking(8L, fitness5, "Fitness No-show", LocalDate.of(2026, 12, 12),
        LocalTime.of(18, 0), BookingStatus.CANCELLED, 0, 300000, 0, CancelledBy.MEMBER, LocalDate.of(2026, 12, 22)));

    // 2026-11 data (YOGA + FITNESS only, BOXING empty)
    bookingStore.put(9L, booking(9L, yoga2, "Nov Yoga", LocalDate.of(2026, 11, 12),
        LocalTime.of(8, 0), BookingStatus.CHECKED_IN, 0, 0, 0, null, null));
    bookingStore.put(10L, booking(10L, fitness5, "Nov Fitness Cancel", LocalDate.of(2026, 11, 20),
        LocalTime.of(18, 0), BookingStatus.CANCELLED, 0, 150000, 150000, CancelledBy.MEMBER, LocalDate.of(2026, 11, 20)));
  }

  @Test
  void monthlyReport_rejectsMissingOrInvalidMonthWithBadRequest() throws Exception {
    mockMvc.perform(get("/api/reports/monthly"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    for (String badMonth : List.of("", "2026-13", "2026-00", "12-2026", "2026-1", "2026-12-01", "abc")) {
      mockMvc.perform(get("/api/reports/monthly").param("month", badMonth))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.error").value(not(emptyString())));
    }
  }

  @Test
  void monthlyReport_alwaysReturnsAllThreeCategoriesEvenWhenEmpty() throws Exception {
    mockMvc.perform(get("/api/reports/monthly").param("month", "2026-01"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.month").value("2026-01"))
        .andExpect(jsonPath("$.categories", hasSize(3)))
        .andExpect(jsonPath("$.categories[*].category").value(contains("YOGA", "BOXING", "FITNESS")))
        .andExpect(jsonPath("$.categories[*].checkedInCount").value(contains(0, 0, 0)))
        .andExpect(jsonPath("$.categories[*].cancelledCount").value(contains(0, 0, 0)))
        .andExpect(jsonPath("$.categories[*].revenue").value(contains(0, 0, 0)))
        .andExpect(jsonPath("$.totalCheckedInCount").value(0))
        .andExpect(jsonPath("$.totalCancelledCount").value(0))
        .andExpect(jsonPath("$.totalRevenue").value(0));
  }

  @Test
  void monthlyReport_countsCheckedInAndCancelledExcludesBookedAndComputesRevenueBySessionDateMonth() throws Exception {
    mockMvc.perform(get("/api/reports/monthly").param("month", "2026-12"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.month").value("2026-12"))
        .andExpect(jsonPath("$.categories", hasSize(3)))
        .andExpect(jsonPath("$.categories[*].category").value(contains("YOGA", "BOXING", "FITNESS")))
        // YOGA: 1 checkedIn, 1 cancelled (sessionDate Dec 1 even though cancelledDate Nov 29), revenue 185,000 + 60,000 = 245,000
        .andExpect(jsonPath("$.categories[0].checkedInCount").value(1))
        .andExpect(jsonPath("$.categories[0].cancelledCount").value(1))
        .andExpect(jsonPath("$.categories[0].revenue").value(245000))
        // BOXING: only BOOKED -> 0, 0, 0
        .andExpect(jsonPath("$.categories[1].checkedInCount").value(0))
        .andExpect(jsonPath("$.categories[1].cancelledCount").value(0))
        .andExpect(jsonPath("$.categories[1].revenue").value(0))
        // FITNESS: 2 checkedIn (210k + 300k), 2 cancelled (0 + 300k) -> revenue 810,000
        .andExpect(jsonPath("$.categories[2].checkedInCount").value(2))
        .andExpect(jsonPath("$.categories[2].cancelledCount").value(2))
        .andExpect(jsonPath("$.categories[2].revenue").value(810000))
        .andExpect(jsonPath("$.totalCheckedInCount").value(3))
        .andExpect(jsonPath("$.totalCancelledCount").value(3))
        .andExpect(jsonPath("$.totalRevenue").value(1055000));
  }

  @Test
  void monthlyReport_groupsBySessionDateMonthRatherThanCancelledDateMonth() throws Exception {
    // Booking #3 has sessionDate=2026-12-01, cancelledDate=2026-11-29 -> MUST NOT appear in 2026-11
    mockMvc.perform(get("/api/reports/monthly").param("month", "2026-11"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.month").value("2026-11"))
        .andExpect(jsonPath("$.categories[*].category").value(contains("YOGA", "BOXING", "FITNESS")))
        .andExpect(jsonPath("$.categories[0].checkedInCount").value(1))
        .andExpect(jsonPath("$.categories[0].cancelledCount").value(0))
        .andExpect(jsonPath("$.categories[0].revenue").value(150000))
        .andExpect(jsonPath("$.categories[1].checkedInCount").value(0))
        .andExpect(jsonPath("$.categories[1].cancelledCount").value(0))
        .andExpect(jsonPath("$.categories[1].revenue").value(0))
        .andExpect(jsonPath("$.categories[2].checkedInCount").value(0))
        .andExpect(jsonPath("$.categories[2].cancelledCount").value(1))
        .andExpect(jsonPath("$.categories[2].revenue").value(150000))
        .andExpect(jsonPath("$.totalCheckedInCount").value(1))
        .andExpect(jsonPath("$.totalCancelledCount").value(1))
        .andExpect(jsonPath("$.totalRevenue").value(300000));
  }

  private static BookingRepository createInMemoryBookingRepository(Map<Long, Booking> backingStore) {
    return (BookingRepository) Proxy.newProxyInstance(
        BookingRepository.class.getClassLoader(),
        new Class<?>[] {BookingRepository.class},
        (proxy, method, args) -> {
          if ("findBySessionDateBetween".equals(method.getName())) {
            new PartTree(method.getName(), Booking.class);
            LocalDate start = (LocalDate) args[0];
            LocalDate end = (LocalDate) args[1];
            return backingStore.values().stream()
                .filter(b -> !b.getSessionDate().isBefore(start) && !b.getSessionDate().isAfter(end))
                .toList();
          }
          throw new UnsupportedOperationException("Unexpected BookingRepository method: " + method.getName());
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
      int rescheduleFee,
      int cancelFee,
      int refundAmount,
      CancelledBy cancelledBy,
      LocalDate cancelledDate) {
    Booking booking = new Booking();
    booking.setId(id);
    booking.setTrainer(trainer);
    booking.setMemberName(memberName);
    booking.setSessionDate(sessionDate);
    booking.setStartTime(startTime);
    booking.setPrice(trainer.getSessionPrice());
    booking.setStatus(status);
    booking.setRescheduleFee(rescheduleFee);
    booking.setCancelFee(cancelFee);
    booking.setRefundAmount(refundAmount);
    booking.setCancelledBy(cancelledBy);
    booking.setCancelledDate(cancelledDate);
    return booking;
  }
}
