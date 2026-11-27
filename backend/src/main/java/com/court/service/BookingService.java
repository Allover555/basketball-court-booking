package com.court.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.court.common.BizException;
import com.court.common.PageResult;
import com.court.config.AppProperties;
import com.court.dto.Dtos;
import com.court.entity.*;
import com.court.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 预约核心业务：日历矩阵、下单、取消、签到、状态流转。
 *
 * 防重复预约：booking_slot 表对 (court_id, book_date, slot_hour) 建唯一约束，
 * 每预约一个小时插入一行，并发抢同一时段时只有一个事务能提交成功。
 */
@Service
@RequiredArgsConstructor
public class BookingService {
    public static final String BOOKED = "BOOKED";
    public static final String CHECKED_IN = "CHECKED_IN";
    public static final String COMPLETED = "COMPLETED";
    public static final String CANCELLED = "CANCELLED";
    public static final String NO_SHOW = "NO_SHOW";
    /** 18 点及以后为晚高峰；周末全天按高峰价 */
    public static final int PEAK_FROM = 18;

    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final BookingMapper bookingMapper;
    private final BookingSlotMapper slotMapper;
    private final CourtMapper courtMapper;
    private final UserMapper userMapper;
    private final WalletService walletService;
    private final CreditService creditService;
    private final CheckinTokenService checkinTokenService;
    private final AppProperties props;

    // ================================================================ 定价

    public static boolean isPeak(LocalDate date, int hour) {
        DayOfWeek d = date.getDayOfWeek();
        return hour >= PEAK_FROM || d == DayOfWeek.SATURDAY || d == DayOfWeek.SUNDAY;
    }

    public static BigDecimal priceOf(Court c, LocalDate date, int hour) {
        return isPeak(date, hour) ? c.getPeakPrice() : c.getPrice();
    }

    public static LocalDateTime startOf(Booking b) {
        return b.getBookDate().atTime(b.getStartHour(), 0);
    }

    public static LocalDateTime endOf(Booking b) {
        return b.getBookDate().atStartOfDay().plusHours(b.getEndHour());
    }

    // ================================================================ 预约日历

    /**
     * 指定日期所有场地 × 时段的占用矩阵。
     * 每格状态：FREE 可约 / BOOKED 已被约 / MINE 我的 / PAST 已过 / CLOSED 未开放或维护中
     *
     * @param currentUserId 当前用户，游客为 null
     * @param admin         管理员视图会附带预约人信息
     */
    public Map<String, Object> schedule(LocalDate date, Long currentUserId, boolean admin) {
        List<Court> courts = courtMapper.selectList(new LambdaQueryWrapper<Court>()
                .ne(Court::getStatus, "CLOSED").orderByAsc(Court::getId));
        List<BookingSlot> slots = slotMapper.selectList(new LambdaQueryWrapper<BookingSlot>()
                .eq(BookingSlot::getBookDate, date));
        Map<Long, Booking> bookingById = slots.isEmpty() ? Map.of() :
                bookingMapper.selectBatchIds(slots.stream().map(BookingSlot::getBookingId).collect(Collectors.toSet()))
                        .stream().collect(Collectors.toMap(Booking::getId, Function.identity()));
        Map<Long, User> userById = admin && !bookingById.isEmpty()
                ? userMapper.selectBatchIds(bookingById.values().stream().map(Booking::getUserId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(User::getId, Function.identity()))
                : Map.of();
        Map<String, BookingSlot> slotKey = slots.stream()
                .collect(Collectors.toMap(s -> s.getCourtId() + "-" + s.getSlotHour(), Function.identity(), (a, b) -> a));

        int minHour = courts.stream().mapToInt(Court::getOpenHour).min().orElse(8);
        int maxHour = courts.stream().mapToInt(Court::getCloseHour).max().orElse(22);
        LocalDateTime now = LocalDateTime.now();
        int free = 0, total = 0;

        List<Map<String, Object>> rows = new ArrayList<>();
        for (Court c : courts) {
            List<Map<String, Object>> cells = new ArrayList<>();
            for (int h = minHour; h < maxHour; h++) {
                Map<String, Object> cell = new LinkedHashMap<>();
                cell.put("hour", h);
                cell.put("price", priceOf(c, date, h));
                cell.put("peak", isPeak(date, h));
                String state;
                BookingSlot s = slotKey.get(c.getId() + "-" + h);
                boolean inOpenHours = h >= c.getOpenHour() && h < c.getCloseHour();
                if (s != null) {
                    Booking b = bookingById.get(s.getBookingId());
                    boolean mine = b != null && currentUserId != null && Objects.equals(b.getUserId(), currentUserId);
                    state = mine ? "MINE" : "BOOKED";
                    if (b != null && (mine || admin)) {
                        cell.put("bookingId", b.getId());
                        cell.put("bookingStatus", b.getStatus());
                        cell.put("startHour", b.getStartHour());
                        cell.put("endHour", b.getEndHour());
                    }
                    if (b != null && admin) {
                        User u = userById.get(b.getUserId());
                        if (u != null) {
                            cell.put("nickname", u.getNickname());
                            cell.put("avatarColor", u.getAvatarColor());
                        }
                    }
                } else if (!inOpenHours || !"OPEN".equals(c.getStatus())) {
                    state = "CLOSED";
                } else if (date.atTime(h, 0).isBefore(now)) {
                    state = "PAST";
                } else {
                    state = "FREE";
                }
                if (inOpenHours && "OPEN".equals(c.getStatus())) {
                    total++;
                    if ("FREE".equals(state)) free++;
                }
                cell.put("state", state);
                cells.add(cell);
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("court", c);
            row.put("cells", cells);
            rows.add(row);
        }
        LocalDate today = LocalDate.now();
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("date", date);
        res.put("minHour", minHour);
        res.put("maxHour", maxHour);
        res.put("bookable", !date.isBefore(today) && !date.isAfter(today.plusDays(props.getBooking().getMaxDaysAhead())));
        res.put("freeSlots", free);
        res.put("totalSlots", total);
        res.put("rows", rows);
        return res;
    }

    // ================================================================ 下单

    @Transactional
    public Booking create(Long userId, Dtos.BookingReq req) {
        AppProperties.Booking rule = props.getBooking();
        User user = userMapper.lockById(userId);
        if (user == null || user.getStatus() != 1) throw new BizException(403, "账号不可用");
        if (user.getCreditScore() < rule.getMinCredit()) {
            throw new BizException("信用分低于 " + rule.getMinCredit() + " 分，预约资格已暂停，请联系管理员");
        }
        Court court = courtMapper.selectById(req.getCourtId());
        if (court == null || !"OPEN".equals(court.getStatus())) throw new BizException("该场地当前不可预约");

        LocalDate today = LocalDate.now();
        LocalDate date = req.getDate();
        if (date.isBefore(today) || date.isAfter(today.plusDays(rule.getMaxDaysAhead()))) {
            throw new BizException("只能预约今天起 " + rule.getMaxDaysAhead() + " 天内的场地");
        }
        int start = req.getStartHour(), end = req.getEndHour();
        if (start >= end) throw new BizException("结束时间必须晚于开始时间");
        if (start < court.getOpenHour() || end > court.getCloseHour()) {
            throw new BizException("该场地开放时间为 " + court.getOpenHour() + ":00 - " + court.getCloseHour() + ":00");
        }
        if (end - start > rule.getMaxHours()) throw new BizException("单次最多预约 " + rule.getMaxHours() + " 小时");
        if (!date.atTime(start, 0).isAfter(LocalDateTime.now())) throw new BizException("不能预约已经开始的时段");

        // 友好提示：先查一遍占用（最终以唯一约束为准）
        List<BookingSlot> occupied = slotMapper.selectList(new LambdaQueryWrapper<BookingSlot>()
                .eq(BookingSlot::getCourtId, court.getId()).eq(BookingSlot::getBookDate, date)
                .ge(BookingSlot::getSlotHour, start).lt(BookingSlot::getSlotHour, end));
        if (!occupied.isEmpty()) {
            int h = occupied.stream().mapToInt(BookingSlot::getSlotHour).min().getAsInt();
            throw new BizException(409, h + ":00 的时段已被预约，请重新选择");
        }

        // 同一用户同一时间不能分身在两块场地
        boolean clash = bookingMapper.exists(new LambdaQueryWrapper<Booking>()
                .eq(Booking::getUserId, userId).eq(Booking::getBookDate, date)
                .in(Booking::getStatus, BOOKED, CHECKED_IN)
                .lt(Booking::getStartHour, end).gt(Booking::getEndHour, start));
        if (clash) throw new BizException("你在该时间段已有其他场地的预约");

        BigDecimal amount = BigDecimal.ZERO;
        for (int h = start; h < end; h++) amount = amount.add(priceOf(court, date, h));

        Booking b = new Booking();
        b.setOrderNo(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + UUID.randomUUID().toString().replace("-", "").substring(0, 16));
        b.setUserId(userId);
        b.setCourtId(court.getId());
        b.setBookDate(date);
        b.setStartHour(start);
        b.setEndHour(end);
        b.setAmount(amount);
        b.setStatus(BOOKED);
        b.setCheckinCode(newCheckinCode());
        b.setRemark(req.getRemark() == null ? null : req.getRemark().trim());
        b.setReviewed(0);
        bookingMapper.insert(b);

        try {
            for (int h = start; h < end; h++) {
                BookingSlot s = new BookingSlot();
                s.setBookingId(b.getId());
                s.setCourtId(court.getId());
                s.setBookDate(date);
                s.setSlotHour(h);
                slotMapper.insert(s);
            }
        } catch (DataIntegrityViolationException e) {
            // 并发下被别人抢先，整个事务回滚（包括已插入的订单）
            throw new BizException(409, "手慢了，所选时段刚刚被他人抢先预约，请刷新后重试");
        }
        walletService.change(userId, amount.negate(), "PAY",
                "预约 " + court.getName() + " " + date + " " + start + ":00-" + end + ":00");
        return detail(b.getId(), userId);
    }

    public String newCheckinCode() {
        for (int i = 0; i < 10; i++) {
            StringBuilder sb = new StringBuilder("BK");
            for (int j = 0; j < 6; j++) sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
            String code = sb.toString();
            if (!bookingMapper.exists(new LambdaQueryWrapper<Booking>().eq(Booking::getCheckinCode, code))) return code;
        }
        throw new BizException("签到码生成失败，请重试");
    }

    // ================================================================ 取消

    /** 当前取消可退金额：开场前 freeCancelHours 小时以上全额，否则按比例 */
    public BigDecimal refundIfCancelNow(Booking b, LocalDateTime now) {
        if (!BOOKED.equals(b.getStatus())) return BigDecimal.ZERO;
        if (isFreeCancel(b, now)) return b.getAmount();
        return b.getAmount().multiply(BigDecimal.valueOf(props.getBooking().getLateCancelRefundPercent()))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    private boolean isFreeCancel(Booking b, LocalDateTime now) {
        return Duration.between(now, startOf(b)).toMinutes() >= props.getBooking().getFreeCancelHours() * 60L;
    }

    /** 用户取消：开场前可取消，临时取消扣信用分。管理员取消：全额退款、不扣分（如场地临时维护） */
    @Transactional
    public Booking cancel(Long bookingId, Long userId, boolean byAdmin) {
        Booking b = bookingMapper.selectById(bookingId);
        if (b == null || (!byAdmin && !b.getUserId().equals(userId))) throw new BizException("预约不存在");
        userMapper.lockById(b.getUserId());
        if (!BOOKED.equals(b.getStatus())) throw new BizException("当前状态不可取消");
        LocalDateTime now = LocalDateTime.now();
        if (!byAdmin && !startOf(b).isAfter(now)) throw new BizException("场次已开始，无法取消");

        boolean free = byAdmin || isFreeCancel(b, now);
        BigDecimal refund = byAdmin ? b.getAmount() : refundIfCancelNow(b, now);

        int n = bookingMapper.update(null, new LambdaUpdateWrapper<Booking>()
                .eq(Booking::getId, bookingId).eq(Booking::getStatus, BOOKED)
                .set(Booking::getStatus, CANCELLED)
                .set(Booking::getRefundAmount, refund)
                .set(Booking::getCancelAt, now));
        if (n == 0) throw new BizException("当前状态不可取消");
        slotMapper.delete(new LambdaQueryWrapper<BookingSlot>().eq(BookingSlot::getBookingId, bookingId));

        if (refund.signum() > 0) {
            walletService.change(b.getUserId(), refund, "REFUND",
                    (byAdmin ? "场馆取消订单 " : "取消预约 ") + b.getOrderNo() + (free ? "（全额退款）" : "（临时取消）"));
        }
        if (!free) {
            creditService.change(b.getUserId(), -props.getCredit().getLateCancelPenalty(),
                    "开场前 " + props.getBooking().getFreeCancelHours() + " 小时内取消（订单 " + b.getOrderNo() + "）");
        }
        return detail(bookingId, null);
    }

    // ================================================================ 签到

    /** 前台核验：管理员扫描用户出示的预约二维码，或手动输入签到码 */
    @Transactional
    public Booking checkinByCode(String code) {
        String c = code == null ? "" : code.trim().toUpperCase();
        Booking b = bookingMapper.selectOne(new LambdaQueryWrapper<Booking>().eq(Booking::getCheckinCode, c));
        if (b == null) throw new BizException("签到码无效");
        return doCheckin(b);
    }

    /**
     * 自助签到：用户到场后扫描场地签到屏上的动态二维码。
     * 二维码 30 秒刷新，内容为 CK|场地ID|令牌，校验通过后为该用户在此场地当前时段的预约签到。
     */
    @Transactional
    public Booking checkinByScan(Long userId, String content) {
        String[] parts = content == null ? new String[0] : content.trim().split("\\|");
        if (parts.length != 3 || !CheckinTokenService.PREFIX.equals(parts[0])) {
            throw new BizException("这不是场地签到二维码");
        }
        long courtId;
        try {
            courtId = Long.parseLong(parts[1]);
        } catch (NumberFormatException e) {
            throw new BizException("这不是场地签到二维码");
        }
        if (!checkinTokenService.verify(courtId, parts[2])) {
            throw new BizException("二维码已过期，请扫描签到屏上最新的二维码");
        }
        LocalDateTime now = LocalDateTime.now();
        Booking target = bookingMapper.selectList(new LambdaQueryWrapper<Booking>()
                        .eq(Booking::getUserId, userId).eq(Booking::getCourtId, courtId)
                        .eq(Booking::getBookDate, now.toLocalDate()).eq(Booking::getStatus, BOOKED)
                        .orderByAsc(Booking::getStartHour))
                .stream()
                .filter(b -> inCheckinWindow(b, now))
                .findFirst().orElse(null);
        if (target == null) {
            Court court = courtMapper.selectById(courtId);
            throw new BizException("你在" + (court == null ? "该场地" : "「" + court.getName() + "」") + "当前时段没有待签到的预约");
        }
        return doCheckin(target);
    }

    private boolean inCheckinWindow(Booking b, LocalDateTime now) {
        return !now.isBefore(startOf(b).minusMinutes(props.getBooking().getCheckinEarlyMinutes()))
                && now.isBefore(startOf(b).plusMinutes(props.getBooking().getNoshowAfterMinutes()))
                && now.isBefore(endOf(b));
    }

    private Booking doCheckin(Booking b) {
        userMapper.lockById(b.getUserId());
        if (CHECKED_IN.equals(b.getStatus()) || COMPLETED.equals(b.getStatus())) throw new BizException("该预约已签到");
        if (!BOOKED.equals(b.getStatus())) throw new BizException("该预约已失效");
        LocalDateTime now = LocalDateTime.now();
        int early = props.getBooking().getCheckinEarlyMinutes();
        if (now.isBefore(startOf(b).minusMinutes(early))) {
            throw new BizException("签到将在开场前 " + early + " 分钟开放");
        }
        if (!inCheckinWindow(b, now)) throw new BizException("本场签到时间已结束");

        int n = bookingMapper.update(null, new LambdaUpdateWrapper<Booking>()
                .eq(Booking::getId, b.getId()).eq(Booking::getStatus, BOOKED)
                .set(Booking::getStatus, CHECKED_IN).set(Booking::getCheckinAt, now));
        if (n == 0) throw new BizException("该预约状态已变化，请刷新");
        creditService.change(b.getUserId(), props.getCredit().getCheckinReward(), "按时签到（订单 " + b.getOrderNo() + "）");
        return detail(b.getId(), null);
    }

    // ================================================================ 定时流转

    /** 开场超时未签到 → 爽约并扣信用分；已签到且场次结束 → 已完成 */
    @Transactional
    public int settle() {
        LocalDateTime now = LocalDateTime.now();
        List<Booking> active = bookingMapper.selectList(new LambdaQueryWrapper<Booking>()
                .in(Booking::getStatus, BOOKED, CHECKED_IN)
                .le(Booking::getBookDate, now.toLocalDate()).orderByAsc(Booking::getUserId).orderByAsc(Booking::getId));
        int changed = 0;
        for (Booking b : active) {
            if (BOOKED.equals(b.getStatus())
                    && !now.isBefore(startOf(b).plusMinutes(props.getBooking().getNoshowAfterMinutes()))) {
                userMapper.lockById(b.getUserId());
                int n = bookingMapper.update(null, new LambdaUpdateWrapper<Booking>()
                        .eq(Booking::getId, b.getId()).eq(Booking::getStatus, BOOKED).set(Booking::getStatus, NO_SHOW));
                if (n > 0) {
                    creditService.change(b.getUserId(), -props.getCredit().getNoshowPenalty(),
                            "预约未到场（订单 " + b.getOrderNo() + "）");
                    changed++;
                }
            } else if (CHECKED_IN.equals(b.getStatus()) && !now.isBefore(endOf(b))) {
                changed += bookingMapper.update(null, new LambdaUpdateWrapper<Booking>()
                        .eq(Booking::getId, b.getId()).eq(Booking::getStatus, CHECKED_IN).set(Booking::getStatus, COMPLETED));
            }
        }
        return changed;
    }

    // ================================================================ 个人数据

    /** 个人中心“我的球场数据”：打球场次、时长、花费、常去场地、近 6 个月趋势、偏好时段 */
    public Map<String, Object> myStats(Long userId) {
        List<Booking> all = bookingMapper.selectList(new LambdaQueryWrapper<Booking>().eq(Booking::getUserId, userId));
        List<Booking> played = all.stream().filter(b -> COMPLETED.equals(b.getStatus()) || CHECKED_IN.equals(b.getStatus())).toList();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalBookings", all.size());
        m.put("played", played.size());
        m.put("hours", played.stream().mapToInt(b -> b.getEndHour() - b.getStartHour()).sum());
        m.put("spent", all.stream().filter(b -> !CANCELLED.equals(b.getStatus())).map(Booking::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        m.put("noShow", all.stream().filter(b -> NO_SHOW.equals(b.getStatus())).count());
        m.put("upcoming", all.stream().filter(b -> BOOKED.equals(b.getStatus())).count());
        long finished = all.stream().filter(b -> Set.of(COMPLETED, CHECKED_IN, NO_SHOW).contains(b.getStatus())).count();
        m.put("attendanceRate", finished == 0 ? 100 : Math.round(played.size() * 1000.0 / finished) / 10.0);

        // 常去场地
        Map<Long, Integer> hoursByCourt = new HashMap<>();
        played.forEach(b -> hoursByCourt.merge(b.getCourtId(), b.getEndHour() - b.getStartHour(), Integer::sum));
        Map<Long, Court> courts = hoursByCourt.isEmpty() ? Map.of() : courtMapper.selectBatchIds(hoursByCourt.keySet())
                .stream().collect(Collectors.toMap(Court::getId, Function.identity()));
        m.put("favoriteCourts", hoursByCourt.entrySet().stream()
                .sorted(Map.Entry.<Long, Integer>comparingByValue().reversed()).limit(5)
                .map(e -> {
                    Map<String, Object> x = new LinkedHashMap<>();
                    Court c = courts.get(e.getKey());
                    x.put("name", c == null ? "已删除场地" : c.getName());
                    x.put("color", c == null ? "#64748b" : c.getThemeColor());
                    x.put("hours", e.getValue());
                    return x;
                }).toList());

        // 近 6 个月每月打球小时数
        YearMonth thisMonth = YearMonth.now();
        List<String> months = new ArrayList<>();
        List<Integer> monthHours = new ArrayList<>();
        for (int i = 5; i >= 0; i--) {
            YearMonth ym = thisMonth.minusMonths(i);
            months.add(ym.getMonthValue() + "月");
            monthHours.add(played.stream().filter(b -> YearMonth.from(b.getBookDate()).equals(ym))
                    .mapToInt(b -> b.getEndHour() - b.getStartHour()).sum());
        }
        m.put("months", months);
        m.put("monthHours", monthHours);

        // 偏好时段（24 小时分布）
        int[] byHour = new int[24];
        played.forEach(b -> { for (int h = b.getStartHour(); h < b.getEndHour(); h++) byHour[h]++; });
        m.put("hourDist", byHour);
        int fav = -1;
        for (int h = 0; h < 24; h++) if (byHour[h] > 0 && (fav < 0 || byHour[h] > byHour[fav])) fav = h;
        m.put("favoriteHour", fav < 0 ? null : fav);
        return m;
    }

    // ================================================================ 查询

    public Booking detail(Long id, Long userId) {
        Booking b = bookingMapper.selectById(id);
        if (b == null || (userId != null && !b.getUserId().equals(userId))) throw new BizException("预约不存在");
        fill(List.of(b));
        return b;
    }

    public PageResult<Booking> page(Long userId, String status, String keyword, LocalDate date, Long courtId, int pageNo, int size) {
        LambdaQueryWrapper<Booking> w = new LambdaQueryWrapper<Booking>()
                .eq(userId != null, Booking::getUserId, userId)
                .eq(courtId != null, Booking::getCourtId, courtId)
                .eq(date != null, Booking::getBookDate, date)
                .orderByDesc(Booking::getBookDate).orderByDesc(Booking::getStartHour).orderByDesc(Booking::getId);
        if (status != null && !status.isBlank()) {
            // 支持逗号分隔多状态，例如 BOOKED,CHECKED_IN
            w.in(Booking::getStatus, Arrays.stream(status.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList());
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            List<Long> uids = userMapper.selectList(new LambdaQueryWrapper<User>()
                            .like(User::getNickname, kw).or().like(User::getUsername, kw).or().like(User::getPhone, kw))
                    .stream().map(User::getId).toList();
            w.and(q -> {
                q.like(Booking::getOrderNo, kw).or().eq(Booking::getCheckinCode, kw.toUpperCase());
                if (!uids.isEmpty()) q.or().in(Booking::getUserId, uids);
            });
        }
        Page<Booking> p = bookingMapper.selectPage(new Page<>(pageNo, size), w);
        fill(p.getRecords());
        return PageResult.of(p);
    }

    public void fill(List<Booking> list) {
        if (list.isEmpty()) return;
        Map<Long, Court> courts = courtMapper.selectBatchIds(list.stream().map(Booking::getCourtId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Court::getId, Function.identity()));
        Map<Long, User> users = userMapper.selectBatchIds(list.stream().map(Booking::getUserId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));
        LocalDateTime now = LocalDateTime.now();
        for (Booking b : list) {
            Court c = courts.get(b.getCourtId());
            if (c != null) {
                b.setCourtName(c.getName());
                b.setCourtColor(c.getThemeColor());
                b.setCourtLocation(c.getLocation());
                b.setCourtType(c.getCourtType());
            }
            User u = users.get(b.getUserId());
            if (u != null) {
                b.setNickname(u.getNickname());
                b.setUsername(u.getUsername());
                b.setAvatarColor(u.getAvatarColor());
            }
            boolean booked = BOOKED.equals(b.getStatus());
            b.setFreeCancel(booked && isFreeCancel(b, now));
            b.setRefundIfCancel(booked && startOf(b).isAfter(now) ? refundIfCancelNow(b, now) : BigDecimal.ZERO);
            b.setCheckinOpen(booked && inCheckinWindow(b, now));
        }
    }
}
