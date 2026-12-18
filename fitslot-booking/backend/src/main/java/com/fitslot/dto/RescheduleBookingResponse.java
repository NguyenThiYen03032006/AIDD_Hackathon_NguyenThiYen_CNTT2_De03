package com.fitslot.dto;

import com.fitslot.model.Booking;
import com.fitslot.model.RescheduleLog;
import java.util.List;

public record RescheduleBookingResponse(Booking booking, int fee, List<RescheduleLog> history) {}
