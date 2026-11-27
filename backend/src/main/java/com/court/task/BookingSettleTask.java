package com.court.task;

import com.court.service.BookingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 每分钟流转一次预约状态：超时未签到记爽约并扣信用分，签到后场次结束记完成 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BookingSettleTask {
    private final BookingService bookingService;

    @Scheduled(fixedDelay = 60_000, initialDelay = 10_000)
    public void run() {
        int n = bookingService.settle();
        if (n > 0) log.info("预约状态流转 {} 条", n);
    }
}
