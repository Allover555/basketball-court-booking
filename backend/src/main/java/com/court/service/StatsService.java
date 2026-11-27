package com.court.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.court.entity.*;
import com.court.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/** 数据大屏统计，全部在内存聚合（毕设数据量级足够，且对 H2/MySQL 通用） */
@Service
@RequiredArgsConstructor
public class StatsService {
    private static final Set<String> VALID = Set.of(BookingService.BOOKED, BookingService.CHECKED_IN,
            BookingService.COMPLETED, BookingService.NO_SHOW);

    private final BookingMapper bookingMapper;
    private final CourtMapper courtMapper;
    private final UserMapper userMapper;
    private final ReviewMapper reviewMapper;

    public Map<String, Object> dashboard(int days) {
        LocalDate today = LocalDate.now();
        LocalDate from = today.minusDays(days - 1L);
        List<Booking> all = bookingMapper.selectList(new LambdaQueryWrapper<Booking>()
                .ge(Booking::getBookDate, from).le(Booking::getBookDate, today.plusDays(7)));
        List<Booking> inRange = all.stream().filter(b -> !b.getBookDate().isAfter(today)).toList();
        List<Booking> valid = inRange.stream().filter(b -> VALID.contains(b.getStatus())).toList();
        List<Court> courts = courtMapper.selectList(null);

        Map<String, Object> res = new LinkedHashMap<>();

        // ---- 顶部 KPI
        BigDecimal revenue = valid.stream().map(Booking::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal lateFee = inRange.stream().filter(b -> BookingService.CANCELLED.equals(b.getStatus()) && b.getRefundAmount() != null)
                .map(b -> b.getAmount().subtract(b.getRefundAmount())).reduce(BigDecimal.ZERO, BigDecimal::add);
        long hoursBooked = valid.stream().mapToLong(b -> b.getEndHour() - b.getStartHour()).sum();
        long hoursAvailable = courts.stream().filter(c -> !"CLOSED".equals(c.getStatus()))
                .mapToLong(c -> c.getCloseHour() - c.getOpenHour()).sum() * days;
        long noShow = inRange.stream().filter(b -> BookingService.NO_SHOW.equals(b.getStatus())).count();
        long finished = inRange.stream().filter(b -> Set.of(BookingService.CHECKED_IN, BookingService.COMPLETED, BookingService.NO_SHOW)
                .contains(b.getStatus())).count();
        List<Booking> todays = all.stream().filter(b -> b.getBookDate().equals(today) && VALID.contains(b.getStatus())).toList();

        Map<String, Object> kpi = new LinkedHashMap<>();
        kpi.put("revenue", revenue.add(lateFee));
        kpi.put("orders", valid.size());
        kpi.put("utilization", hoursAvailable == 0 ? 0 : pct(hoursBooked, hoursAvailable));
        kpi.put("noShowRate", finished == 0 ? 0 : pct(noShow, finished));
        kpi.put("users", userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getRole, "USER")));
        kpi.put("newUsers", userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getRole, "USER")
                .ge(User::getCreatedAt, from.atStartOfDay())));
        kpi.put("todayOrders", todays.size());
        kpi.put("todayRevenue", todays.stream().map(Booking::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
        kpi.put("upcoming", all.stream().filter(b -> b.getBookDate().isAfter(today) && BookingService.BOOKED.equals(b.getStatus())).count());
        List<Review> reviews = reviewMapper.selectList(null);
        kpi.put("avgRating", reviews.isEmpty() ? 0 : BigDecimal.valueOf(reviews.stream().mapToInt(Review::getRating).average().orElse(0))
                .setScale(1, RoundingMode.HALF_UP));
        res.put("kpi", kpi);

        // ---- 营收 & 订单趋势
        List<String> dates = new ArrayList<>();
        List<BigDecimal> revSeries = new ArrayList<>();
        List<Long> orderSeries = new ArrayList<>();
        Map<LocalDate, List<Booking>> byDate = valid.stream().collect(Collectors.groupingBy(Booking::getBookDate));
        for (LocalDate d = from; !d.isAfter(today); d = d.plusDays(1)) {
            List<Booking> l = byDate.getOrDefault(d, List.of());
            dates.add(d.getMonthValue() + "/" + d.getDayOfMonth());
            revSeries.add(l.stream().map(Booking::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
            orderSeries.add((long) l.size());
        }
        res.put("trend", Map.of("dates", dates, "revenue", revSeries, "orders", orderSeries));

        // ---- 星期 × 小时 热力图（预约小时数）
        int[][] heat = new int[7][24];
        for (Booking b : valid) {
            int dow = b.getBookDate().getDayOfWeek().getValue() - 1;
            for (int h = b.getStartHour(); h < b.getEndHour(); h++) heat[dow][h]++;
        }
        int minH = courts.stream().mapToInt(Court::getOpenHour).min().orElse(8);
        int maxH = courts.stream().mapToInt(Court::getCloseHour).max().orElse(22);
        List<int[]> heatData = new ArrayList<>();
        for (int d = 0; d < 7; d++) for (int h = minH; h < maxH; h++) heatData.add(new int[]{h - minH, d, heat[d][h]});
        List<String> hours = new ArrayList<>();
        for (int h = minH; h < maxH; h++) hours.add(h + ":00");
        res.put("heatmap", Map.of("hours", hours, "days", List.of("周一", "周二", "周三", "周四", "周五", "周六", "周日"), "data", heatData));

        // ---- 场地排行（营收 + 使用率）
        Map<Long, List<Booking>> byCourt = valid.stream().collect(Collectors.groupingBy(Booking::getCourtId));
        // Use the current opening hours as the denominator; historical schedule revisions are not recorded.
        List<Court> openCourts = courts.stream().filter(c -> "OPEN".equals(c.getStatus()))
                .sorted(Comparator.comparing(Court::getId)).toList();
        List<List<Number>> occupancy = new ArrayList<>();
        for (int i = 0; i < openCourts.size(); i++) {
            Court court = openCourts.get(i);
            int[] taken = new int[24];
            for (Booking b : byCourt.getOrDefault(court.getId(), List.of())) {
                for (int h = b.getStartHour(); h < b.getEndHour(); h++) taken[h]++;
            }
            for (int h = court.getOpenHour(); h < court.getCloseHour(); h++) {
                occupancy.add(List.of(h - minH, i, pct(taken[h], days), taken[h]));
            }
        }
        res.put("courtHeatmap", Map.of("hours", hours, "courts", openCourts.stream().map(Court::getName).toList(), "cells", occupancy));
        List<Map<String, Object>> rank = new ArrayList<>();
        for (Court c : courts) {
            List<Booking> l = byCourt.getOrDefault(c.getId(), List.of());
            long h = l.stream().mapToLong(b -> b.getEndHour() - b.getStartHour()).sum();
            long avail = (long) (c.getCloseHour() - c.getOpenHour()) * days;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", c.getName());
            m.put("color", c.getThemeColor());
            m.put("revenue", l.stream().map(Booking::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
            m.put("hours", h);
            m.put("utilization", avail == 0 ? 0 : pct(h, avail));
            rank.add(m);
        }
        rank.sort((a, b) -> ((BigDecimal) b.get("revenue")).compareTo((BigDecimal) a.get("revenue")));
        res.put("courtRank", rank);

        // ---- 订单状态分布
        Map<String, Long> status = inRange.stream().collect(Collectors.groupingBy(Booking::getStatus, Collectors.counting()));
        res.put("statusDist", status);

        // ---- 室内 / 室外 & 高峰 / 平峰 小时占比
        Map<Long, Court> courtMap = courts.stream().collect(Collectors.toMap(Court::getId, c -> c));
        long peak = 0, offPeak = 0;
        for (Booking b : valid) for (int h = b.getStartHour(); h < b.getEndHour(); h++) {
            if (BookingService.isPeak(b.getBookDate(), h)) peak++; else offPeak++;
        }
        Map<String, Long> typeHours = valid.stream().collect(Collectors.groupingBy(
                b -> "INDOOR".equals(Optional.ofNullable(courtMap.get(b.getCourtId())).map(Court::getCourtType).orElse("")) ? "室内" : "室外",
                Collectors.summingLong(b -> b.getEndHour() - b.getStartHour())));
        res.put("peakDist", Map.of("高峰时段", peak, "平峰时段", offPeak));
        res.put("typeDist", typeHours);

        // ---- 信用分分布
        List<User> users = userMapper.selectList(new LambdaQueryWrapper<User>().eq(User::getRole, "USER"));
        Map<String, Long> credit = new LinkedHashMap<>();
        credit.put("95-100", users.stream().filter(u -> u.getCreditScore() >= 95).count());
        credit.put("80-94", users.stream().filter(u -> u.getCreditScore() >= 80 && u.getCreditScore() < 95).count());
        credit.put("60-79", users.stream().filter(u -> u.getCreditScore() >= 60 && u.getCreditScore() < 80).count());
        credit.put("<60", users.stream().filter(u -> u.getCreditScore() < 60).count());
        res.put("creditDist", credit);

        // ---- 实时动态：最近 10 条订单
        List<Booking> latest = bookingMapper.selectList(new LambdaQueryWrapper<Booking>()
                .orderByDesc(Booking::getCreatedAt).orderByDesc(Booking::getId).last("LIMIT 12"));
        Map<Long, User> um = latest.isEmpty() ? Map.of() : userMapper.selectBatchIds(latest.stream().map(Booking::getUserId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(User::getId, u -> u));
        res.put("latest", latest.stream().map(b -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("nickname", Optional.ofNullable(um.get(b.getUserId())).map(User::getNickname).orElse("-"));
            m.put("court", Optional.ofNullable(courtMap.get(b.getCourtId())).map(Court::getName).orElse("-"));
            m.put("date", b.getBookDate());
            m.put("start", b.getStartHour());
            m.put("end", b.getEndHour());
            m.put("amount", b.getAmount());
            m.put("status", b.getStatus());
            m.put("createdAt", b.getCreatedAt());
            return m;
        }).toList());

        res.put("generatedAt", LocalDateTime.now());
        return res;
    }

    /** 首页公开统计 */
    public Map<String, Object> publicStats() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("courts", courtMapper.selectCount(new LambdaQueryWrapper<Court>().ne(Court::getStatus, "CLOSED")));
        m.put("users", userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getRole, "USER")));
        List<Booking> l = bookingMapper.selectList(new LambdaQueryWrapper<Booking>().in(Booking::getStatus, VALID));
        m.put("hours", l.stream().mapToLong(b -> b.getEndHour() - b.getStartHour()).sum());
        m.put("bookings", l.size());
        List<Review> reviews = reviewMapper.selectList(null);
        m.put("rating", reviews.isEmpty() ? null : BigDecimal.valueOf(reviews.stream().mapToInt(Review::getRating).average().orElse(0))
                .setScale(1, RoundingMode.HALF_UP));
        return m;
    }

    private static BigDecimal pct(long a, long b) {
        return BigDecimal.valueOf(a).movePointRight(2).divide(BigDecimal.valueOf(b), 1, RoundingMode.HALF_UP);
    }

    static boolean isWeekend(LocalDate d) {
        return d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY;
    }
}
