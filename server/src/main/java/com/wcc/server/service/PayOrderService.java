package com.wcc.server.service;

import com.wcc.pojo.dto.CreateOrderDTO;
import com.wcc.pojo.vo.OrderVO;
import com.wcc.pojo.vo.PageResult;
import com.wcc.pojo.vo.PrivilegeVO;
import com.wcc.pojo.vo.ProductVO;

import java.util.List;

public interface PayOrderService {

    /**
     * 套餐列表（按角色筛选，仅上架）
     */
    List<ProductVO> listProducts(Integer targetRole);

    /**
     * 下单（生成订单，状态未支付）
     */
    OrderVO createOrder(Long userId, CreateOrderDTO dto);

    /**
     * 模拟支付（幂等：条件更新未支付→已支付，成功后激活权益）
     */
    OrderVO mockPay(Long userId, String orderNo);

    /**
     * 我的订单（分页）
     */
    PageResult<OrderVO> listMyOrders(Long userId, int page, int size);

    /**
     * 我的会员权益
     */
    PrivilegeVO getMyPrivilege(Long userId);

    /**
     * 扣减 AI 额度（原子条件更新，余额不足时抛 4001）
     */
    void consumeAiCredit(Long userId);
}
