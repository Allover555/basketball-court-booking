package com.court.service;

import com.court.common.BizException;
import com.court.mapper.UserMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
public class MoneyCommandService {
    private final UserMapper users;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    private record Receipt(String fingerprint, String result) {}

    // The account lock also serializes the first delivery when no receipt exists yet.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public <T> T execute(long actor, String key, String timestamp, String action,
                         Object input, Class<T> type, Supplier<T> mutation) {
        validateHeaders(key, timestamp);
        if (users.lockById(actor) == null) throw new BizException(401, "请重新登录");
        try {
            String fingerprint = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest((action + "\n" + json.writeValueAsString(input)).getBytes(StandardCharsets.UTF_8)));
            List<Receipt> existing = jdbc.query("SELECT fingerprint, response_json FROM money_receipt WHERE actor_id=? AND request_id=?",
                    (rs, n) -> new Receipt(rs.getString(1), rs.getString(2)), actor, key);
            if (!existing.isEmpty()) {
                Receipt prior = existing.get(0);
                if (!prior.fingerprint().equals(fingerprint)) throw new BizException(409, "同一请求编号不能用于不同操作");
                return json.readValue(prior.result(), type);
            }
            T result = mutation.get();
            jdbc.update("INSERT INTO money_receipt(actor_id,request_id,fingerprint,response_json) VALUES(?,?,?,?)",
                    actor, key, fingerprint, json.writeValueAsString(result));
            return result;
        } catch (JsonProcessingException | NoSuchAlgorithmException e) {
            throw new IllegalStateException("Could not persist command receipt", e);
        }
    }

    private static void validateHeaders(String key, String timestamp) {
        try {
            if (key == null || !UUID.fromString(key).toString().equals(key)) throw new IllegalArgumentException();
            long time = Long.parseLong(timestamp);
            long now = Instant.now().getEpochSecond();
            if (time < now - 60 || time > now + 60) throw new BizException("请求已过期，请校准设备时间后重试");
        } catch (IllegalArgumentException e) {
            throw new BizException("缺少或无效的请求编号、时间戳");
        }
    }
}
