package com.court.controller;

import com.court.common.Result;
import com.court.dto.Dtos;
import com.court.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;

    @PostMapping("/login")
    public Result<Map<String, Object>> login(@Valid @RequestBody Dtos.LoginReq req) {
        return Result.ok(authService.login(req));
    }

    @PostMapping("/register")
    public Result<Map<String, Object>> register(@Valid @RequestBody Dtos.RegisterReq req) {
        return Result.ok(authService.register(req));
    }
}
