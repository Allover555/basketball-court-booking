package com.court.service;

import com.court.config.AppProperties;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 场地动态签到码（类似 TOTP）。
 * 场地签到屏每 period 秒刷新一次二维码，内容为 CK|场地ID|令牌，
 * 令牌 = HMAC-SHA256(密钥, 场地ID + 时间窗口)。截图转发出去很快就会失效，防止远程代签。
 */
@Service
public class CheckinTokenService {
    public static final String PREFIX = "CK";
    private final byte[] key;
    private final int period;

    public CheckinTokenService(AppProperties props) {
        this.key = props.getJwt().getSecret().getBytes(StandardCharsets.UTF_8);
        this.period = Math.max(10, props.getBooking().getQrPeriodSeconds());
    }

    public Map<String, Object> current(Long courtId) {
        long epoch = Instant.now().getEpochSecond();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("content", PREFIX + "|" + courtId + "|" + token(courtId, epoch / period));
        m.put("period", period);
        m.put("expiresIn", period - epoch % period);
        return m;
    }

    /** 允许当前窗口和上一个窗口，容忍扫码时恰好跨过刷新点 */
    public boolean verify(Long courtId, String token) {
        if (token == null || token.isBlank()) return false;
        long window = Instant.now().getEpochSecond() / period;
        byte[] given = token.trim().toUpperCase().getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(given, token(courtId, window).getBytes(StandardCharsets.UTF_8))
                || MessageDigest.isEqual(given, token(courtId, window - 1).getBytes(StandardCharsets.UTF_8));
    }

    private String token(Long courtId, long window) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            byte[] h = mac.doFinal(("checkin:" + courtId + ":" + window).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().withUpperCase().formatHex(h, 0, 3);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
