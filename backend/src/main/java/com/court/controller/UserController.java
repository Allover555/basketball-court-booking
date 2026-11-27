package com.court.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.court.common.PageResult;
import com.court.common.Result;
import com.court.service.MoneyCommandService;
import com.court.common.UserContext;
import com.court.dto.Dtos;
import com.court.entity.CreditLog;
import com.court.entity.User;
import com.court.entity.WalletLog;
import com.court.mapper.CreditLogMapper;
import com.court.mapper.UserMapper;
import com.court.mapper.WalletLogMapper;
import com.court.service.AuthService;
import com.court.service.CreditService;
import com.court.service.WalletService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {
    private final UserMapper userMapper;
    private final CreditLogMapper creditLogMapper;
    private final WalletLogMapper walletLogMapper;
    private final WalletService walletService;
    private final MoneyCommandService commands;
    private final AuthService authService;

    @GetMapping("/me")
    public Result<Map<String, Object>> me() {
        User u = userMapper.selectById(UserContext.userId());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("user", u);
        m.put("creditLevel", CreditService.level(u.getCreditScore()));
        return Result.ok(m);
    }

    @PutMapping("/profile")
    public Result<User> profile(@Valid @RequestBody Dtos.ProfileReq req) {
        User upd = new User();
        upd.setId(UserContext.userId());
        upd.setNickname(req.getNickname());
        upd.setPhone(req.getPhone());
        if (req.getAvatarColor() != null && req.getAvatarColor().matches("^#[0-9a-fA-F]{6}$")) {
            upd.setAvatarColor(req.getAvatarColor());
        }
        userMapper.updateById(upd);
        return Result.ok(userMapper.selectById(upd.getId()));
    }

    @PutMapping("/password")
    public Result<Void> password(@Valid @RequestBody Dtos.PasswordReq req) {
        authService.changePassword(UserContext.userId(), req);
        return Result.ok();
    }

    @PostMapping("/recharge")
    public Result<BigDecimal> recharge(@Valid @RequestBody Dtos.RechargeReq req, 
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @RequestHeader(value = "X-Request-Time", required = false) String time) {
        Long uid = UserContext.userId();
        return Result.ok(commands.execute(uid, key, time, "recharge", req.getAmount().stripTrailingZeros(), BigDecimal.class,
                () -> walletService.change(uid, req.getAmount(), "RECHARGE", "在线充值（模拟支付）")));
    }

    @GetMapping("/wallet-logs")
    public Result<PageResult<WalletLog>> walletLogs(@RequestParam(defaultValue = "1") int page,
                                                    @RequestParam(defaultValue = "10") int size) {
        return Result.ok(PageResult.of(walletLogMapper.selectPage(new Page<>(page, Math.min(size, 50)),
                new LambdaQueryWrapper<WalletLog>().eq(WalletLog::getUserId, UserContext.userId()).orderByDesc(WalletLog::getId))));
    }

    @GetMapping("/credit-logs")
    public Result<PageResult<CreditLog>> creditLogs(@RequestParam(defaultValue = "1") int page,
                                                    @RequestParam(defaultValue = "10") int size) {
        return Result.ok(PageResult.of(creditLogMapper.selectPage(new Page<>(page, Math.min(size, 50)),
                new LambdaQueryWrapper<CreditLog>().eq(CreditLog::getUserId, UserContext.userId()).orderByDesc(CreditLog::getId))));
    }
}
