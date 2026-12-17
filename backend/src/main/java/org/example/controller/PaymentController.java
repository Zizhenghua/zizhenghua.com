package org.example.controller;

import io.swagger.v3.oas.annotations.Hidden;   // 🆕
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.example.model.User;
import org.example.util.CurrentUserUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@Hidden   // 🆕
@Tag(name = "支付（预留）", description = "⚠️ 仅非生产环境可用，支付功能待实现")
@RestController
@RequestMapping("/api/payment")
@Profile("!prod")
public class PaymentController {

    private static final Logger log = LoggerFactory.getLogger(PaymentController.class);

    @Autowired
    private CurrentUserUtil currentUserUtil;

    @Operation(
            summary = "创建支付订单（预留）",
            description = "⚠️ 未实现，返回 501 Not Implemented"
    )
    @PostMapping("/create-order")
    public ResponseEntity<Map<String, Object>> createOrder(
            @RequestBody(required = false) Map<String, Object> request) {

        User user = currentUserUtil.getCurrentUser();
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(fail("请先登录"));
        }

        log.info("[Payment] 收到创建订单请求，userId={}，request={}", user.getId(), request);

        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED)
                .body(fail("支付功能尚未实现"));
    }

    @Operation(
            summary = "支付回调（预留）",
            description = "⚠️ 未实现，返回 501。真实实现时必须验签 + 幂等。"
    )
    @PostMapping("/callback")
    public ResponseEntity<Map<String, Object>> paymentCallback(
            @RequestBody(required = false) Map<String, Object> request) {

        log.warn("[Payment] 收到支付回调，但支付功能未实现，已忽略");

        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED)
                .body(fail("支付回调功能尚未实现"));
    }

    @Operation(
            summary = "查询订单状态（预留）",
            description = "⚠️ 未实现，返回 501"
    )
    @GetMapping("/order-status/{orderId}")
    public ResponseEntity<Map<String, Object>> getOrderStatus(
            @PathVariable String orderId) {

        User user = currentUserUtil.getCurrentUser();
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(fail("请先登录"));
        }

        log.info("[Payment] 查询订单状态，userId={}，orderId={}", user.getId(), orderId);

        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED)
                .body(fail("订单查询功能尚未实现"));
    }

    private Map<String, Object> fail(String message) {
        Map<String, Object> r = new HashMap<>();
        r.put("success", false);
        r.put("message", message);
        r.put("data", null);
        return r;
    }
}