package com.court.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.court.common.BizException;
import com.court.config.JwtUtil;
import com.court.dto.Dtos;
import com.court.entity.User;
import com.court.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuthService {
    private static final String[] COLORS = {"#ff6b1a", "#3b82f6", "#22c55e", "#a855f7", "#eab308", "#ec4899", "#14b8a6"};

    private final UserMapper userMapper;
    private final BCryptPasswordEncoder encoder;
    private final JwtUtil jwtUtil;

    public Map<String, Object> login(Dtos.LoginReq req) {
        User u = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getUsername, req.getUsername()));
        if (u == null || !encoder.matches(req.getPassword(), u.getPassword())) {
            throw new BizException("用户名或密码错误");
        }
        if (u.getStatus() != 1) throw new BizException("账号已被禁用，请联系管理员");
        return tokenOf(u);
    }

    public Map<String, Object> register(Dtos.RegisterReq req) {
        boolean exists = userMapper.exists(new LambdaQueryWrapper<User>().eq(User::getUsername, req.getUsername()));
        if (exists) throw new BizException("用户名已被占用");
        User u = new User();
        u.setUsername(req.getUsername());
        u.setPassword(encoder.encode(req.getPassword()));
        u.setNickname(req.getNickname());
        u.setPhone(req.getPhone());
        u.setAvatarColor(COLORS[(int) (Math.random() * COLORS.length)]);
        u.setRole("USER");
        u.setCreditScore(100);
        u.setBalance(BigDecimal.ZERO);
        u.setStatus(1);
        userMapper.insert(u);
        return tokenOf(userMapper.selectById(u.getId()));
    }

    public void changePassword(Long userId, Dtos.PasswordReq req) {
        User u = userMapper.selectById(userId);
        if (!encoder.matches(req.getOldPassword(), u.getPassword())) throw new BizException("原密码错误");
        User upd = new User();
        upd.setId(userId);
        upd.setPassword(encoder.encode(req.getNewPassword()));
        userMapper.updateById(upd);
    }

    private Map<String, Object> tokenOf(User u) {
        Map<String, Object> m = new HashMap<>();
        m.put("token", jwtUtil.create(u.getId(), u.getRole()));
        m.put("user", u);
        return m;
    }
}
