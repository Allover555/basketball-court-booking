package com.court.config;

import com.court.entity.*;
import com.court.mapper.*;
import com.court.service.BookingService;
import com.court.service.CreditService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 首次启动（用户表为空）时生成演示数据：
 * 管理员、14 位球友、7 块场地、公告、近 45 天历史预约 + 未来 7 天预约、评价、信用与钱包流水。
 * 生成规则与真实业务一致：同一场地同一时段只有一单，同一用户同一时间只在一个场地，
 * 余额 = 充值 - 支付 + 退款，信用分 = 100 + 各条信用流水之和。
 */
@Slf4j
@Component
@ConditionalOnProperty(name="app.seed-demo", havingValue="true", matchIfMissing=true)
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {
    private final UserMapper userMapper;
    private final CourtMapper courtMapper;
    private final BookingMapper bookingMapper;
    private final BookingSlotMapper slotMapper;
    private final ReviewMapper reviewMapper;
    private final NoticeMapper noticeMapper;
    private final CreditLogMapper creditLogMapper;
    private final WalletLogMapper walletLogMapper;
    private final BCryptPasswordEncoder encoder;
    private final AppProperties props;

    private final Random rnd = new Random(20261127);

    /** 每个用户的内存账本，最后一次性回写 */
    private static final class Ledger {
        User user;
        BigDecimal balance = BigDecimal.ZERO;
        int credit = CreditService.MAX;
        /** 已占用的“日期-小时”，防止同一人同时出现在两块场地 */
        Set<String> busy = new HashSet<>();
        List<WalletLog> wallet = new ArrayList<>();
        List<CreditLog> credits = new ArrayList<>();
    }

    private final Map<Long, Ledger> ledgers = new LinkedHashMap<>();
    private int seq = 0;

    @Override
    @Transactional
    public void run(String... args) {
        if (userMapper.selectCount(null) > 0) return;
        log.info("首次启动，生成演示数据...");

        String adminPwd = encoder.encode("admin123");
        String userPwd = encoder.encode("123456");
        user("admin", adminPwd, "场馆管理员", "13800000000", "#ff6b1a", "ADMIN", 90);

        String[][] people = {
                {"demo", "篮下小王", "#3b82f6"}, {"kobe24", "曼巴精神", "#a855f7"}, {"curry30", "三分雨", "#eab308"},
                {"lbj23", "詹皇附体", "#ef4444"}, {"dunk_li", "扣篮李", "#22c55e"}, {"chen_pg", "控卫老陈", "#14b8a6"},
                {"zhang3", "张三分", "#ec4899"}, {"sun_c", "中锋孙", "#f97316"}, {"zhao_x", "赵小跑", "#6366f1"},
                {"qian_d", "钱大个", "#84cc16"}, {"wu_jump", "吴弹簧", "#06b6d4"}, {"zheng_f", "郑防守", "#f43f5e"},
                {"night_b", "夜猫球友", "#8b5cf6"}, {"rookie", "新秀小周", "#10b981"},
        };
        List<User> users = new ArrayList<>();
        for (String[] p : people) {
            User u = user(p[0], userPwd, p[1], "139" + String.format("%08d", rnd.nextInt(100_000_000)), p[2], "USER",
                    p[0].equals("rookie") ? 3 : 20 + rnd.nextInt(70));
            users.add(u);
            ledgers.put(u.getId(), new Ledger());
            ledgers.get(u.getId()).user = u;
        }

        List<Court> courts = List.of(
                court("1号 · 主馆木地板", "INDOOR", "枫木地板", "体育馆一层东侧", "标准 FIBA 尺寸全场，职业级减震枫木地板，四面 LED 无影照明，配电子记分牌与 24 秒计时器，可承办正式比赛。", "空调,电子记分,更衣室,淋浴,饮水机", 120, 160, 8, 22, "#ff6b1a"),
                court("2号 · 主馆木地板", "INDOOR", "枫木地板", "体育馆一层西侧", "与 1 号场并排的标准全场，适合队内训练与友谊赛，两块场地可合并承办赛事。", "空调,电子记分,更衣室,淋浴", 120, 160, 8, 22, "#f59e0b"),
                court("3号 · 训练馆", "INDOOR", "PVC 运动地胶", "体育馆二层", "半场训练专用馆，配备自动回球投篮机与战术白板，适合小班训练与个人加练。", "空调,投篮机,战术板", 80, 110, 8, 22, "#a855f7"),
                court("4号 · 室外灯光场", "OUTDOOR", "硅 PU", "东区露天球场", "硅 PU 弹性面层，夜间 8 杆 LED 高杆灯照明，周末夜场人气最高。", "夜间灯光,饮水机,储物柜", 50, 70, 7, 23, "#22c55e"),
                court("5号 · 室外街球场", "OUTDOOR", "丙烯酸", "东区露天球场", "街球风格涂装半场，3x3 篮球标准场地，场边自带音响区。", "夜间灯光,音响", 40, 60, 7, 23, "#3b82f6"),
                court("6号 · 湖畔标准场", "OUTDOOR", "硅 PU", "南区运动公园", "临湖的标准全场，视野开阔，紧邻停车场，适合周末约球。", "夜间灯光,停车场", 50, 70, 7, 22, "#14b8a6")
        );
        Court maintain = court("7号 · 风雨球场", "OUTDOOR", "硅 PU", "南区运动公园", "带钢结构顶棚的风雨球场，雨天照常开放。目前顶棚翻新施工中。", "顶棚,夜间灯光", 60, 80, 8, 22, "#64748b");
        maintain.setStatus("MAINTAIN");
        courtMapper.updateById(maintain);

        notice("冬季开放时间调整通知", "自 12 月 1 日起，室外场地开放时间调整为 7:00-22:00，室内场馆保持 8:00-22:00 不变。夜场气温较低，请注意热身与保暖。", 1);
        notice("预约规则与信用分说明", "1. 可预约今天起 " + props.getBooking().getMaxDaysAhead() + " 天内的场地，单次最多 " + props.getBooking().getMaxHours() + " 小时；\n"
                + "2. 开场前 " + props.getBooking().getFreeCancelHours() + " 小时以上取消全额退款，之后取消退 " + props.getBooking().getLateCancelRefundPercent() + "% 并扣 " + props.getCredit().getLateCancelPenalty() + " 分信用分；\n"
                + "3. 开场前 " + props.getBooking().getCheckinEarlyMinutes() + " 分钟开放签到，可扫场地签到屏二维码自助签到，或在前台出示预约二维码；按时签到 +" + props.getCredit().getCheckinReward() + " 分；\n"
                + "4. 开场 " + props.getBooking().getNoshowAfterMinutes() + " 分钟后仍未签到记为爽约，扣 " + props.getCredit().getNoshowPenalty() + " 分；\n"
                + "5. 信用分低于 " + props.getBooking().getMinCredit() + " 分将暂停预约资格。", 1);
        notice("7 号风雨球场顶棚翻新", "7 号风雨球场顶棚翻新施工中，预计 12 月中旬完工，期间暂停预约，给您带来不便敬请谅解。", 0);
        notice("周末 3x3 斗牛赛报名开启", "本周六 14:00 在 5 号街球场举办 3x3 斗牛赛，冠军队伍每人赠送 200 元场地金，欢迎组队报名！", 0);

        seedBookings(users, courts);
        seedDemoUser(users.get(0), courts);
        flush();
        log.info("演示数据生成完成：管理员 admin / admin123，普通用户 demo / 123456");
    }

    // ================================================================ 历史与未来预约

    private void seedBookings(List<User> users, List<Court> courts) {
        LocalDate today = LocalDate.now();
        LocalDateTime now = LocalDateTime.now();
        // demo 用户的数据单独生成，这里只用其他人
        List<User> crowd = users.subList(1, users.size());
        // 少数“老爽约”用户让信用分分布更有层次：一位低于预约门槛，两位处于一般
        Map<String, Double> flaky = Map.of("zheng_f", 0.14, "qian_d", 0.1, "night_b", 0.09);

        for (int d = -45; d <= props.getBooking().getMaxDaysAhead(); d++) {
            LocalDate date = today.plusDays(d);
            boolean weekend = date.getDayOfWeek().getValue() >= 6;
            for (Court c : courts) {
                Set<Integer> taken = new HashSet<>();
                for (int h = c.getOpenHour(); h < c.getCloseHour(); h++) {
                    // 热度：晚高峰与周末更高；越往未来越稀疏；更早的历史略淡
                    double p = h >= 18 ? 0.58 : (h >= 14 ? 0.32 : (h < 10 ? 0.1 : 0.2));
                    if (weekend) p += 0.22;
                    if ("INDOOR".equals(c.getCourtType())) p += 0.05;
                    if (d > 0) p *= Math.max(0.12, 0.75 - d * 0.1);
                    if (d < -30) p *= 0.75;
                    if (d == 0 && date.atTime(h, 0).isBefore(now)) p *= 0.9;
                    if (taken.contains(h) || rnd.nextDouble() > p) continue;

                    int len = 1 + (rnd.nextDouble() < 0.55 ? 1 : 0) + (rnd.nextDouble() < 0.15 ? 1 : 0);
                    int end = Math.min(c.getCloseHour(), h + len);
                    if (!rangeFree(taken, h, end)) continue;

                    // 找一个这段时间没有其他预约的人
                    User u = null;
                    for (int tries = 0; tries < 6 && u == null; tries++) {
                        User cand = crowd.get(rnd.nextInt(crowd.size()));
                        if (personFree(cand, date, h, end)) u = cand;
                    }
                    if (u == null) continue;

                    String status = pickStatus(date, h, end, now, flaky.getOrDefault(u.getUsername(), 0.04));
                    Booking b = book(u, c, date, h, end, status, now);
                    if (!BookingService.CANCELLED.equals(b.getStatus())) {
                        for (int x = h; x < end; x++) taken.add(x);
                    }
                    if (BookingService.COMPLETED.equals(status) && rnd.nextDouble() < 0.35) review(b, c);
                }
            }
        }
    }

    private String pickStatus(LocalDate date, int h, int end, LocalDateTime now, double noShow) {
        LocalDateTime startAt = date.atTime(h, 0);
        LocalDateTime endAt = date.atStartOfDay().plusHours(end);
        double r = rnd.nextDouble();
        if (endAt.isBefore(now) || !endAt.isAfter(now)) {
            return r < 0.08 ? BookingService.CANCELLED : (r < 0.08 + noShow ? BookingService.NO_SHOW : BookingService.COMPLETED);
        }
        if (!startAt.isAfter(now)) {
            // 进行中：开场半小时内未签到的仍是待签到，否则视为已签到
            boolean withinGrace = now.isBefore(startAt.plusMinutes(props.getBooking().getNoshowAfterMinutes()));
            return withinGrace && r < 0.3 ? BookingService.BOOKED : BookingService.CHECKED_IN;
        }
        return r < 0.06 ? BookingService.CANCELLED : BookingService.BOOKED;
    }

    /** demo 账号：保证各个状态都有，方便答辩演示 */
    private void seedDemoUser(User demo, List<Court> courts) {
        LocalDate today = LocalDate.now();
        LocalDateTime now = LocalDateTime.now();
        int[][] history = { // {距今天数, 场地下标, 开始, 结束}
                {-40, 0, 19, 21}, {-33, 3, 18, 20}, {-27, 1, 20, 22}, {-21, 0, 15, 17},
                {-16, 4, 19, 21}, {-12, 2, 10, 12}, {-8, 0, 19, 21}, {-5, 3, 20, 22}, {-2, 1, 18, 20}};
        for (int i = 0; i < history.length; i++) {
            int[] x = history[i];
            Court c = courts.get(x[1]);
            LocalDate date = today.plusDays(x[0]);
            int[] slot = findSlot(demo, c, date, x[2], x[3] - x[2]);
            if (slot == null) continue;
            String status = i == 3 ? BookingService.NO_SHOW : (i == 6 ? BookingService.CANCELLED : BookingService.COMPLETED);
            Booking b = book(demo, c, date, slot[0], slot[1], status, now);
            if (BookingService.COMPLETED.equals(status) && i % 2 == 0) review(b, c);
        }
        // 未来：明天晚上一场、后天下午一场、三天后周末风格一场
        int[][] future = {{1, 0, 19, 2}, {2, 3, 15, 2}, {4, 2, 10, 1}};
        for (int[] x : future) {
            Court c = courts.get(x[1]);
            LocalDate date = today.plusDays(x[0]);
            int[] slot = findSlot(demo, c, date, x[2], x[3]);
            if (slot != null) book(demo, c, date, slot[0], slot[1], BookingService.BOOKED, now);
        }
    }

    /** 在 preferStart 附近找一段场地和人都空闲的时段 */
    private int[] findSlot(User u, Court c, LocalDate date, int preferStart, int len) {
        List<Integer> candidates = new ArrayList<>();
        for (int delta = 0; delta <= 6; delta++) {
            candidates.add(preferStart + delta);
            if (delta > 0) candidates.add(preferStart - delta);
        }
        for (int s : candidates) {
            int e = s + len;
            if (s < c.getOpenHour() || e > c.getCloseHour()) continue;
            if (!personFree(u, date, s, e)) continue;
            if (courtFree(c, date, s, e)) return new int[]{s, e};
        }
        return null;
    }

    private boolean courtFree(Court c, LocalDate date, int s, int e) {
        return slotMapper.selectCount(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<BookingSlot>()
                .eq(BookingSlot::getCourtId, c.getId()).eq(BookingSlot::getBookDate, date)
                .ge(BookingSlot::getSlotHour, s).lt(BookingSlot::getSlotHour, e)) == 0;
    }

    private static boolean rangeFree(Set<Integer> taken, int s, int e) {
        for (int x = s; x < e; x++) if (taken.contains(x)) return false;
        return true;
    }

    private boolean personFree(User u, LocalDate date, int s, int e) {
        Set<String> busy = ledgers.get(u.getId()).busy;
        for (int x = s; x < e; x++) if (busy.contains(date + "-" + x)) return false;
        return true;
    }

    private Booking book(User u, Court c, LocalDate date, int h, int end, String status, LocalDateTime now) {
        Ledger lg = ledgers.get(u.getId());
        LocalDateTime startAt = date.atTime(h, 0);
        BigDecimal amount = BigDecimal.ZERO;
        for (int x = h; x < end; x++) amount = amount.add(BookingService.priceOf(c, date, x));

        LocalDateTime createdAt = startAt.minusHours(6 + rnd.nextInt(60));
        if (createdAt.isAfter(now)) createdAt = now.minusMinutes(5 + rnd.nextInt(120));

        Booking b = new Booking();
        b.setOrderNo(createdAt.format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + String.format("%04d", ++seq % 10000));
        b.setUserId(u.getId());
        b.setCourtId(c.getId());
        b.setBookDate(date);
        b.setStartHour(h);
        b.setEndHour(end);
        b.setAmount(amount);
        b.setStatus(status);
        b.setCheckinCode(String.format("BK%c%c%04d", (char) ('A' + seq % 23), (char) ('A' + (seq / 23) % 23), seq % 10000));
        b.setReviewed(0);
        b.setCreatedAt(createdAt);

        // 先充值保证余额够用，再支付
        topUpIfNeeded(lg, amount, createdAt.minusMinutes(1));
        walletLog(lg, amount.negate(), "PAY", "预约 " + c.getName() + " " + date + " " + h + ":00-" + end + ":00", createdAt);

        if (BookingService.CANCELLED.equals(status)) {
            boolean late = rnd.nextDouble() < 0.25;
            LocalDateTime cancelAt = late ? startAt.minusMinutes(20 + rnd.nextInt(90)) : startAt.minusHours(3 + rnd.nextInt(20));
            if (cancelAt.isBefore(createdAt)) cancelAt = createdAt.plusMinutes(10);
            if (cancelAt.isAfter(now)) cancelAt = now.minusMinutes(1);
            BigDecimal refund = late
                    ? amount.multiply(BigDecimal.valueOf(props.getBooking().getLateCancelRefundPercent())).divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP)
                    : amount;
            b.setRefundAmount(refund);
            b.setCancelAt(cancelAt);
            walletLog(lg, refund, "REFUND", "取消预约 " + b.getOrderNo() + (late ? "（临时取消）" : "（全额退款）"), cancelAt);
            if (late) creditLog(lg, -props.getCredit().getLateCancelPenalty(), "开场前 " + props.getBooking().getFreeCancelHours() + " 小时内取消（订单 " + b.getOrderNo() + "）", cancelAt);
        } else {
            for (int x = h; x < end; x++) lg.busy.add(date + "-" + x);
        }
        if (BookingService.COMPLETED.equals(status) || BookingService.CHECKED_IN.equals(status)) {
            LocalDateTime checkinAt = startAt.minusMinutes(rnd.nextInt(25));
            if (checkinAt.isAfter(now)) checkinAt = now.minusMinutes(1);
            b.setCheckinAt(checkinAt);
            creditLog(lg, props.getCredit().getCheckinReward(), "按时签到（订单 " + b.getOrderNo() + "）", checkinAt);
        }
        if (BookingService.NO_SHOW.equals(status)) {
            creditLog(lg, -props.getCredit().getNoshowPenalty(), "预约未到场（订单 " + b.getOrderNo() + "）",
                    startAt.plusMinutes(props.getBooking().getNoshowAfterMinutes() + 1));
        }
        bookingMapper.insert(b);

        if (!BookingService.CANCELLED.equals(status)) {
            for (int x = h; x < end; x++) {
                BookingSlot s = new BookingSlot();
                s.setBookingId(b.getId());
                s.setCourtId(c.getId());
                s.setBookDate(date);
                s.setSlotHour(x);
                slotMapper.insert(s);
            }
        }
        return b;
    }

    private void review(Booking b, Court c) {
        String[] good = {"地板很舒服，灯光也亮，下次还来！", "晚上人多但秩序不错，管理员很负责。", "篮筐弹性刚好，打得很爽。",
                "更衣室干净，热水也足。", "场地维护得很好，推荐给朋友了。", "和兄弟们打了一下午，酣畅淋漓！",
                "预约流程很顺畅，扫码签到秒过。", "价格公道，灯光均匀没有阴影。", "周末来打了场友谊赛，体验很棒。"};
        String[] meh = {"性价比高，就是周末不太好约。", "夜场灯光有点刺眼，其它都好。", "篮网有点旧了，希望能换一下。", "人有点多，需要等场边位置。"};
        int stars = rnd.nextDouble() < 0.6 ? 5 : (rnd.nextDouble() < 0.75 ? 4 : 3);
        Review rv = new Review();
        rv.setBookingId(b.getId());
        rv.setUserId(b.getUserId());
        rv.setCourtId(c.getId());
        rv.setRating(stars);
        rv.setContent(stars >= 5 ? good[rnd.nextInt(good.length)] : meh[rnd.nextInt(meh.length)]);
        rv.setCreatedAt(b.getBookDate().atStartOfDay().plusHours(b.getEndHour()).plusHours(1 + rnd.nextInt(10)));
        if (rv.getCreatedAt().isAfter(LocalDateTime.now())) rv.setCreatedAt(LocalDateTime.now().minusMinutes(3));
        reviewMapper.insert(rv);
        b.setReviewed(1);
        Booking upd = new Booking();
        upd.setId(b.getId());
        upd.setReviewed(1);
        bookingMapper.updateById(upd);
    }

    // ================================================================ 账本

    private void topUpIfNeeded(Ledger lg, BigDecimal need, LocalDateTime at) {
        if (lg.balance.compareTo(need) >= 0) return;
        int[] options = {200, 300, 500, 1000};
        BigDecimal amt = BigDecimal.valueOf(options[rnd.nextInt(options.length)]);
        while (lg.balance.add(amt).compareTo(need) < 0) amt = amt.add(BigDecimal.valueOf(200));
        walletLog(lg, amt, "RECHARGE", "在线充值（模拟支付）", at);
    }

    private void walletLog(Ledger lg, BigDecimal amount, String type, String remark, LocalDateTime at) {
        lg.balance = lg.balance.add(amount);
        WalletLog w = new WalletLog();
        w.setUserId(lg.user.getId());
        w.setAmount(amount);
        w.setBalanceAfter(lg.balance);
        w.setLogType(type);
        w.setRemark(remark);
        w.setCreatedAt(at);
        lg.wallet.add(w);
    }

    private void creditLog(Ledger lg, int delta, String reason, LocalDateTime at) {
        CreditLog cl = new CreditLog();
        cl.setUserId(lg.user.getId());
        cl.setDelta(delta);
        cl.setReason(reason);
        cl.setCreatedAt(at);
        lg.credits.add(cl);
    }

    /** 按时间顺序重放流水，得到与真实业务一致的余额与信用分（信用分封顶 100、保底 0） */
    private void flush() {
        for (Ledger lg : ledgers.values()) {
            lg.wallet.sort(Comparator.comparing(WalletLog::getCreatedAt));
            BigDecimal bal = BigDecimal.ZERO;
            for (WalletLog w : lg.wallet) {
                bal = bal.add(w.getAmount());
                w.setBalanceAfter(bal);
                walletLogMapper.insert(w);
            }
            // 每人留一点余额，便于演示下单
            if (bal.compareTo(BigDecimal.valueOf(300)) < 0) {
                WalletLog w = new WalletLog();
                w.setUserId(lg.user.getId());
                w.setAmount(BigDecimal.valueOf(500));
                bal = bal.add(w.getAmount());
                w.setBalanceAfter(bal);
                w.setLogType("RECHARGE");
                w.setRemark("在线充值（模拟支付）");
                w.setCreatedAt(LocalDateTime.now().minusHours(2 + rnd.nextInt(30)));
                walletLogMapper.insert(w);
            }

            lg.credits.sort(Comparator.comparing(CreditLog::getCreatedAt));
            int score = CreditService.MAX;
            for (CreditLog cl : lg.credits) {
                int after = Math.max(0, Math.min(CreditService.MAX, score + cl.getDelta()));
                int real = after - score;
                score = after;
                if (real == 0) continue; // 满分时签到不再加分，不记流水
                cl.setDelta(real);
                cl.setScoreAfter(after);
                creditLogMapper.insert(cl);
            }
            User upd = new User();
            upd.setId(lg.user.getId());
            upd.setBalance(bal);
            upd.setCreditScore(score);
            userMapper.updateById(upd);
        }
    }

    // ================================================================ 基础数据

    private User user(String username, String pwd, String nickname, String phone, String color, String role, int registeredDaysAgo) {
        User u = new User();
        u.setUsername(username);
        u.setPassword(pwd);
        u.setNickname(nickname);
        u.setPhone(phone);
        u.setAvatarColor(color);
        u.setRole(role);
        u.setCreditScore(CreditService.MAX);
        u.setBalance(BigDecimal.ZERO);
        u.setStatus(1);
        u.setCreatedAt(LocalDateTime.now().minusDays(registeredDaysAgo).minusHours(rnd.nextInt(12)));
        userMapper.insert(u);
        return u;
    }

    private Court court(String name, String type, String floor, String loc, String desc, String features,
                        int price, int peak, int open, int close, String color) {
        Court c = new Court();
        c.setName(name);
        c.setCourtType(type);
        c.setFloorType(floor);
        c.setLocation(loc);
        c.setDescription(desc);
        c.setFeatures(features);
        c.setPrice(BigDecimal.valueOf(price));
        c.setPeakPrice(BigDecimal.valueOf(peak));
        c.setOpenHour(open);
        c.setCloseHour(close);
        c.setCapacity("INDOOR".equals(type) && price >= 100 ? 20 : 10);
        c.setThemeColor(color);
        c.setStatus("OPEN");
        c.setCreatedAt(LocalDateTime.now().minusDays(120));
        courtMapper.insert(c);
        return c;
    }

    private void notice(String title, String content, int pinned) {
        Notice n = new Notice();
        n.setTitle(title);
        n.setContent(content);
        n.setPinned(pinned);
        n.setCreatedAt(LocalDateTime.now().minusDays(rnd.nextInt(10)).minusHours(rnd.nextInt(20)));
        noticeMapper.insert(n);
    }
}
