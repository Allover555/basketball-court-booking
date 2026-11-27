package com.court.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.court.common.BizException;
import com.court.entity.User;
import com.court.entity.WalletLog;
import com.court.mapper.UserMapper;
import com.court.mapper.WalletLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/** 模拟钱包：充值 / 支付 / 退款，所有变动记流水 */
@Service
@RequiredArgsConstructor
public class WalletService {
    private final UserMapper userMapper;
    private final WalletLogMapper walletLogMapper;

    @Transactional
    public BigDecimal change(Long userId, BigDecimal amount, String type, String remark) {
        LambdaUpdateWrapper<User> w = new LambdaUpdateWrapper<User>()
                .eq(User::getId, userId)
                .setSql("balance = balance + {0}", amount);
        if (amount.signum() < 0) {
            // 条件扣款，避免并发下余额变负
            w.ge(User::getBalance, amount.negate());
        }
        if (userMapper.update(null, w) == 0) {
            throw new BizException("余额不足，请先充值");
        }
        BigDecimal after = userMapper.selectById(userId).getBalance();
        WalletLog log = new WalletLog();
        log.setUserId(userId);
        log.setAmount(amount);
        log.setBalanceAfter(after);
        log.setLogType(type);
        log.setRemark(remark);
        walletLogMapper.insert(log);
        return after;
    }
}
