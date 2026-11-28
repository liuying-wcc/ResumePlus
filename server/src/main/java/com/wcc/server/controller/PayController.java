package com.wcc.server.controller;

import com.wcc.common.context.UserContext;
import com.wcc.common.result.Result;
import com.wcc.pojo.dto.CreateOrderDTO;
import com.wcc.pojo.vo.OrderVO;
import com.wcc.pojo.vo.PageResult;
import com.wcc.pojo.vo.PrivilegeVO;
import com.wcc.pojo.vo.ProductVO;
import com.wcc.server.annotation.AuditLog;
import com.wcc.server.service.PayOrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 会员支付接口（需登录）
 */
@RestController
@RequestMapping("/pay")
@RequiredArgsConstructor
@Slf4j
public class PayController {

    private final PayOrderService payOrderService;

    /**
     * 套餐列表（可按角色筛选）
     */
    @GetMapping("/products")
    public Result<List<ProductVO>> products(@RequestParam(required = false) Integer targetRole) {
        return Result.ok(payOrderService.listProducts(targetRole));
    }

    /**
     * 下单（   ）
     */
    @PostMapping("/order")
    public Result<OrderVO> createOrder(@RequestBody CreateOrderDTO dto) {
        return Result.ok(payOrderService.createOrder(UserContext.getUserId(), dto));
    }

    /**
     * 模拟支付（幂等：成功后激活权益）
     */
    @PostMapping("/order/{orderNo}/pay")
    @AuditLog("支付订单")
    public Result<OrderVO> mockPay(@PathVariable String orderNo) {
        return Result.ok(payOrderService.mockPay(UserContext.getUserId(), orderNo));
    }

    /**
     * 我的订单（分页）
     */
    @GetMapping("/order/my")
    public Result<PageResult<OrderVO>> myOrders(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return Result.ok(payOrderService.listMyOrders(UserContext.getUserId(), page, size));
    }

    /**
     * 我的会员权益
     */
    @GetMapping("/privilege/my")
    public Result<PrivilegeVO> myPrivilege() {
        return Result.ok(payOrderService.getMyPrivilege(UserContext.getUserId()));
    }
}
