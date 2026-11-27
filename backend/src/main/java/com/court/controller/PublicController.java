package com.court.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.court.common.BizException;
import com.court.common.PageResult;
import com.court.common.Result;
import com.court.common.UserContext;
import com.court.config.AppProperties;
import com.court.entity.Court;
import com.court.entity.Notice;
import com.court.entity.Review;
import com.court.entity.User;
import com.court.mapper.CourtMapper;
import com.court.mapper.NoticeMapper;
import com.court.mapper.ReviewMapper;
import com.court.mapper.UserMapper;
import com.court.service.BookingService;
import com.court.service.StatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/** 无需登录即可访问的接口（带 token 时可识别当前用户） */
@RestController
@RequestMapping("/api/public")
@RequiredArgsConstructor
public class PublicController {
    private final CourtMapper courtMapper;
    private final ReviewMapper reviewMapper;
    private final NoticeMapper noticeMapper;
    private final UserMapper userMapper;
    private final StatsService statsService;
    private final BookingService bookingService;
    private final AppProperties props;

    @GetMapping("/courts")
    public Result<List<Map<String, Object>>> courts(@RequestParam(required = false) String type) {
        List<Court> courts = courtMapper.selectList(new LambdaQueryWrapper<Court>()
                .ne(Court::getStatus, "CLOSED")
                .eq(type != null && !type.isBlank(), Court::getCourtType, type)
                .orderByAsc(Court::getId));
        Map<Long, List<Review>> reviews = reviewMapper.selectList(null).stream().collect(Collectors.groupingBy(Review::getCourtId));
        return Result.ok(courts.stream().map(c -> withRating(c, reviews.getOrDefault(c.getId(), List.of()))).toList());
    }

    @GetMapping("/courts/{id}")
    public Result<Map<String, Object>> court(@PathVariable Long id) {
        Court c = courtMapper.selectById(id);
        if (c == null || "CLOSED".equals(c.getStatus())) throw new BizException(404, "场地不存在");
        List<Review> reviews = reviewMapper.selectList(new LambdaQueryWrapper<Review>().eq(Review::getCourtId, id));
        Map<String, Object> m = withRating(c, reviews);
        // 评分分布 5 星 → 1 星
        long[] dist = new long[5];
        reviews.forEach(r -> dist[5 - r.getRating()]++);
        m.put("ratingDist", dist);
        return Result.ok(m);
    }

    @GetMapping("/courts/{id}/reviews")
    public Result<PageResult<Review>> reviews(@PathVariable Long id,
                                              @RequestParam(defaultValue = "1") int page,
                                              @RequestParam(defaultValue = "10") int size) {
        Page<Review> p = reviewMapper.selectPage(new Page<>(Math.max(1, page), Math.max(1, Math.min(size, 50))),
                new LambdaQueryWrapper<Review>().eq(Review::getCourtId, id)
                        .orderByDesc(Review::getCreatedAt).orderByDesc(Review::getId));
        fillReviewer(p.getRecords());
        return Result.ok(PageResult.of(p));
    }

    /** 单个场地未来 N 天（含今天）的逐小时空闲情况，场地详情页使用 */
    @GetMapping("/courts/{id}/availability")
    public Result<List<Map<String, Object>>> availability(@PathVariable Long id,
                                                          @RequestParam(defaultValue = "7") int days) {
        Court c = courtMapper.selectById(id);
        if (c == null || "CLOSED".equals(c.getStatus())) throw new BizException(404, "场地不存在");
        int n = Math.max(1, Math.min(days, props.getBooking().getMaxDaysAhead() + 1));
        LocalDate today = LocalDate.now();
        Long uid = UserContext.userIdOrNull();
        List<Map<String, Object>> res = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            LocalDate date = today.plusDays(i);
            Map<String, Object> s = bookingService.schedule(date, uid, false);
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> rows = (List<Map<String, Object>>) s.get("rows");
            rows.stream().filter(r -> ((Court) r.get("court")).getId().equals(id)).findFirst().ifPresent(r -> {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> cells = (List<Map<String, Object>>) r.get("cells");
                List<Map<String, Object>> own = cells.stream()
                        .filter(x -> (int) x.get("hour") >= c.getOpenHour() && (int) x.get("hour") < c.getCloseHour()).toList();
                Map<String, Object> day = new LinkedHashMap<>();
                day.put("date", date);
                day.put("freeSlots", own.stream().filter(x -> "FREE".equals(x.get("state"))).count());
                day.put("totalSlots", own.size());
                day.put("cells", own);
                res.add(day);
            });
        }
        return Result.ok(res);
    }

    /** 首页“球友说”：最新的高分评价 */
    @GetMapping("/reviews/latest")
    public Result<List<Review>> latestReviews(@RequestParam(defaultValue = "8") int size) {
        List<Review> list = reviewMapper.selectList(new LambdaQueryWrapper<Review>()
                .ge(Review::getRating, 4).isNotNull(Review::getContent).ne(Review::getContent, "")
                .orderByDesc(Review::getCreatedAt).last("LIMIT " + Math.max(1, Math.min(size, 20))));
        fillReviewer(list);
        if (!list.isEmpty()) {
            Map<Long, Court> courts = courtMapper.selectBatchIds(list.stream().map(Review::getCourtId).collect(Collectors.toSet()))
                    .stream().collect(Collectors.toMap(Court::getId, c -> c));
            list.forEach(r -> {
                Court c = courts.get(r.getCourtId());
                if (c != null) r.setCourtName(c.getName());
            });
        }
        return Result.ok(list);
    }

    /** 预约日历：游客也能看空闲情况，登录后会标出自己的预约 */
    @GetMapping("/schedule")
    public Result<Map<String, Object>> schedule(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        LocalDate today = LocalDate.now();
        if (date.isBefore(today.minusDays(30)) || date.isAfter(today.plusDays(30))) {
            throw new BizException("日期超出可查询范围");
        }
        return Result.ok(bookingService.schedule(date, UserContext.userIdOrNull(), false));
    }

    /** 预约规则，前端用于展示和校验 */
    @GetMapping("/rules")
    public Result<Map<String, Object>> rules() {
        AppProperties.Booking b = props.getBooking();
        AppProperties.Credit c = props.getCredit();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("maxDaysAhead", b.getMaxDaysAhead());
        m.put("maxHours", b.getMaxHours());
        m.put("minCredit", b.getMinCredit());
        m.put("freeCancelHours", b.getFreeCancelHours());
        m.put("lateCancelRefundPercent", b.getLateCancelRefundPercent());
        m.put("checkinEarlyMinutes", b.getCheckinEarlyMinutes());
        m.put("noshowAfterMinutes", b.getNoshowAfterMinutes());
        m.put("peakFrom", BookingService.PEAK_FROM);
        m.put("qrPeriodSeconds", Math.max(10, b.getQrPeriodSeconds()));
        m.put("checkinReward", c.getCheckinReward());
        m.put("noshowPenalty", c.getNoshowPenalty());
        m.put("lateCancelPenalty", c.getLateCancelPenalty());
        return Result.ok(m);
    }

    @GetMapping("/notices")
    public Result<List<Notice>> notices() {
        return Result.ok(noticeMapper.selectList(new LambdaQueryWrapper<Notice>()
                .orderByDesc(Notice::getPinned).orderByDesc(Notice::getId).last("LIMIT 20")));
    }

    @GetMapping("/stats")
    public Result<Map<String, Object>> stats() {
        return Result.ok(statsService.publicStats());
    }

    private void fillReviewer(List<Review> list) {
        if (list.isEmpty()) return;
        Map<Long, User> users = userMapper.selectBatchIds(list.stream().map(Review::getUserId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(User::getId, u -> u));
        list.forEach(r -> {
            User u = users.get(r.getUserId());
            if (u != null) {
                r.setNickname(u.getNickname());
                r.setAvatarColor(u.getAvatarColor());
            }
        });
    }

    private Map<String, Object> withRating(Court c, List<Review> reviews) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("court", c);
        m.put("reviewCount", reviews.size());
        m.put("rating", reviews.isEmpty() ? null : BigDecimal.valueOf(reviews.stream().mapToInt(Review::getRating).average().orElse(0))
                .setScale(1, RoundingMode.HALF_UP));
        return m;
    }
}
