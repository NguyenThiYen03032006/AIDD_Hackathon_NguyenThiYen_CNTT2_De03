package com.fitslot.dto;

import com.fitslot.model.Booking;
import com.fitslot.model.RescheduleLog;
import java.util.List;

public record BookingDetailsResponse(Booking booking, List<RescheduleLog> history) {}
