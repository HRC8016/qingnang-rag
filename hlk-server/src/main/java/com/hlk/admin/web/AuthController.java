package com.hlk.admin.web;

import com.hlk.admin.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 后台登录接口。
 * POST /api/auth/login   {username,password}
 * POST /api/auth/password {oldPassword,newPassword}
 * GET  /api/auth/me      校验当前令牌
 * POST /api/auth/logout  注销当前令牌
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@RequestBody(required = false) Map<String, String> body) {
        try {
            String username = body == null ? "" : body.get("username");
            String password = body == null ? "" : body.get("password");
            return ResponseEntity.ok(auth.login(username, password));
        } catch (IllegalArgumentException e) {
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("message", e.getMessage());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(error);
        }
    }

    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me(HttpServletRequest request) {
        String token = request.getHeader("X-Admin-Token");
        Map<String, Object> user = auth.me(token);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "登录已失效，请重新登录"));
        }
        return ResponseEntity.ok(user);
    }

    @PostMapping("/password")
    public ResponseEntity<Map<String, Object>> changePassword(@RequestBody(required = false) Map<String, String> body,
                                                               HttpServletRequest request) {
        try {
            String oldPassword = body == null ? "" : body.get("oldPassword");
            String newPassword = body == null ? "" : body.get("newPassword");
            return ResponseEntity.ok(auth.changePassword(
                    request.getHeader("X-Admin-Token"), oldPassword, newPassword));
        } catch (IllegalArgumentException e) {
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("message", e.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
        }
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(HttpServletRequest request) {
        auth.logout(request.getHeader("X-Admin-Token"));
        return Map.of("success", true);
    }
}
