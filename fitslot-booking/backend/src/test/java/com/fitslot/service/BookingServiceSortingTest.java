package com.fitslot.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.data.domain.Sort;
import org.springframework.data.repository.query.parser.PartTree;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class BookingServiceSortingTest {

  private List<Booking> storedBookings;
  private BookingService bookingService;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    storedBookings = new ArrayList<>();
    BookingRepository repository = createPartTreeSortingProxy(storedBookings);
    TrainerRepository trainerRepository = mock(TrainerRepository.class);
    bookingService = new BookingService(
        repository, trainerRepository, mock(RescheduleLogRepository.class), "2026-12-22");
    mockMvc = MockMvcBuilders
        .standaloneSetup(new BookingController(bookingService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();
  }

  @Test
  void listBookings_ordersEarlierSessionDateFirstEvenWhenLaterDateHasEarlierStartTime() {
    Trainer yogaTrainer = trainer(1L, "Trainer A", ClassCategory.YOGA, 185000, 60);
    // Intentionally stored in out-of-order sequence: later date has earlier startTime
    storedBookings.add(booking(2L, yogaTrainer, "Later Date Early Time",
        LocalDate.of(2026, 12, 24), LocalTime.of(6, 30), BookingStatus.BOOKED));
    storedBookings.add(booking(1L, yogaTrainer, "Earlier Date Later Time",
        LocalDate.of(2026, 12, 22), LocalTime.of(7, 0), BookingStatus.BOOKED));

    List<Booking> result = bookingService.listBookings(null);

    assertThat(result).extracting(Booking::getId).containsExactly(1L, 2L);
  }

  @Test
  void listBookings_ordersEarlierStartTimeFirstWithinSameSessionDate() {
    Trainer yogaTrainer = trainer(1L, "Trainer A", ClassCategory.YOGA, 185000, 60);
    LocalDate sameDate = LocalDate.of(2026, 12, 23);
    storedBookings.add(booking(10L, yogaTrainer, "Afternoon",
        sameDate, LocalTime.of(14, 0), BookingStatus.BOOKED));
    storedBookings.add(booking(11L, yogaTrainer, "Morning",
        sameDate, LocalTime.of(8, 30), BookingStatus.BOOKED));

    List<Booking> result = bookingService.listBookings(null);

    assertThat(result).extracting(Booking::getId).containsExactly(11L, 10L);
  }

  @Test
  void listBookings_ordersSmallerIdFirstWhenSessionDateAndStartTimeMatch() {
    Trainer yogaTrainer = trainer(1L, "Trainer A", ClassCategory.YOGA, 185000, 60);
    Trainer boxingTrainer = trainer(2L, "Trainer B", ClassCategory.BOXING, 250000, 60);
    LocalDate sameDate = LocalDate.of(2026, 12, 25);
    LocalTime sameTime = LocalTime.of(9, 0);
    // Stored with larger ID first so a missing id ASC tie-breaker preserves wrong order
    storedBookings.add(booking(20L, boxingTrainer, "Higher Id", sameDate, sameTime, BookingStatus.BOOKED));
    storedBookings.add(booking(10L, yogaTrainer, "Lower Id", sameDate, sameTime, BookingStatus.BOOKED));

    List<Booking> result = bookingService.listBookings(null);

    assertThat(result).extracting(Booking::getId).containsExactly(10L, 20L);
  }

  @Test
  void listBookings_preservesDateTimeIdOrderAcrossAllStatusFilters() throws Exception {
    Trainer trainerA = trainer(1L, "Trainer A", ClassCategory.YOGA, 185000, 60);
    Trainer trainerB = trainer(2L, "Trainer B", ClassCategory.BOXING, 250000, 60);

    // Mixed dates, times, tie-breaker IDs, and statuses stored in adversarial order
    storedBookings.add(booking(30L, trainerB, "Booked Dec 24 06:30",
        LocalDate.of(2026, 12, 24), LocalTime.of(6, 30), BookingStatus.BOOKED));
    storedBookings.add(booking(25L, trainerB, "Booked Dec 23 09:00 Tie High",
        LocalDate.of(2026, 12, 23), LocalTime.of(9, 0), BookingStatus.BOOKED));
    storedBookings.add(booking(15L, trainerA, "Booked Dec 23 09:00 Tie Low",
        LocalDate.of(2026, 12, 23), LocalTime.of(9, 0), BookingStatus.BOOKED));
    storedBookings.add(booking(12L, trainerA, "Booked Dec 22 18:00",
        LocalDate.of(2026, 12, 22), LocalTime.of(18, 0), BookingStatus.BOOKED));

    storedBookings.add(booking(40L, trainerB, "Cancelled Dec 26 06:00",
        LocalDate.of(2026, 12, 26), LocalTime.of(6, 0), BookingStatus.CANCELLED));
    storedBookings.add(booking(35L, trainerB, "Cancelled Dec 23 11:00 Tie High",
        LocalDate.of(2026, 12, 23), LocalTime.of(11, 0), BookingStatus.CANCELLED));
    storedBookings.add(booking(18L, trainerA, "Cancelled Dec 23 11:00 Tie Low",
        LocalDate.of(2026, 12, 23), LocalTime.of(11, 0), BookingStatus.CANCELLED));
    storedBookings.add(booking(14L, trainerA, "Cancelled Dec 21 17:00",
        LocalDate.of(2026, 12, 21), LocalTime.of(17, 0), BookingStatus.CANCELLED));

    storedBookings.add(booking(50L, trainerB, "CheckedIn Dec 21 08:00",
        LocalDate.of(2026, 12, 21), LocalTime.of(8, 0), BookingStatus.CHECKED_IN));
    storedBookings.add(booking(45L, trainerA, "CheckedIn Dec 20 19:00 Tie High",
        LocalDate.of(2026, 12, 20), LocalTime.of(19, 0), BookingStatus.CHECKED_IN));
    storedBookings.add(booking(11L, trainerB, "CheckedIn Dec 20 19:00 Tie Low",
        LocalDate.of(2026, 12, 20), LocalTime.of(19, 0), BookingStatus.CHECKED_IN));

    // Unfiltered GET /api/bookings
    mockMvc.perform(get("/api/bookings"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.bookings[*].id").value(
            org.hamcrest.Matchers.contains(11, 45, 50, 14, 12, 15, 25, 18, 35, 30, 40)));

    // GET /api/bookings?status=BOOKED
    mockMvc.perform(get("/api/bookings").param("status", "BOOKED"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.bookings[*].id").value(
            org.hamcrest.Matchers.contains(12, 15, 25, 30)));

    // GET /api/bookings?status=CANCELLED
    mockMvc.perform(get("/api/bookings").param("status", "CANCELLED"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.bookings[*].id").value(
            org.hamcrest.Matchers.contains(14, 18, 35, 40)));

    // GET /api/bookings?status=CHECKED_IN
    mockMvc.perform(get("/api/bookings").param("status", "CHECKED_IN"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.bookings[*].id").value(
            org.hamcrest.Matchers.contains(11, 45, 50)));

    // Empty status string behaves as unfiltered
    assertThat(bookingService.listBookings(""))
        .extracting(Booking::getId)
        .containsExactly(11L, 45L, 50L, 14L, 12L, 15L, 25L, 18L, 35L, 30L, 40L);
  }

  /**
   * Simulates Spring Data JPA derived-query sorting using PartTree against Booking.class
   * so tests exercise the actual repository query method name and entity fields without a DB.
   */
  private static BookingRepository createPartTreeSortingProxy(List<Booking> backingStore) {
    return (BookingRepository) Proxy.newProxyInstance(
        BookingRepository.class.getClassLoader(),
        new Class<?>[] {BookingRepository.class},
        (proxy, method, args) -> {
          if (method.getName().startsWith("findAllByOrderBy")) {
            PartTree partTree = new PartTree(method.getName(), Booking.class);
            Sort sort = partTree.getSort();
            List<Booking> sorted = new ArrayList<>(backingStore);
            sorted.sort(toComparator(sort));
            return sorted;
          }
          throw new UnsupportedOperationException("Unexpected repository method in sorting test: " + method.getName());
        });
  }

  @SuppressWarnings({"rawtypes", "unchecked"})
  private static Comparator<Booking> toComparator(Sort sort) {
    Comparator<Booking> comparator = (a, b) -> 0;
    for (Sort.Order order : sort) {
      Comparator<Booking> next = (a, b) -> {
        Comparable valA = (Comparable) new BeanWrapperImpl(a).getPropertyValue(order.getProperty());
        Comparable valB = (Comparable) new BeanWrapperImpl(b).getPropertyValue(order.getProperty());
        if (valA == null && valB == null) {
          return 0;
        }
        if (valA == null) {
          return -1;
        }
        if (valB == null) {
          return 1;
        }
        int cmp = valA.compareTo(valB);
        return order.isAscending() ? cmp : -cmp;
      };
      comparator = comparator.thenComparing(next);
    }
    return comparator;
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
