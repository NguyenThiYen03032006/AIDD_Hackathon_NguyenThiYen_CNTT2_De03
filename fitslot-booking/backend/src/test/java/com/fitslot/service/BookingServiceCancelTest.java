package com.fitslot.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fitslot.controller.BookingController;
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
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class BookingServiceCancelTest {

  private static final LocalDate CONFIGURED_TODAY = LocalDate.of(2026, 12, 22);

  private Map<Long, Booking> bookingStore;
  private Trainer yoga60;
  private Trainer yoga90;
  private Trainer fitness60Odd;
  private Trainer fitnessRoundDown;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    bookingStore = new LinkedHashMap<>();
    BookingRepository bookingRepository = createInMemoryBookingRepository(bookingStore);
    TrainerRepository trainerRepository = createInMemoryTrainerRepository();
    BookingService bookingService = new BookingService(
        bookingRepository, trainerRepository, mock(RescheduleLogRepository.class), CONFIGURED_TODAY.toString());
    mockMvc = MockMvcBuilders
        .standaloneSetup(new BookingController(bookingService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();

    yoga60 = trainer(1L, "Nguyen Thu Ha", ClassCategory.YOGA, 185000, 60);
    yoga90 = trainer(2L, "Le Minh Chau", ClassCategory.YOGA, 150000, 90);
    fitness60Odd = trainer(6L, "Dang Mai Linh", ClassCategory.FITNESS, 175000, 60);
    fitnessRoundDown = trainer(7L, "Round Down Trainer", ClassCategory.FITNESS, 121000, 60);

    // #10: >= 3 days before (2026-12-25 -> 3 days)
    bookingStore.put(10L, booking(10L, yoga90, "Three Days Member",
        LocalDate.of(2026, 12, 25), LocalTime.of(9, 0), BookingStatus.BOOKED, 0, 0));

    // #11: 2 days before (2026-12-24 -> 2 days), 150,000
    bookingStore.put(11L, booking(11L, yoga90, "Two Days Member",
        LocalDate.of(2026, 12, 24), LocalTime.of(10, 0), BookingStatus.BOOKED, 0, 0));

    // #12: 1 day before (2026-12-23 -> 1 day), 150,000
    bookingStore.put(12L, booking(12L, yoga90, "One Day Member",
        LocalDate.of(2026, 12, 23), LocalTime.of(10, 0), BookingStatus.BOOKED, 0, 0));

    // #13: Same day (2026-12-22 -> 0 days), 150,000
    bookingStore.put(13L, booking(13L, yoga90, "Same Day Member",
        CONFIGURED_TODAY, LocalTime.of(14, 0), BookingStatus.BOOKED, 0, 0));

    // #14: Rounding test 185,000 on 1 day before (30% = 55,500 -> 56,000)
    bookingStore.put(14L, booking(14L, yoga60, "Round Up 30",
        LocalDate.of(2026, 12, 23), LocalTime.of(8, 0), BookingStatus.BOOKED, 0, 0));

    // #15: Rounding test 185,000 on same day (50% = 92,500 -> 93,000)
    bookingStore.put(15L, booking(15L, yoga60, "Round Up 50",
        CONFIGURED_TODAY, LocalTime.of(18, 0), BookingStatus.BOOKED, 0, 0));

    // #16: Rounding down test 121,000 on 1 day before (30% = 36,300 -> 36,000)
    bookingStore.put(16L, booking(16L, fitnessRoundDown, "Round Down 30",
        LocalDate.of(2026, 12, 23), LocalTime.of(9, 0), BookingStatus.BOOKED, 0, 0));

    // #17: Rescheduled booking (price 150,000, rescheduleFee 45,000)
    bookingStore.put(17L, booking(17L, yoga90, "Rescheduled Member",
        LocalDate.of(2026, 12, 24), LocalTime.of(8, 0), BookingStatus.BOOKED, 2, 45000));

    // #18: Rescheduled booking >= 3 days before (price 175,000, rescheduleFee 35,000)
    bookingStore.put(18L, booking(18L, fitness60Odd, "Rescheduled 3+ Days",
        LocalDate.of(2026, 12, 27), LocalTime.of(12, 0), BookingStatus.BOOKED, 1, 35000));

    // #19: CHECKED_IN
    bookingStore.put(19L, booking(19L, yoga60, "Checked In",
        CONFIGURED_TODAY, LocalTime.of(7, 0), BookingStatus.CHECKED_IN, 0, 0));

    // #20: Already CANCELLED
    bookingStore.put(20L, booking(20L, yoga60, "Already Cancelled",
        LocalDate.of(2026, 12, 26), LocalTime.of(18, 0), BookingStatus.CANCELLED, 0, 0));
  }

  private String cancelPayload(String cancelledBy) {
    return cancelledBy == null ? "{\"cancelledBy\":null}" : "{\"cancelledBy\":\"" + cancelledBy + "\"}";
  }

  @Test
  void cancel_memberThreeOrMoreDaysNotice_chargesZeroFeeAndRefundsFullPrice() throws Exception {
    mockMvc.perform(post("/api/bookings/10/cancel")
            .contentType(MediaType.APPLICATION_JSON)
            .content(cancelPayload("MEMBER")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.id").value(10))
        .andExpect(jsonPath("$.booking.status").value("CANCELLED"))
        .andExpect(jsonPath("$.booking.cancelFee").value(0))
        .andExpect(jsonPath("$.booking.refundAmount").value(150000))
        .andExpect(jsonPath("$.booking.cancelledBy").value("MEMBER"))
        .andExpect(jsonPath("$.booking.cancelledDate").value("2026-12-22"));

    Booking updated = bookingStore.get(10L);
    assertThat(updated.getStatus()).isEqualTo(BookingStatus.CANCELLED);
    assertThat(updated.getCancelFee()).isZero();
    assertThat(updated.getRefundAmount()).isEqualTo(150000);
    assertThat(updated.getCancelledBy()).isEqualTo(CancelledBy.MEMBER);
    assertThat(updated.getCancelledDate()).isEqualTo(CONFIGURED_TODAY);
  }

  @Test
  void cancel_memberOneToTwoDaysNotice_chargesThirtyPercentFee() throws Exception {
    // 2 days before
    mockMvc.perform(post("/api/bookings/11/cancel")
            .contentType(MediaType.APPLICATION_JSON)
            .content(cancelPayload("MEMBER")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.status").value("CANCELLED"))
        .andExpect(jsonPath("$.booking.cancelFee").value(45000))
        .andExpect(jsonPath("$.booking.refundAmount").value(105000))
        .andExpect(jsonPath("$.booking.cancelledBy").value("MEMBER"))
        .andExpect(jsonPath("$.booking.cancelledDate").value("2026-12-22"));

    // 1 day before
    mockMvc.perform(post("/api/bookings/12/cancel")
            .contentType(MediaType.APPLICATION_JSON)
            .content(cancelPayload("MEMBER")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.status").value("CANCELLED"))
        .andExpect(jsonPath("$.booking.cancelFee").value(45000))
        .andExpect(jsonPath("$.booking.refundAmount").value(105000));
  }

  @Test
  void cancel_memberSameDay_chargesFiftyPercentFee() throws Exception {
    mockMvc.perform(post("/api/bookings/13/cancel")
            .contentType(MediaType.APPLICATION_JSON)
            .content(cancelPayload("MEMBER")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.status").value("CANCELLED"))
        .andExpect(jsonPath("$.booking.cancelFee").value(75000))
        .andExpect(jsonPath("$.booking.refundAmount").value(75000))
        .andExpect(jsonPath("$.booking.cancelledBy").value("MEMBER"))
        .andExpect(jsonPath("$.booking.cancelledDate").value("2026-12-22"));
  }

  @Test
  void cancel_roundsFeeToNearestThousandWithHalfUp() throws Exception {
    // 185,000 * 30% = 55,500 -> 56,000; refund = 129,000
    mockMvc.perform(post("/api/bookings/14/cancel")
            .contentType(MediaType.APPLICATION_JSON)
            .content(cancelPayload("MEMBER")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.cancelFee").value(56000))
        .andExpect(jsonPath("$.booking.refundAmount").value(129000));

    // 185,000 * 50% = 92,500 -> 93,000; refund = 92,000
    mockMvc.perform(post("/api/bookings/15/cancel")
            .contentType(MediaType.APPLICATION_JSON)
            .content(cancelPayload("MEMBER")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.cancelFee").value(93000))
        .andExpect(jsonPath("$.booking.refundAmount").value(92000));

    // 121,000 * 30% = 36,300 -> 36,000 (remainder 300 < 500 rounds down); refund = 85,000
    mockMvc.perform(post("/api/bookings/16/cancel")
            .contentType(MediaType.APPLICATION_JSON)
            .content(cancelPayload("MEMBER")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.cancelFee").value(36000))
        .andExpect(jsonPath("$.booking.refundAmount").value(85000));
  }

  @Test
  void cancel_gymCancellation_refundsOriginalPricePlusRescheduleFeeWithZeroCancelFee() throws Exception {
    // Booking #17: price 150,000 + rescheduleFee 45,000 = 195,000
    mockMvc.perform(post("/api/bookings/17/cancel")
            .contentType(MediaType.APPLICATION_JSON)
            .content(cancelPayload("GYM")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.status").value("CANCELLED"))
        .andExpect(jsonPath("$.booking.cancelFee").value(0))
        .andExpect(jsonPath("$.booking.refundAmount").value(195000))
        .andExpect(jsonPath("$.booking.cancelledBy").value("GYM"))
        .andExpect(jsonPath("$.booking.cancelledDate").value("2026-12-22"));

    // Booking #10 (no rescheduleFee): price 150,000 + 0 = 150,000
    mockMvc.perform(post("/api/bookings/10/cancel")
            .contentType(MediaType.APPLICATION_JSON)
            .content(cancelPayload("GYM")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.cancelFee").value(0))
        .andExpect(jsonPath("$.booking.refundAmount").value(150000));
  }

  @Test
  void cancel_memberCancellationNeverRefundsRescheduleFee() throws Exception {
    // 2 days notice: price 150,000, rescheduleFee 45,000 -> cancelFee 45,000, refund 105,000
    mockMvc.perform(post("/api/bookings/17/cancel")
            .contentType(MediaType.APPLICATION_JSON)
            .content(cancelPayload("MEMBER")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.cancelFee").value(45000))
        .andExpect(jsonPath("$.booking.refundAmount").value(105000))
        .andExpect(jsonPath("$.booking.rescheduleFee").value(45000));

    // >= 3 days notice: price 175,000, rescheduleFee 35,000 -> cancelFee 0, refund 175,000 (rescheduleFee not refunded)
    mockMvc.perform(post("/api/bookings/18/cancel")
            .contentType(MediaType.APPLICATION_JSON)
            .content(cancelPayload("MEMBER")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.cancelFee").value(0))
        .andExpect(jsonPath("$.booking.refundAmount").value(175000))
        .andExpect(jsonPath("$.booking.rescheduleFee").value(35000));
  }

  @Test
  void cancel_rejectsInvalidOrMissingCancelledByWithBadRequest() throws Exception {
    for (String badBody : List.of(
        cancelPayload("STAFF"),
        cancelPayload("member"),
        cancelPayload(""),
        cancelPayload(null),
        "{}")) {
      mockMvc.perform(post("/api/bookings/10/cancel")
              .contentType(MediaType.APPLICATION_JSON)
              .content(badBody))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.error").value(not(emptyString())));
    }

    // Missing body completely
    mockMvc.perform(post("/api/bookings/10/cancel"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    assertThat(bookingStore.get(10L).getStatus()).isEqualTo(BookingStatus.BOOKED);
  }

  @Test
  void cancel_returnsNotFoundWhenBookingMissing() throws Exception {
    mockMvc.perform(post("/api/bookings/9999/cancel")
            .contentType(MediaType.APPLICATION_JSON)
            .content(cancelPayload("MEMBER")))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").value(not(emptyString())));
  }

  @Test
  void cancel_returnsConflictWhenCheckedInOrAlreadyCancelled() throws Exception {
    mockMvc.perform(post("/api/bookings/19/cancel")
            .contentType(MediaType.APPLICATION_JSON)
            .content(cancelPayload("MEMBER")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    mockMvc.perform(post("/api/bookings/20/cancel")
            .contentType(MediaType.APPLICATION_JSON)
            .content(cancelPayload("GYM")))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value(not(emptyString())));
  }

  @Test
  void cancel_usesConfiguredTodayForDaysNoticeAndCancelledDate() throws Exception {
    LocalDate customToday = LocalDate.of(2027, 3, 10);
    Map<Long, Booking> customStore = new LinkedHashMap<>();
    // 2027-03-11 is 1 day after customToday -> 30%
    customStore.put(50L, booking(50L, yoga90, "Custom Today Member",
        LocalDate.of(2027, 3, 11), LocalTime.of(9, 0), BookingStatus.BOOKED, 0, 0));

    BookingService customService = new BookingService(
        createInMemoryBookingRepository(customStore),
        createInMemoryTrainerRepository(),
        mock(RescheduleLogRepository.class),
        customToday.toString());
    MockMvc customMvc = MockMvcBuilders
        .standaloneSetup(new BookingController(customService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();

    customMvc.perform(post("/api/bookings/50/cancel")
            .contentType(MediaType.APPLICATION_JSON)
            .content(cancelPayload("MEMBER")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.cancelFee").value(45000))
        .andExpect(jsonPath("$.booking.refundAmount").value(105000))
        .andExpect(jsonPath("$.booking.cancelledDate").value("2027-03-10"));
  }

  @SuppressWarnings("unchecked")
  private static BookingRepository createInMemoryBookingRepository(Map<Long, Booking> backingStore) {
    AtomicLong seq = new AtomicLong(100L);
    return (BookingRepository) Proxy.newProxyInstance(
        BookingRepository.class.getClassLoader(),
        new Class<?>[] {BookingRepository.class},
        (proxy, method, args) -> switch (method.getName()) {
          case "findById" -> Optional.ofNullable(backingStore.get(args[0]));
          case "save" -> {
            Booking saved = (Booking) args[0];
            if (saved.getId() == null) {
              saved.setId(seq.getAndIncrement());
            }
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

  private static TrainerRepository createInMemoryTrainerRepository() {
    return mock(TrainerRepository.class);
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
