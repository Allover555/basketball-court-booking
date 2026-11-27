package com.court.service;

import com.court.entity.CreditLog;
import com.court.entity.User;
import com.court.mapper.CreditLogMapper;
import com.court.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 信用分：范围 0-100，签到加分、爽约/临时取消扣分 */
@Service
@RequiredArgsConstructor
public class CreditService {
    public static final int MAX = 100;
    private final UserMapper userMapper;
    private final CreditLogMapper creditLogMapper;

    @Transactional
    public void change(Long userId, int delta, String reason) {
        User u = userMapper.lockById(userId);
        if (u == null) return;
        int after = Math.max(0, Math.min(MAX, u.getCreditScore() + delta));
        int real = after - u.getCreditScore();
        if (real == 0) return;
        User upd = new User();
        upd.setId(userId);
        upd.setCreditScore(after);
        userMapper.updateById(upd);
        CreditLog log = new CreditLog();
        log.setUserId(userId);
        log.setDelta(real);
        log.setScoreAfter(after);
        log.setReason(reason);
        creditLogMapper.insert(log);
    }

    public static String level(int score) {
        if (score >= 95) return "信用极好";
        if (score >= 80) return "信用良好";
        if (score >= 60) return "信用一般";
        return "限制预约";
    }
}
