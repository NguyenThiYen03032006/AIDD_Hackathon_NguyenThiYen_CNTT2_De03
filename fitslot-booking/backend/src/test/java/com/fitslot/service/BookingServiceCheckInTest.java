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
import com.fitslot.model.ClassCategory;
import com.fitslot.model.Trainer;
import com.fitslot.repository.BookingRepository;
import com.fitslot.repository.RescheduleLogRepository;
import com.fitslot.repository.TrainerRepository;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class BookingServiceCheckInTest {

  private static final LocalDate CONFIGURED_TODAY = LocalDate.of(2026, 12, 22);

  private Map<Long, Booking> store;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    store = new LinkedHashMap<>();
    BookingRepository repository = createInMemoryBookingRepository(store);
    TrainerRepository trainerRepository = mock(TrainerRepository.class);
    BookingService bookingService = new BookingService(
        repository, trainerRepository, mock(RescheduleLogRepository.class), CONFIGURED_TODAY.toString());
    mockMvc = MockMvcBuilders
        .standaloneSetup(new BookingController(bookingService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();

    Trainer yogaTrainer = trainer(1L, "Trainer Yoga", ClassCategory.YOGA, 185000, 60);
    store.put(10L, booking(10L, yogaTrainer, "Today Booked", CONFIGURED_TODAY, LocalTime.of(9, 0), BookingStatus.BOOKED));
    store.put(11L, booking(11L, yogaTrainer, "Future Booked", CONFIGURED_TODAY.plusDays(1), LocalTime.of(9, 0), BookingStatus.BOOKED));
    store.put(12L, booking(12L, yogaTrainer, "Past Booked", CONFIGURED_TODAY.minusDays(1), LocalTime.of(9, 0), BookingStatus.BOOKED));
    store.put(13L, booking(13L, yogaTrainer, "Already Checked In", CONFIGURED_TODAY, LocalTime.of(10, 0), BookingStatus.CHECKED_IN));
    store.put(14L, booking(14L, yogaTrainer, "Already Cancelled", CONFIGURED_TODAY, LocalTime.of(11, 0), BookingStatus.CANCELLED));
  }

  @Test
  void checkInBooking_updatesBookedTodayBookingToCheckedInAndSaves() throws Exception {
    mockMvc.perform(post("/api/bookings/10/check-in"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.id").value(10))
        .andExpect(jsonPath("$.booking.status").value("CHECKED_IN"));

    assertThat(store.get(10L).getStatus()).isEqualTo(BookingStatus.CHECKED_IN);
  }

  @Test
  void checkInBooking_returnsNotFoundErrorJsonWhenBookingDoesNotExist() throws Exception {
    mockMvc.perform(post("/api/bookings/9999/check-in"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").value(not(emptyString())));
  }

  @Test
  void checkInBooking_returnsConflictErrorJsonWhenStatusIsNotBooked() throws Exception {
    mockMvc.perform(post("/api/bookings/13/check-in"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    mockMvc.perform(post("/api/bookings/14/check-in"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    assertThat(store.get(13L).getStatus()).isEqualTo(BookingStatus.CHECKED_IN);
    assertThat(store.get(14L).getStatus()).isEqualTo(BookingStatus.CANCELLED);
  }

  @Test
  void checkInBooking_returnsConflictErrorJsonWhenSessionDateDiffersFromConfiguredToday() throws Exception {
    mockMvc.perform(post("/api/bookings/11/check-in"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    mockMvc.perform(post("/api/bookings/12/check-in"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    assertThat(store.get(11L).getStatus()).isEqualTo(BookingStatus.BOOKED);
    assertThat(store.get(12L).getStatus()).isEqualTo(BookingStatus.BOOKED);
  }

  @Test
  void checkInBooking_usesConfiguredTodayRatherThanHardcodedDate() throws Exception {
    LocalDate customToday = LocalDate.of(2026, 12, 30);
    Trainer yogaTrainer = trainer(1L, "Trainer Yoga", ClassCategory.YOGA, 185000, 60);
    Map<Long, Booking> customStore = new LinkedHashMap<>();
    customStore.put(20L, booking(20L, yogaTrainer, "Custom Today Booking", customToday, LocalTime.of(9, 0), BookingStatus.BOOKED));

    BookingRepository customRepo = createInMemoryBookingRepository(customStore);
    BookingService customService = new BookingService(
        customRepo, mock(TrainerRepository.class), mock(RescheduleLogRepository.class), customToday.toString());
    MockMvc customMvc = MockMvcBuilders
        .standaloneSetup(new BookingController(customService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();

    customMvc.perform(post("/api/bookings/20/check-in"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.booking.status").value("CHECKED_IN"));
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
          default -> throw new UnsupportedOperationException("Unexpected repository method in check-in test: " + method.getName());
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
      BookingStatus status) {
    Booking booking = new Booking();
    booking.setId(id);
    booking.setTrainer(trainer);
    booking.setMemberName(memberName);
    booking.setSessionDate(sessionDate);
    booking.setStartTime(startTime);
    booking.setPrice(trainer.getSessionPrice());
    booking.setStatus(status);
    return booking;
  }
}
