async function parseResponse(res) {
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.error || `Request failed (${res.status})`);
  }
  return data;
}

export async function fetchHealth() {
  return parseResponse(await fetch("/api/health"));
}

export async function fetchTrainers() {
  return parseResponse(await fetch("/api/trainers"));
}

export async function fetchBookings({ status = "", classType = "" } = {}) {
  const params = new URLSearchParams();
  if (status) params.set("status", status);
  if (classType) params.set("classType", classType);
  const query = params.toString();
  return parseResponse(await fetch(`/api/bookings${query ? `?${query}` : ""}`));
}

export async function createBooking(payload) {
  return parseResponse(
    await fetch("/api/bookings", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    })
  );
}

export async function checkInBooking(id) {
  return parseResponse(
    await fetch(`/api/bookings/${id}/check-in`, {
      method: "POST",
    })
  );
}

export async function fetchBookingDetails(id) {
  return parseResponse(await fetch(`/api/bookings/${id}`));
}

export async function rescheduleBooking(id, payload) {
  return parseResponse(
    await fetch(`/api/bookings/${id}/reschedule`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    })
  );
}

export async function cancelBooking(id, payload) {
  return parseResponse(
    await fetch(`/api/bookings/${id}/cancel`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    })
  );
}

export async function confirmNoShow(id) {
  return parseResponse(
    await fetch(`/api/bookings/${id}/no-show`, {
      method: "POST",
    })
  );
}

export async function fetchMonthlyReport(month) {
  const params = new URLSearchParams();
  if (month !== undefined && month !== null && month !== "") {
    params.set("month", month);
  }
  const query = params.toString();
  return parseResponse(await fetch(`/api/reports/monthly${query ? `?${query}` : ""}`));
}
