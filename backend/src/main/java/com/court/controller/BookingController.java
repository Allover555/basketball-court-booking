package com.court.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.court.common.BizException;
import com.court.common.PageResult;
import com.court.common.Result;
import com.court.service.MoneyCommandService;
import com.court.common.UserContext;
import com.court.dto.Dtos;
import com.court.entity.Booking;
import com.court.entity.Review;
import com.court.mapper.BookingMapper;
import com.court.mapper.ReviewMapper;
import com.court.service.BookingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/bookings")
@RequiredArgsConstructor
public class BookingController {
    private final BookingService bookingService;
    private final MoneyCommandService commands;
    private final BookingMapper bookingMapper;
    private final ReviewMapper reviewMapper;

    @PostMapping
    public Result<Booking> create(@Valid @RequestBody Dtos.BookingReq req, 
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @RequestHeader(value = "X-Request-Time", required = false) String time) {
        Long uid = UserContext.userId();
        return Result.ok(commands.execute(uid, key, time, "book", req, Booking.class, () -> bookingService.create(uid, req)));
    }

    /** 我的预约，status 支持逗号分隔多个 */
    @GetMapping
    public Result<PageResult<Booking>> mine(@RequestParam(required = false) String status,
                                            @RequestParam(defaultValue = "1") int page,
                                            @RequestParam(defaultValue = "10") int size) {
        return Result.ok(bookingService.page(UserContext.userId(), status, null, null, null,
                Math.max(1, page), Math.max(1, Math.min(size, 50))));
    }

    @GetMapping("/{id}")
    public Result<Booking> detail(@PathVariable Long id) {
        return Result.ok(bookingService.detail(id, UserContext.userId()));
    }

    @PostMapping("/{id}/cancel")
    public Result<Booking> cancel(@PathVariable Long id, 
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @RequestHeader(value = "X-Request-Time", required = false) String time) {
        Long uid = UserContext.userId();
        return Result.ok(commands.execute(uid, key, time, "cancel", id, Booking.class, () -> bookingService.cancel(id, uid, false)));
    }

    /** 自助签到：扫描场地签到屏的动态二维码 */
    @PostMapping("/scan-checkin")
    public Result<Booking> scanCheckin(@Valid @RequestBody Dtos.ScanReq req) {
        return Result.ok(bookingService.checkinByScan(UserContext.userId(), req.getContent()));
    }

    @PostMapping("/review")
    @Transactional
    public Result<Void> review(@Valid @RequestBody Dtos.ReviewReq req) {
        Long uid = UserContext.userId();
        Booking b = bookingMapper.selectById(req.getBookingId());
        if (b == null || !b.getUserId().equals(uid)) throw new BizException("预约不存在");
        if (!BookingService.COMPLETED.equals(b.getStatus()) && !BookingService.CHECKED_IN.equals(b.getStatus())) {
            throw new BizException("签到打球后才能评价哦");
        }
        if (reviewMapper.exists(new LambdaQueryWrapper<Review>().eq(Review::getBookingId, b.getId()))) {
            throw new BizException("已经评价过了");
        }
        Review r = new Review();
        r.setBookingId(b.getId());
        r.setUserId(uid);
        r.setCourtId(b.getCourtId());
        r.setRating(req.getRating());
        r.setContent(req.getContent() == null ? null : req.getContent().trim());
        try {
            reviewMapper.insert(r);
        } catch (DataIntegrityViolationException e) {
            throw new BizException("已经评价过了");
        }
        Booking upd = new Booking();
        upd.setId(b.getId());
        upd.setReviewed(1);
        bookingMapper.updateById(upd);
        return Result.ok();
    }

    /** 我的打球数据：总场次、总时长、常去场地、月度趋势等 */
    @GetMapping("/my-stats")
    public Result<Map<String, Object>> myStats() {
        return Result.ok(bookingService.myStats(UserContext.userId()));
    }
}
