package com.court.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 业务规则全部可在 application.yml 的 app.* 下调整 */
@Data
@Component
@ConfigurationProperties(prefix = "app")
public class AppProperties {
    private Jwt jwt = new Jwt();
    private Booking booking = new Booking();
    private Credit credit = new Credit();

    @Data
    public static class Jwt {
        private String secret;
        private int expireHours = 72;
    }

    @Data
    public static class Booking {
        /** 最多提前几天预约 */
        private int maxDaysAhead = 7;
        /** 单次最多预约小时数 */
        private int maxHours = 4;
        /** 信用分低于该值禁止预约 */
        private int minCredit = 60;
        /** 开场前多少小时以上取消可全额退款 */
        private int freeCancelHours = 2;
        /** 临时取消退款比例（百分比） */
        private int lateCancelRefundPercent = 50;
        /** 开场前多少分钟开放签到 */
        private int checkinEarlyMinutes = 60;
        /** 开场后多少分钟仍未签到记为爽约 */
        private int noshowAfterMinutes = 30;
        /** 场地签到二维码刷新周期（秒） */
        private int qrPeriodSeconds = 30;
    }

    @Data
    public static class Credit {
        private int checkinReward = 2;
        private int noshowPenalty = 10;
        private int lateCancelPenalty = 5;
    }
}
