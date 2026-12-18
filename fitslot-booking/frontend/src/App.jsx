import { useEffect, useState } from "react";
import {
  cancelBooking,
  checkInBooking,
  confirmNoShow,
  createBooking,
  fetchBookingDetails,
  fetchBookings,
  fetchHealth,
  fetchMonthlyReport,
  fetchTrainers,
  rescheduleBooking,
} from "./api/bookingsApi";

const INITIAL_FORM = {
  trainerId: "1",
  memberName: "",
  sessionDate: "2026-12-24",
  startTime: "09:00",
};

const STATUS_LABELS = {
  BOOKED: "Đã đặt",
  CHECKED_IN: "Đã đến tập",
  CANCELLED: "Đã huỷ",
};

const CATEGORY_LABELS = {
  YOGA: "Yoga",
  BOXING: "Boxing",
  FITNESS: "Thể hình",
};

const CANCEL_ACTOR_LABELS = {
  MEMBER: "Học viên (MEMBER)",
  GYM: "Phòng tập (GYM)",
};

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;
const isValidDateStr = (value) => /^\d{4}-\d{2}-\d{2}$/.test(value);

export default function App() {
  const [today, setToday] = useState("...");
  const [trainers, setTrainers] = useState([]);
  const [bookings, setBookings] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [filters, setFilters] = useState({ status: "", classType: "" });
  const [banner, setBanner] = useState(null);
  const [activeBooking, setActiveBooking] = useState(null);
  const [rescheduleForm, setRescheduleForm] = useState({ newDate: "", newStartTime: "" });
  const [panelError, setPanelError] = useState("");
  const [submittingReschedule, setSubmittingReschedule] = useState(false);

  const [cancelTarget, setCancelTarget] = useState(null);
  const [cancelledBy, setCancelledBy] = useState("MEMBER");
  const [cancelError, setCancelError] = useState("");
  const [submittingCancel, setSubmittingCancel] = useState(false);
  const [cancelResult, setCancelResult] = useState(null);

  const [reportMonth, setReportMonth] = useState("");
  const [monthlyReport, setMonthlyReport] = useState(null);
  const [reportError, setReportError] = useState("");
  const [loadingReport, setLoadingReport] = useState(false);

  const isRescheduleEligible = (booking) =>
    booking &&
    booking.status === "BOOKED" &&
    isValidDateStr(today) &&
    booking.sessionDate > today &&
    (booking.rescheduleCount ?? 0) < 2;

  const isCancelEligible = (booking) =>
    booking &&
    booking.status === "BOOKED" &&
    isValidDateStr(today) &&
    booking.sessionDate >= today;

  const isNoShowEligible = (booking) =>
    booking &&
    booking.status === "BOOKED" &&
    isValidDateStr(today) &&
    booking.sessionDate < today;

  async function loadReport(month) {
    if (!month) return;
    setLoadingReport(true);
    setReportError("");
    try {
      const data = await fetchMonthlyReport(month);
      setMonthlyReport(data);
    } catch (err) {
      setReportError(err.message);
    } finally {
      setLoadingReport(false);
    }
  }

  async function refreshList(nextFilters = filters, monthOverride = reportMonth) {
    try {
      const [healthData, bookingsData] = await Promise.all([fetchHealth(), fetchBookings(nextFilters)]);
      setToday(healthData.today);
      setBookings(bookingsData.bookings);
      const targetMonth = monthOverride || (isValidDateStr(healthData.today) ? healthData.today.slice(0, 7) : "");
      if (!monthOverride && targetMonth) {
        setReportMonth(targetMonth);
      }
      if (targetMonth) {
        await loadReport(targetMonth);
      }
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    refreshList();
    fetchTrainers()
      .then((data) => setTrainers(data.trainers))
      .catch((err) => setBanner({ type: "err", text: err.message }));
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const data = await createBooking({ ...form, trainerId: Number(form.trainerId) });
      setBanner({ type: "ok", text: `Đã đặt buổi #${data.booking.id}` });
      setForm(INITIAL_FORM);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function changeFilter(field, value) {
    const next = { ...filters, [field]: value };
    setFilters(next);
    refreshList(next);
  }

  async function handleCheckIn(id) {
    try {
      const data = await checkInBooking(id);
      setBanner({ type: "ok", text: `Đã check-in buổi #${data.booking.id}` });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function openBookingPanel(booking) {
    setPanelError("");
    setRescheduleForm({ newDate: booking.sessionDate, newStartTime: booking.startTime });
    setActiveBooking({ booking, history: [] });
    try {
      const details = await fetchBookingDetails(booking.id);
      setActiveBooking(details);
      setRescheduleForm({ newDate: details.booking.sessionDate, newStartTime: details.booking.startTime });
    } catch (err) {
      setBanner({ type: "err", text: err.message });
      setPanelError(err.message);
    }
  }

  async function handleRescheduleSubmit(event) {
    event.preventDefault();
    if (!activeBooking?.booking) return;
    setPanelError("");
    setSubmittingReschedule(true);
    try {
      const data = await rescheduleBooking(activeBooking.booking.id, rescheduleForm);
      setBanner({
        type: "ok",
        text: `Đã đổi lịch buổi #${data.booking.id} sang ${data.booking.sessionDate} ${data.booking.startTime} (Phí: ${money(data.fee)})`,
      });
      setActiveBooking({ booking: data.booking, history: data.history || [] });
      setRescheduleForm({ newDate: data.booking.sessionDate, newStartTime: data.booking.startTime });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
      setPanelError(err.message);
    } finally {
      setSubmittingReschedule(false);
    }
  }

  function openCancelPanel(booking) {
    setCancelTarget(booking);
    setCancelledBy("MEMBER");
    setCancelError("");
    setCancelResult(null);
  }

  async function handleCancelSubmit(event) {
    event.preventDefault();
    if (!cancelTarget) return;
    setCancelError("");
    setSubmittingCancel(true);
    try {
      const data = await cancelBooking(cancelTarget.id, { cancelledBy });
      const updated = data.booking;
      setCancelResult(updated);
      setCancelTarget(null);
      if (activeBooking?.booking?.id === updated.id) {
        setActiveBooking({ ...activeBooking, booking: updated });
      }
      setBanner({
        type: "ok",
        text: `Đã huỷ buổi #${updated.id} (${updated.cancelledBy}) · Phí huỷ: ${money(updated.cancelFee)} · Tiền hoàn: ${money(updated.refundAmount)}`,
      });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
      setCancelError(err.message);
    } finally {
      setSubmittingCancel(false);
    }
  }

  async function handleNoShow(booking) {
    try {
      const data = await confirmNoShow(booking.id);
      const updated = data.booking;
      setCancelResult(updated);
      if (cancelTarget?.id === updated.id) {
        setCancelTarget(null);
      }
      setBanner({
        type: "ok",
        text: `Đã xác nhận No-show buổi #${updated.id} · Trạng thái: ${STATUS_LABELS[updated.status]} · Phí huỷ: ${money(updated.cancelFee)} · Tiền hoàn: ${money(updated.refundAmount)}`,
      });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function handleMonthChange(event) {
    const nextMonth = event.target.value;
    setReportMonth(nextMonth);
    if (nextMonth) {
      loadReport(nextMonth);
    }
  }

  return (
    <div>
      <h1>FitSlot</h1>
      <div className="meta">Quản lý đặt buổi tập với huấn luyện viên · Ngày hệ thống: {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Đặt buổi tập</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select value={form.trainerId} onChange={(e) => setForm({ ...form, trainerId: e.target.value })}>
            {trainers.map((trainer) => (
              <option key={trainer.id} value={trainer.id}>
                {trainer.name} - {CATEGORY_LABELS[trainer.category]} ({money(trainer.sessionPrice)}, {trainer.sessionMinutes} phút)
              </option>
            ))}
          </select>
          <input
            placeholder="Tên học viên"
            value={form.memberName}
            onChange={(e) => setForm({ ...form, memberName: e.target.value })}
          />
          <span />
          <label>
            Ngày tập <input type="date" value={form.sessionDate} onChange={(e) => setForm({ ...form, sessionDate: e.target.value })} />
          </label>
          <label>
            Giờ bắt đầu <input type="time" step="1800" value={form.startTime} onChange={(e) => setForm({ ...form, startTime: e.target.value })} />
          </label>
          <button type="submit">Đặt buổi</button>
        </form>
      </div>

      <div className="card">
        <div className="filter-row">
          <select value={filters.status} onChange={(e) => changeFilter("status", e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
          <select value={filters.classType} onChange={(e) => changeFilter("classType", e.target.value)}>
            <option value="">Tất cả loại lớp</option>
            {Object.entries(CATEGORY_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
        </div>
        <table>
          <thead>
            <tr>
              <th>ID</th><th>Huấn luyện viên</th><th>Loại</th><th>Học viên</th><th>Ngày</th><th>Giờ</th><th>Giá buổi</th><th>Đổi lịch</th><th>Trạng thái</th><th>Hành động</th>
            </tr>
          </thead>
          <tbody>
            {bookings.map((booking) => (
              <tr key={booking.id}>
                <td>{booking.id}</td>
                <td>{booking.trainer?.name}</td>
                <td>{CATEGORY_LABELS[booking.trainer?.category]}</td>
                <td>{booking.memberName}</td>
                <td>{booking.sessionDate}</td>
                <td>{booking.startTime} - {booking.endTime}</td>
                <td>{money(booking.price)}</td>
                <td>
                  {booking.rescheduleCount > 0
                    ? `${booking.rescheduleCount}/2 (${money(booking.rescheduleFee)})`
                    : "0/2"}
                </td>
                <td>
                  <div>{STATUS_LABELS[booking.status] || booking.status}</div>
                  {booking.status === "CANCELLED" && (
                    <div className="status-detail">
                      {booking.cancelledBy || "-"} · Phí: {money(booking.cancelFee)} · Hoàn: {money(booking.refundAmount)}
                    </div>
                  )}
                </td>
                <td>
                  <div className="action-group">
                    {booking.status === "BOOKED" && booking.sessionDate === today && (
                      <button type="button" className="secondary" onClick={() => handleCheckIn(booking.id)}>
                        Check-in
                      </button>
                    )}
                    {isRescheduleEligible(booking) && (
                      <button type="button" onClick={() => openBookingPanel(booking)}>
                        Đổi lịch
                      </button>
                    )}
                    {isCancelEligible(booking) && (
                      <button type="button" className="danger" onClick={() => openCancelPanel(booking)}>
                        Hủy buổi
                      </button>
                    )}
                    {isNoShowEligible(booking) && (
                      <button type="button" className="warning" onClick={() => handleNoShow(booking)}>
                        Xác nhận No-show
                      </button>
                    )}
                    {booking.rescheduleCount > 0 && (
                      <button type="button" className="secondary" onClick={() => openBookingPanel(booking)}>
                        Lịch sử
                      </button>
                    )}
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {cancelTarget && (
        <div className="card">
          <div className="panel-header">
            <h3>Hủy buổi #{cancelTarget.id}</h3>
            <button type="button" className="secondary" onClick={() => setCancelTarget(null)}>
              Đóng
            </button>
          </div>
          <div className="meta">
            Học viên: <strong>{cancelTarget.memberName}</strong> · HLV:{" "}
            <strong>{cancelTarget.trainer?.name}</strong> · Lịch:{" "}
            <strong>{cancelTarget.sessionDate} {cancelTarget.startTime} - {cancelTarget.endTime}</strong> · Giá gốc:{" "}
            <strong>{money(cancelTarget.price)}</strong> · Phí đổi lịch tích luỹ:{" "}
            <strong>{money(cancelTarget.rescheduleFee)}</strong>
          </div>
          {cancelError && <div className="banner err">{cancelError}</div>}
          <form className="form-grid reschedule-form" onSubmit={handleCancelSubmit}>
            <label>
              Bên yêu cầu huỷ{" "}
              <select value={cancelledBy} onChange={(e) => setCancelledBy(e.target.value)}>
                {Object.entries(CANCEL_ACTOR_LABELS).map(([value, label]) => (
                  <option key={value} value={value}>{label}</option>
                ))}
              </select>
            </label>
            <div className="meta" style={{ margin: 0 }}>
              {cancelledBy === "MEMBER"
                ? "MEMBER: >=3 ngày miễn phí, 1-2 ngày phí 30%, cùng ngày phí 50% (không hoàn phí đổi lịch)."
                : "GYM: Miễn phí huỷ, hoàn 100% giá buổi + phí đổi lịch."}
            </div>
            <button type="submit" className="danger" disabled={submittingCancel}>
              {submittingCancel ? "Đang huỷ..." : "Xác nhận huỷ buổi"}
            </button>
          </form>
        </div>
      )}

      {cancelResult && (
        <div className="card">
          <div className="panel-header">
            <h3>Kết quả huỷ buổi #{cancelResult.id}</h3>
            <button type="button" className="secondary" onClick={() => setCancelResult(null)}>
              Đóng
            </button>
          </div>
          <div className="meta" style={{ marginBottom: 0 }}>
            Trạng thái: <strong>{STATUS_LABELS[cancelResult.status] || cancelResult.status}</strong> · Bên huỷ:{" "}
            <strong>{cancelResult.cancelledBy}</strong> · Ngày huỷ:{" "}
            <strong>{cancelResult.cancelledDate}</strong> · Phí huỷ:{" "}
            <strong>{money(cancelResult.cancelFee)}</strong> · Tiền hoàn:{" "}
            <strong>{money(cancelResult.refundAmount)}</strong>
          </div>
        </div>
      )}

      {activeBooking && (
        <div className="card">
          <div className="panel-header">
            <h3>
              {isRescheduleEligible(activeBooking.booking)
                ? `Đổi lịch buổi #${activeBooking.booking.id}`
                : `Lịch sử đổi lịch buổi #${activeBooking.booking.id}`}
            </h3>
            <button type="button" className="secondary" onClick={() => setActiveBooking(null)}>
              Đóng
            </button>
          </div>
          <div className="meta">
            Học viên: <strong>{activeBooking.booking.memberName}</strong> · HLV:{" "}
            <strong>{activeBooking.booking.trainer?.name}</strong> ({activeBooking.booking.trainer?.sessionMinutes} phút) ·
            Lịch hiện tại: <strong>{activeBooking.booking.sessionDate} {activeBooking.booking.startTime} - {activeBooking.booking.endTime}</strong> ·
            Giá gốc: <strong>{money(activeBooking.booking.price)}</strong> ·
            Đã đổi: <strong>{activeBooking.booking.rescheduleCount}/2</strong> ·
            Tổng phí đổi: <strong>{money(activeBooking.booking.rescheduleFee)}</strong>
          </div>

          {panelError && <div className="banner err">{panelError}</div>}

          {isRescheduleEligible(activeBooking.booking) && (
            <form className="form-grid reschedule-form" onSubmit={handleRescheduleSubmit}>
              <label>
                Ngày mới{" "}
                <input
                  type="date"
                  value={rescheduleForm.newDate}
                  onChange={(e) => setRescheduleForm({ ...rescheduleForm, newDate: e.target.value })}
                />
              </label>
              <label>
                Giờ mới{" "}
                <input
                  type="time"
                  step="1800"
                  value={rescheduleForm.newStartTime}
                  onChange={(e) => setRescheduleForm({ ...rescheduleForm, newStartTime: e.target.value })}
                />
              </label>
              <button type="submit" disabled={submittingReschedule}>
                {submittingReschedule ? "Đang lưu..." : "Xác nhận đổi lịch"}
              </button>
            </form>
          )}

          <h4>Lịch sử đổi lịch</h4>
          {activeBooking.history.length === 0 ? (
            <div className="meta">Chưa có lịch sử đổi lịch.</div>
          ) : (
            <table>
              <thead>
                <tr>
                  <th>Lần</th><th>Lịch cũ</th><th>Lịch mới</th><th>Phí đổi</th><th>Ngày thực hiện</th>
                </tr>
              </thead>
              <tbody>
                {activeBooking.history.map((item, idx) => (
                  <tr key={item.id ?? idx}>
                    <td>{idx + 1}</td>
                    <td>{item.oldDate} {item.oldStartTime}</td>
                    <td>{item.newDate} {item.newStartTime}</td>
                    <td>{money(item.fee)}</td>
                    <td>{item.executedDate}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}

      <div className="card">
        <h3>Báo cáo doanh thu tháng</h3>
        <div className="report-controls">
          <label>
            Tháng{" "}
            <input type="month" value={reportMonth} onChange={handleMonthChange} />
          </label>
          <button type="button" onClick={() => loadReport(reportMonth)} disabled={loadingReport}>
            {loadingReport ? "Đang tải..." : "Xem báo cáo"}
          </button>
        </div>
        {reportError && <div className="banner err">{reportError}</div>}
        {monthlyReport && (
          <table>
            <thead>
              <tr>
                <th>Loại lớp</th><th>Số buổi đã đến tập</th><th>Số buổi đã huỷ</th><th>Doanh thu</th>
              </tr>
            </thead>
            <tbody>
              {monthlyReport.categories.map((cat) => (
                <tr key={cat.category}>
                  <td>{CATEGORY_LABELS[cat.category] || cat.category}</td>
                  <td>{cat.checkedInCount}</td>
                  <td>{cat.cancelledCount}</td>
                  <td>{money(cat.revenue)}</td>
                </tr>
              ))}
              <tr className="total-row">
                <td>Tổng cộng ({monthlyReport.month})</td>
                <td>{monthlyReport.totalCheckedInCount}</td>
                <td>{monthlyReport.totalCancelledCount}</td>
                <td>{money(monthlyReport.totalRevenue)}</td>
              </tr>
            </tbody>
          </table>
        )}
      </div>
    </div>
  );
}
