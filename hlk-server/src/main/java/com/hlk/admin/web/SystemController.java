package com.hlk.admin.web;

import com.hlk.admin.repo.SystemRepository;
import com.hlk.admin.service.PasswordUtil;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 系统管理接口
 *  GET  /api/kb/system/overview   汇总
 *  GET  /api/kb/system/users      账号列表
 *  POST /api/kb/system/users      新增账号
 *  PUT  /api/kb/system/users/{id} 修改账号
 *  DEL  /api/kb/system/users/{id} 删除账号
 *  GET  /api/kb/system/settings   系统参数
 *  PUT  /api/kb/system/settings   保存参数
 *  GET  /api/kb/system/logs       同步日志
 */
@RestController
@RequestMapping("/api/kb/system")
public class SystemController {

    /** 新建账号的初始密码，与现有演示账号保持一致。 */
    private static final String DEFAULT_PASSWORD = "123456";

    private final SystemRepository repo;

    public SystemController(SystemRepository repo) {
        this.repo = repo;
    }

    @GetMapping("/overview")
    public Map<String, Object> overview() {
        return repo.overview();
    }

    @GetMapping("/users")
    public List<Map<String, Object>> users() {
        return repo.users();
    }

    @PostMapping("/users")
    public Map<String, Object> createUser(@RequestBody Map<String, Object> body) {
        String username = str(body.get("username"));
        String realName = str(body.get("realName"));
        String role = str(body.get("role"));
        String status = body.get("status") == null ? "启用" : str(body.get("status"));

        if (username == null || !username.matches("[A-Za-z0-9_]{3,20}")) {
            throw new IllegalArgumentException("账号需为 3-20 位字母、数字或下划线");
        }
        if (realName == null || realName.isEmpty()) {
            throw new IllegalArgumentException("姓名不能为空");
        }
        if (repo.usernameExists(username)) {
            throw new IllegalArgumentException("账号「" + username + "」已存在");
        }
        repo.insertUser(username, realName, role == null ? "只读用户" : role, status,
                PasswordUtil.hash(DEFAULT_PASSWORD));

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        return res;
    }

    @PutMapping("/users/{id}")
    public Map<String, Object> updateUser(@PathVariable int id, @RequestBody Map<String, Object> body) {
        if (repo.findUser(id) == null) {
            throw new IllegalArgumentException("账号不存在");
        }
        String realName = str(body.get("realName"));
        String role = str(body.get("role"));
        String status = str(body.get("status"));
        repo.updateUser(id,
                realName == null ? "未命名" : realName,
                role == null ? "只读用户" : role,
                status == null ? "启用" : status);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        return res;
    }

    @DeleteMapping("/users/{id}")
    public Map<String, Object> deleteUser(@PathVariable int id) {
        Map<String, Object> user = repo.findUser(id);
        if (user == null) {
            throw new IllegalArgumentException("账号不存在");
        }
        if ("admin".equals(user.get("username"))) {
            throw new IllegalArgumentException("超级管理员账号不可删除");
        }
        repo.deleteUser(id);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        return res;
    }

    @GetMapping("/settings")
    public List<Map<String, Object>> settings() {
        return repo.settings();
    }

    @PutMapping("/settings")
    public Map<String, Object> saveSettings(@RequestBody Map<String, Object> body) {
        for (Map.Entry<String, Object> e : body.entrySet()) {
            String v = e.getValue() == null ? "" : String.valueOf(e.getValue()).trim();
            if (v.isEmpty()) {
                throw new IllegalArgumentException("参数「" + e.getKey() + "」不能为空");
            }
            repo.updateSetting(e.getKey(), v);
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("updated", body.size());
        return res;
    }

    @GetMapping("/logs")
    public List<Map<String, Object>> logs(@RequestParam(defaultValue = "20") int limit) {
        return repo.logs(limit);
    }

    private String str(Object o) {
        return o == null ? null : String.valueOf(o).trim();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> badRequest(IllegalArgumentException e) {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("message", e.getMessage());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(res);
    }
}
