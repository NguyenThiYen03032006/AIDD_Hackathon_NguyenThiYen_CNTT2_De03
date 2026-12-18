package com.fitslot.service;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyString;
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

class BookingServiceClassTypeFilterTest {

  private List<Booking> storedBookings;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    storedBookings = new ArrayList<>();
    BookingRepository repository = createPartTreeSortingProxy(storedBookings);
    TrainerRepository trainerRepository = mock(TrainerRepository.class);
    BookingService bookingService = new BookingService(
        repository, trainerRepository, mock(RescheduleLogRepository.class), "2026-12-22");
    mockMvc = MockMvcBuilders
        .standaloneSetup(new BookingController(bookingService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();

    seedIndependentBookings();
  }

  private void seedIndependentBookings() {
    Trainer yogaTrainer1 = trainer(101L, "Yoga One", ClassCategory.YOGA, 180000, 60);
    Trainer yogaTrainer2 = trainer(102L, "Yoga Two", ClassCategory.YOGA, 150000, 90);
    Trainer boxingTrainer = trainer(103L, "Boxing One", ClassCategory.BOXING, 250000, 60);
    Trainer fitnessTrainer = trainer(104L, "Fitness One", ClassCategory.FITNESS, 200000, 60);

    // Intentionally stored out of order to verify sessionDate -> startTime -> id sorting is preserved
    storedBookings.add(booking(8L, yogaTrainer2, "Yoga Dec 24 Early",
        LocalDate.of(2026, 12, 24), LocalTime.of(6, 30), BookingStatus.BOOKED));
    storedBookings.add(booking(6L, yogaTrainer2, "Yoga Dec 23 Tie High",
        LocalDate.of(2026, 12, 23), LocalTime.of(9, 0), BookingStatus.BOOKED));
    storedBookings.add(booking(2L, yogaTrainer1, "Yoga Dec 23 Tie Low",
        LocalDate.of(2026, 12, 23), LocalTime.of(9, 0), BookingStatus.BOOKED));
    storedBookings.add(booking(3L, yogaTrainer1, "Yoga Dec 22 Cancelled",
        LocalDate.of(2026, 12, 22), LocalTime.of(18, 0), BookingStatus.CANCELLED));

    storedBookings.add(booking(5L, boxingTrainer, "Boxing Dec 23 Booked",
        LocalDate.of(2026, 12, 23), LocalTime.of(10, 0), BookingStatus.BOOKED));
    storedBookings.add(booking(1L, boxingTrainer, "Boxing Dec 21 CheckedIn",
        LocalDate.of(2026, 12, 21), LocalTime.of(17, 0), BookingStatus.CHECKED_IN));
    storedBookings.add(booking(7L, boxingTrainer, "Boxing Dec 25 Cancelled",
        LocalDate.of(2026, 12, 25), LocalTime.of(8, 0), BookingStatus.CANCELLED));

    storedBookings.add(booking(4L, fitnessTrainer, "Fitness Dec 22 CheckedIn",
        LocalDate.of(2026, 12, 22), LocalTime.of(7, 0), BookingStatus.CHECKED_IN));
    storedBookings.add(booking(9L, fitnessTrainer, "Fitness Dec 24 Booked",
        LocalDate.of(2026, 12, 24), LocalTime.of(19, 0), BookingStatus.BOOKED));
  }

  @Test
  void listBookings_filtersByEachValidClassTypeAndPreservesOrder() throws Exception {
    mockMvc.perform(get("/api/bookings").param("classType", "YOGA"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.bookings[*].id").value(contains(3, 2, 6, 8)));

    mockMvc.perform(get("/api/bookings").param("classType", "BOXING"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.bookings[*].id").value(contains(1, 5, 7)));

    mockMvc.perform(get("/api/bookings").param("classType", "FITNESS"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.bookings[*].id").value(contains(4, 9)));
  }

  @Test
  void listBookings_combinesClassTypeAndStatusFiltersAndPreservesOrder() throws Exception {
    mockMvc.perform(get("/api/bookings")
            .param("classType", "YOGA")
            .param("status", "BOOKED"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.bookings[*].id").value(contains(2, 6, 8)));

    mockMvc.perform(get("/api/bookings")
            .param("classType", "BOXING")
            .param("status", "CANCELLED"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.bookings[*].id").value(contains(7)));

    mockMvc.perform(get("/api/bookings")
            .param("classType", "FITNESS")
            .param("status", "CHECKED_IN"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.bookings[*].id").value(contains(4)));
  }

  @Test
  void listBookings_treatsEmptyClassTypeAsUnfiltered() throws Exception {
    mockMvc.perform(get("/api/bookings")
            .param("classType", "")
            .param("status", "BOOKED"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.bookings[*].id").value(contains(2, 6, 5, 8, 9)));
  }

  @Test
  void listBookings_returnsBadRequestJsonWhenClassTypeIsInvalid() throws Exception {
    mockMvc.perform(get("/api/bookings").param("classType", "PILATES"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value(not(emptyString())));

    mockMvc.perform(get("/api/bookings").param("classType", "yoga"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value(not(emptyString())));
  }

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
          throw new UnsupportedOperationException("Unexpected repository method in filter test: " + method.getName());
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
