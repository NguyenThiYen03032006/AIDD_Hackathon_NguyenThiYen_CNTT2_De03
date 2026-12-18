import test from "node:test";
import assert from "node:assert/strict";
import {
  cancelBooking,
  confirmNoShow,
  fetchBookings,
  fetchMonthlyReport,
} from "../src/api/bookingsApi.js";

function withMockFetch(handler, fn) {
  const originalFetch = globalThis.fetch;
  globalThis.fetch = async (url, options) => handler(url, options);
  return Promise.resolve()
    .then(fn)
    .finally(() => {
      globalThis.fetch = originalFetch;
    });
}

test("fetchBookings sends classType query parameter when selected", async () => {
  const requestedUrls = [];
  await withMockFetch(
    async (url) => {
      requestedUrls.push(url);
      return new Response(JSON.stringify({ bookings: [] }), { status: 200 });
    },
    async () => {
      await fetchBookings({ status: "", classType: "YOGA" });
      await fetchBookings({ status: "", classType: "BOXING" });
      await fetchBookings({ status: "", classType: "FITNESS" });
    }
  );

  assert.deepEqual(requestedUrls, [
    "/api/bookings?classType=YOGA",
    "/api/bookings?classType=BOXING",
    "/api/bookings?classType=FITNESS",
  ]);
});

test("fetchBookings combines status and classType and omits empty filters", async () => {
  const requestedUrls = [];
  await withMockFetch(
    async (url) => {
      requestedUrls.push(url);
      return new Response(JSON.stringify({ bookings: [] }), { status: 200 });
    },
    async () => {
      await fetchBookings({ status: "BOOKED", classType: "YOGA" });
      await fetchBookings({ status: "", classType: "" });
    }
  );

  assert.deepEqual(requestedUrls, [
    "/api/bookings?status=BOOKED&classType=YOGA",
    "/api/bookings",
  ]);
});

test("cancelBooking posts cancelledBy payload to /api/bookings/{id}/cancel", async () => {
  const requests = [];
  await withMockFetch(
    async (url, options) => {
      requests.push({ url, options });
      return new Response(JSON.stringify({ booking: { id: 10, status: "CANCELLED" } }), { status: 200 });
    },
    async () => {
      const res = await cancelBooking(10, { cancelledBy: "MEMBER" });
      assert.equal(res.booking.status, "CANCELLED");
    }
  );

  assert.equal(requests.length, 1);
  assert.equal(requests[0].url, "/api/bookings/10/cancel");
  assert.equal(requests[0].options.method, "POST");
  assert.deepEqual(JSON.parse(requests[0].options.body), { cancelledBy: "MEMBER" });
});

test("confirmNoShow posts to /api/bookings/{id}/no-show", async () => {
  const requests = [];
  await withMockFetch(
    async (url, options) => {
      requests.push({ url, options });
      return new Response(JSON.stringify({ booking: { id: 14, status: "CANCELLED" } }), { status: 200 });
    },
    async () => {
      const res = await confirmNoShow(14);
      assert.equal(res.booking.status, "CANCELLED");
    }
  );

  assert.equal(requests.length, 1);
  assert.equal(requests[0].url, "/api/bookings/14/no-show");
  assert.equal(requests[0].options.method, "POST");
});

test("fetchMonthlyReport requests /api/reports/monthly with month query parameter", async () => {
  const requestedUrls = [];
  await withMockFetch(
    async (url) => {
      requestedUrls.push(url);
      return new Response(JSON.stringify({ month: "2026-12", categories: [] }), { status: 200 });
    },
    async () => {
      await fetchMonthlyReport("2026-12");
      await fetchMonthlyReport("");
    }
  );

  assert.deepEqual(requestedUrls, [
    "/api/reports/monthly?month=2026-12",
    "/api/reports/monthly",
  ]);
});
