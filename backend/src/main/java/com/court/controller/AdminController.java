package com.court.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.court.common.BizException;
import com.court.common.PageResult;
import com.court.common.Result;
import com.court.service.MoneyCommandService;
import com.court.common.UserContext;
import com.court.dto.Dtos;
import com.court.entity.*;
import com.court.mapper.*;
import com.court.service.BookingService;
import com.court.service.CheckinTokenService;
import com.court.service.CreditService;
import com.court.service.StatsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 管理端接口，拦截器已校验 ADMIN 角色 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {
    private static final Set<String> COURT_STATUS = Set.of("OPEN", "MAINTAIN", "CLOSED");

    private final CourtMapper courtMapper;
    private final UserMapper userMapper;
    private final NoticeMapper noticeMapper;
    private final ReviewMapper reviewMapper;
    private final BookingMapper bookingMapper;
    private final CreditLogMapper creditLogMapper;
    private final WalletLogMapper walletLogMapper;
    private final BookingService bookingService;
    private final MoneyCommandService commands;
    private final CreditService creditService;
    private final StatsService statsService;
    private final CheckinTokenService checkinTokenService;

    // ---------------------------------------------------------------- 大屏
    @GetMapping("/dashboard")
    public Result<Map<String, Object>> dashboard(@RequestParam(defaultValue = "30") int days) {
        return Result.ok(statsService.dashboard(Math.max(7, Math.min(days, 90))));
    }

    // ---------------------------------------------------------------- 场地
    @GetMapping("/courts")
    public Result<List<Court>> courts() {
        return Result.ok(courtMapper.selectList(new LambdaQueryWrapper<Court>().orderByAsc(Court::getId)));
    }

    @PostMapping("/courts")
    public Result<Court> addCourt(@Valid @RequestBody Dtos.CourtReq req) {
        Court c = toCourt(req);
        courtMapper.insert(c);
        return Result.ok(courtMapper.selectById(c.getId()));
    }

    @PutMapping("/courts/{id}")
    public Result<Court> updateCourt(@PathVariable Long id, @Valid @RequestBody Dtos.CourtReq req) {
        if (courtMapper.selectById(id) == null) throw new BizException("场地不存在");
        Court c = toCourt(req);
        c.setId(id);
        courtMapper.updateById(c);
        return Result.ok(courtMapper.selectById(id));
    }

    /** 场地签到屏：返回当前动态二维码内容，前端每个周期轮询刷新 */
    @GetMapping("/courts/{id}/checkin-qr")
    public Result<Map<String, Object>> checkinQr(@PathVariable Long id) {
        Court c = courtMapper.selectById(id);
        if (c == null) throw new BizException("场地不存在");
        Map<String, Object> m = new LinkedHashMap<>(checkinTokenService.current(id));
        m.put("court", c);
        // 附带今天该场地的场次，签到屏上滚动展示
        List<Booking> today = bookingMapper.selectList(new LambdaQueryWrapper<Booking>()
                .eq(Booking::getCourtId, id).eq(Booking::getBookDate, LocalDate.now())
                .ne(Booking::getStatus, BookingService.CANCELLED).orderByAsc(Booking::getStartHour));
        m.put("today", today.stream().map(b -> Map.of(
                "startHour", b.getStartHour(), "endHour", b.getEndHour(), "status", b.getStatus())).toList());
        return Result.ok(m);
    }

    private Court toCourt(Dtos.CourtReq req) {
        if (req.getOpenHour() >= req.getCloseHour()) throw new BizException("关门时间必须晚于开门时间");
        if (!COURT_STATUS.contains(req.getStatus())) throw new BizException("场地状态不合法");
        if (!Set.of("INDOOR", "OUTDOOR").contains(req.getCourtType())) throw new BizException("场地类型不合法");
        if (req.getThemeColor() != null && !req.getThemeColor().isBlank() && !req.getThemeColor().matches("^#[0-9a-fA-F]{6}$")) {
            throw new BizException("主题色格式应为 #RRGGBB");
        }
        Court c = new Court();
        BeanUtils.copyProperties(req, c);
        if (c.getCapacity() == null) c.setCapacity(10);
        if (c.getThemeColor() == null || c.getThemeColor().isBlank()) c.setThemeColor("#ff6b1a");
        return c;
    }

    // ---------------------------------------------------------------- 预约
    @GetMapping("/bookings")
    public Result<PageResult<Booking>> bookings(@RequestParam(required = false) String status,
                                                @RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                                @RequestParam(required = false) Long courtId,
                                                @RequestParam(defaultValue = "1") int page,
                                                @RequestParam(defaultValue = "10") int size) {
        return Result.ok(bookingService.page(null, status, keyword, date, courtId,
                Math.max(1, page), Math.max(1, Math.min(size, 100))));
    }

    /** 管理端日历：同用户端日历，额外带上预约人 */
    @GetMapping("/schedule")
    public Result<Map<String, Object>> schedule(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.ok(bookingService.schedule(date, null, true));
    }

    @GetMapping("/bookings/{id}")
    public Result<Booking> booking(@PathVariable Long id) {
        return Result.ok(bookingService.detail(id, null));
    }

    @PostMapping("/bookings/{id}/cancel")
    public Result<Booking> cancel(@PathVariable Long id, 
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @RequestHeader(value = "X-Request-Time", required = false) String time) {
        Long uid = UserContext.userId();
        return Result.ok(commands.execute(uid, key, time, "admin-cancel", id, Booking.class, () -> bookingService.cancel(id, uid, true)));
    }

    /** 前台核验签到：扫用户的预约二维码或手输签到码 */
    @PostMapping("/checkin")
    public Result<Booking> checkin(@Valid @RequestBody Dtos.CheckinReq req) {
        return Result.ok(bookingService.checkinByCode(req.getCode()));
    }

    /** 手动触发一次状态流转（定时任务每分钟也会自动执行） */
    @PostMapping("/settle")
    public Result<Integer> settle() {
        return Result.ok(bookingService.settle());
    }

    // ---------------------------------------------------------------- 用户
    @GetMapping("/users")
    public Result<PageResult<User>> users(@RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) String role,
                                          @RequestParam(defaultValue = "1") int page,
                                          @RequestParam(defaultValue = "10") int size) {
        LambdaQueryWrapper<User> w = new LambdaQueryWrapper<User>()
                .eq(role != null && !role.isBlank(), User::getRole, role)
                .orderByDesc(User::getId);
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            w.and(q -> q.like(User::getUsername, kw).or().like(User::getNickname, kw).or().like(User::getPhone, kw));
        }
        return Result.ok(PageResult.of(userMapper.selectPage(new Page<>(Math.max(1, page), Math.max(1, Math.min(size, 100))), w)));
    }

    /** 用户详情：基本信息 + 最近信用记录 + 最近钱包流水 + 预约统计 */
    @GetMapping("/users/{id}")
    public Result<Map<String, Object>> userDetail(@PathVariable Long id) {
        User u = userMapper.selectById(id);
        if (u == null) throw new BizException("用户不存在");
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("user", u);
        m.put("creditLevel", CreditService.level(u.getCreditScore()));
        m.put("creditLogs", creditLogMapper.selectList(new LambdaQueryWrapper<CreditLog>()
                .eq(CreditLog::getUserId, id).orderByDesc(CreditLog::getId).last("LIMIT 20")));
        m.put("walletLogs", walletLogMapper.selectList(new LambdaQueryWrapper<WalletLog>()
                .eq(WalletLog::getUserId, id).orderByDesc(WalletLog::getId).last("LIMIT 20")));
        m.put("stats", bookingService.myStats(id));
        return Result.ok(m);
    }

    @PutMapping("/users/{id}")
    @Transactional
    public Result<User> updateUser(@PathVariable Long id, @Valid @RequestBody Dtos.UserAdminReq req) {
        User u = userMapper.lockById(id);
        if (u == null) throw new BizException("用户不存在");
        if (req.getStatus() != null) {
            if ("ADMIN".equals(u.getRole()) && req.getStatus() != 1) throw new BizException("不能禁用管理员账号");
            User upd = new User();
            upd.setId(id);
            upd.setStatus(req.getStatus() == 1 ? 1 : 0);
            userMapper.updateById(upd);
        }
        if (req.getCreditScore() != null) {
            int target = Math.max(0, Math.min(CreditService.MAX, req.getCreditScore()));
            String reason = req.getReason() == null || req.getReason().isBlank() ? "管理员调整" : "管理员调整：" + req.getReason().trim();
            creditService.change(id, target - u.getCreditScore(), reason);
        }
        return Result.ok(userMapper.selectById(id));
    }

    // ---------------------------------------------------------------- 公告
    @GetMapping("/notices")
    public Result<List<Notice>> notices() {
        return Result.ok(noticeMapper.selectList(new LambdaQueryWrapper<Notice>().orderByDesc(Notice::getPinned).orderByDesc(Notice::getId)));
    }

    @PostMapping("/notices")
    public Result<Notice> addNotice(@Valid @RequestBody Dtos.NoticeReq req) {
        Notice n = new Notice();
        n.setTitle(req.getTitle().trim());
        n.setContent(req.getContent());
        n.setPinned(req.getPinned() != null && req.getPinned() == 1 ? 1 : 0);
        noticeMapper.insert(n);
        return Result.ok(noticeMapper.selectById(n.getId()));
    }

    @PutMapping("/notices/{id}")
    public Result<Notice> updateNotice(@PathVariable Long id, @Valid @RequestBody Dtos.NoticeReq req) {
        Notice n = noticeMapper.selectById(id);
        if (n == null) throw new BizException("公告不存在");
        n.setTitle(req.getTitle().trim());
        n.setContent(req.getContent());
        n.setPinned(req.getPinned() != null && req.getPinned() == 1 ? 1 : 0);
        noticeMapper.updateById(n);
        return Result.ok(n);
    }

    @DeleteMapping("/notices/{id}")
    public Result<Void> deleteNotice(@PathVariable Long id) {
        noticeMapper.deleteById(id);
        return Result.ok();
    }

    // ---------------------------------------------------------------- 评价
    @GetMapping("/reviews")
    public Result<PageResult<Review>> reviews(@RequestParam(required = false) Long courtId,
                                              @RequestParam(required = false) Integer rating,
                                              @RequestParam(defaultValue = "1") int page,
                                              @RequestParam(defaultValue = "10") int size) {
        Page<Review> p = reviewMapper.selectPage(new Page<>(Math.max(1, page), Math.max(1, Math.min(size, 100))),
                new LambdaQueryWrapper<Review>()
                        .eq(courtId != null, Review::getCourtId, courtId)
                        .eq(rating != null, Review::getRating, rating)
                        .orderByDesc(Review::getCreatedAt).orderByDesc(Review::getId));
        if (!p.getRecords().isEmpty()) {
            Map<Long, User> users = userMapper.selectBatchIds(p.getRecords().stream().map(Review::getUserId).collect(Collectors.toSet()))
                    .stream().collect(Collectors.toMap(User::getId, u -> u));
            Map<Long, Court> courts = courtMapper.selectBatchIds(p.getRecords().stream().map(Review::getCourtId).collect(Collectors.toSet()))
                    .stream().collect(Collectors.toMap(Court::getId, c -> c));
            p.getRecords().forEach(r -> {
                User u = users.get(r.getUserId());
                if (u != null) {
                    r.setNickname(u.getNickname());
                    r.setAvatarColor(u.getAvatarColor());
                }
                Court c = courts.get(r.getCourtId());
                if (c != null) r.setCourtName(c.getName());
            });
        }
        return Result.ok(PageResult.of(p));
    }

    /** 删除违规评价，同时把对应预约标记为未评价 */
    @DeleteMapping("/reviews/{id}")
    @Transactional
    public Result<Void> deleteReview(@PathVariable Long id) {
        Review r = reviewMapper.selectById(id);
        if (r == null) return Result.ok();
        reviewMapper.deleteById(id);
        Booking upd = new Booking();
        upd.setId(r.getBookingId());
        upd.setReviewed(0);
        bookingMapper.updateById(upd);
        return Result.ok();
    }
}
