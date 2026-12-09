package com.wcc.server.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.config.PrivilegeConfig;
import com.wcc.pojo.dto.CreateOrderDTO;
import com.wcc.pojo.entity.PayOrder;
import com.wcc.pojo.entity.RecruiterVipPrivilege;
import com.wcc.pojo.entity.SysProduct;
import com.wcc.pojo.entity.SysUser;
import com.wcc.pojo.entity.VipPrivilege;
import com.wcc.pojo.enums.OrderStatusEnum;
import com.wcc.pojo.enums.PackageTypeEnum;
import com.wcc.pojo.enums.PayTypeEnum;
import com.wcc.pojo.enums.VipPrivilegeEnum;
import com.wcc.pojo.vo.OrderVO;
import com.wcc.pojo.vo.PageResult;
import com.wcc.pojo.vo.PrivilegeVO;
import com.wcc.pojo.vo.ProductVO;
import com.wcc.server.repository.PayOrderRepository;
import com.wcc.server.repository.RecruiterVipPrivilegeRepository;
import com.wcc.server.repository.SysProductRepository;
import com.wcc.server.repository.SysUserRepository;
import com.wcc.server.repository.VipPrivilegeRepository;
import com.wcc.server.service.PayOrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PayOrderServiceImpl implements PayOrderService {

    private final SysProductRepository sysProductRepository;
    private final PayOrderRepository payOrderRepository;
    private final VipPrivilegeRepository vipPrivilegeRepository;
    private final RecruiterVipPrivilegeRepository recruiterVipPrivilegeRepository;
    private final SysUserRepository sysUserRepository;

    @Override
    public List<ProductVO> listProducts(Integer targetRole) {
        return sysProductRepository.lambdaQuery()
                .eq(SysProduct::getStatus, (byte) 1)
                .eq(targetRole != null, SysProduct::getTargetRole,
                        targetRole == null ? null : targetRole.byteValue())
                .orderByAsc(SysProduct::getId)
                .list()
                .stream()
                .map(this::toProductVO)
                .toList();
    }

    @Override
    @Transactional
    public OrderVO createOrder(Long userId, CreateOrderDTO dto) {
        if (dto.getProductId() == null || dto.getPayType() == null) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "参数不完整");
        }
        SysProduct product = sysProductRepository.getById(dto.getProductId());
        if (product == null || product.getStatus() != 1) {
            throw new BaseException(ErrorCode.NOT_FOUND, "套餐不存在或已下架");
        }

        PayTypeEnum payType = resolvePayType(dto.getPayType());
        LocalDateTime now = LocalDateTime.now();
        PayOrder order = PayOrder.builder()
                .userId(userId)
                .targetType(product.getTargetRole().getCode().byteValue())
                .orderNo(generateOrderNo())
                .productId(product.getId())
                .amount(product.getActualPrice())
                .payType(payType)
                .status(OrderStatusEnum.UNPAID)
                .createTime(now)
                .updateTime(now)
                .createUser(userId)
                .updateUser(userId)
                .isDeleted((byte) 0)
                .build();
        payOrderRepository.save(order);
        return toOrderVO(order, product.getName());
    }

    @Override
    @Transactional
    public OrderVO mockPay(Long userId, String orderNo) {
        // 幂等：条件更新 未支付→已支付，0 行受影响说明已支付或不存在
        boolean ok = payOrderRepository.lambdaUpdate()
                .eq(PayOrder::getOrderNo, orderNo)
                .eq(PayOrder::getUserId, userId)
                .eq(PayOrder::getStatus, OrderStatusEnum.UNPAID)
                .set(PayOrder::getStatus, OrderStatusEnum.PAID)
                .set(PayOrder::getPayTime, LocalDateTime.now())
                .update();
        if (!ok) {
            PayOrder existing = payOrderRepository.lambdaQuery()
                    .eq(PayOrder::getOrderNo, orderNo)
                    .eq(PayOrder::getUserId, userId)
                    .one();
            if (existing == null) {
                throw new BaseException(ErrorCode.NOT_FOUND, "订单不存在");
            }
            throw new BaseException(ErrorCode.ALREADY_PAID, "订单已支付，请勿重复支付");
        }

        // 支付成功 → 激活权益
        PayOrder order = payOrderRepository.lambdaQuery()
                .eq(PayOrder::getOrderNo, orderNo)
                .one();
        SysProduct product = sysProductRepository.getById(order.getProductId());
        activatePrivilege(userId, product);

        log.info("模拟支付成功: userId={}, orderNo={}", userId, orderNo);
        return toOrderVO(order, product.getName());
    }

    @Override
    public PageResult<OrderVO> listMyOrders(Long userId, int page, int size) {
        IPage<PayOrder> orderPage = payOrderRepository.lambdaQuery()
                .eq(PayOrder::getUserId, userId)
                .orderByDesc(PayOrder::getCreateTime)
                .page(new Page<>(page, size));

        List<Long> productIds = orderPage.getRecords().stream()
                .map(PayOrder::getProductId)
                .distinct()
                .toList();
        Map<Long, String> nameMap = productIds.isEmpty() ? Map.of()
                : sysProductRepository.listByIds(productIds).stream()
                        .collect(Collectors.toMap(SysProduct::getId, SysProduct::getName));

        List<OrderVO> voList = orderPage.getRecords().stream()
                .map(o -> toOrderVO(o, nameMap.get(o.getProductId())))
                .toList();
        return PageResult.of(orderPage, voList);
    }

    @Override
    public PrivilegeVO getMyPrivilege(Long userId) {
        SysUser user = sysUserRepository.getById(userId);
        if (user == null) {
            throw new BaseException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        Integer type = user.getUserType().getCode();
        if (type == 1) {
            VipPrivilege v = vipPrivilegeRepository.lambdaQuery()
                    .eq(VipPrivilege::getUserId, userId)
                    .one();
            if (v == null || v.getExpireTime() == null || v.getExpireTime().isBefore(LocalDateTime.now())) {
                return PrivilegeVO.builder().isVip(false).build();
            }
            return PrivilegeVO.builder()
                    .isVip(true)
                    .level(v.getLevel().getCode())
                    .aiCredits(v.getAiCredits())
                    .templateAccess(v.getTemplateAccess())
                    .exportWord(v.getExportWord() == 1)
                    .isTopResume(v.getIsTopResume() == 1)
                    .viewCompetitor(v.getViewCompetitor() == 1)
                    .expireTime(v.getExpireTime())
                    .build();
        } else if (type == 2) {
            RecruiterVipPrivilege r = recruiterVipPrivilegeRepository.lambdaQuery()
                    .eq(RecruiterVipPrivilege::getUserId, userId)
                    .one();
            if (r == null || r.getExpireTime() == null || r.getExpireTime().isBefore(LocalDateTime.now())) {
                return PrivilegeVO.builder().isVip(false).build();
            }
            return PrivilegeVO.builder()
                    .isVip(true)
                    .packageType(r.getPackageType().getCode())
                    .maxJobCount(r.getMaxJobCount())
                    .dailyResumeLimit(r.getDailyResumeLimit())
                    .canViewPhone(r.getCanViewPhone() == 1)
                    .expireTime(r.getExpireTime())
                    .build();
        }
        return PrivilegeVO.builder().isVip(false).build();
    }

    @Override
    @Transactional
    public void consumeAiCredit(Long userId) {
        // 原子条件更新：仅当 ai_credits > 0 时 -1
        boolean ok = vipPrivilegeRepository.lambdaUpdate()
                .eq(VipPrivilege::getUserId, userId)
                .gt(VipPrivilege::getAiCredits, 0)
                .setSql("ai_credits = ai_credits - 1")
                .update();
        if (!ok) {
            throw new BaseException(ErrorCode.AI_CREDITS_EXHAUSTED, "AI 额度已用完，请升级会员");
        }
    }

    // ==================== 内部方法 ====================

    /** 按套餐激活对应角色权益（求职者 vip_privilege / 招聘者 recruiter_vip_privilege） */
    private void activatePrivilege(Long userId, SysProduct product) {
        PrivilegeConfig cfg = product.getPrivilegeJson();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expire = now.plusDays(product.getDurationDays());

        if (product.getTargetRole().getCode() == 1) {
            VipPrivilege v = vipPrivilegeRepository.lambdaQuery()
                    .eq(VipPrivilege::getUserId, userId)
                    .one();
            if (v == null) {
                vipPrivilegeRepository.save(VipPrivilege.builder()
                        .userId(userId)
                        .level(product.getDurationDays() >= 90 ? VipPrivilegeEnum.SUPERVIP : VipPrivilegeEnum.VIP)
                        .aiCredits(cfg == null || cfg.getAiCredits() == null ? 0 : cfg.getAiCredits())
                        .templateAccess(cfg == null ? "base" : cfg.getTemplateAccess())
                        .exportWord(bool(cfg == null ? null : cfg.getExportWord()))
                        .isTopResume(bool(cfg == null ? null : cfg.getIsTopResume()))
                        .viewCompetitor(bool(cfg == null ? null : cfg.getViewCompetitor()))
                        .expireTime(expire)
                        .isDeleted((byte) 0)
                        .build());
            } else {
                // 续费：过期时间顺延 + 额度累加
                LocalDateTime base = v.getExpireTime() == null || v.getExpireTime().isBefore(now) ? now : v.getExpireTime();
                v.setExpireTime(base.plusDays(product.getDurationDays()));
                v.setAiCredits(v.getAiCredits() + (cfg == null || cfg.getAiCredits() == null ? 0 : cfg.getAiCredits()));
                if (product.getDurationDays() >= 90) {
                    v.setLevel(VipPrivilegeEnum.SUPERVIP);
                }
                vipPrivilegeRepository.updateById(v);
            }
        } else {
            RecruiterVipPrivilege r = recruiterVipPrivilegeRepository.lambdaQuery()
                    .eq(RecruiterVipPrivilege::getUserId, userId)
                    .one();
            PackageTypeEnum pkg = product.getName().contains("专业") ? PackageTypeEnum.PROFESSIONAL : PackageTypeEnum.BASIC;
            if (r == null) {
                recruiterVipPrivilegeRepository.save(RecruiterVipPrivilege.builder()
                        .userId(userId)
                        .packageType(pkg)
                        .maxJobCount(cfg == null || cfg.getMaxJobCount() == null ? 10 : cfg.getMaxJobCount())
                        .dailyResumeLimit(cfg == null || cfg.getDailyResumeLimit() == null ? 100 : cfg.getDailyResumeLimit())
                        .canViewPhone(bool(cfg == null ? null : cfg.getCanViewPhone()))
                        .subAccountLimit(0)
                        .refreshCount(0)
                        .expireTime(expire)
                        .isDeleted((byte) 0)
                        .build());
            } else {
                LocalDateTime base = r.getExpireTime() == null || r.getExpireTime().isBefore(now) ? now : r.getExpireTime();
                r.setExpireTime(base.plusDays(product.getDurationDays()));
                r.setPackageType(pkg);
                recruiterVipPrivilegeRepository.updateById(r);
            }
        }
    }

    private byte bool(Boolean b) {
        return b != null && b ? (byte) 1 : (byte) 0;
    }

    private String generateOrderNo() {
        return System.currentTimeMillis() + String.valueOf((int) (Math.random() * 900000) + 100000);
    }

    private PayTypeEnum resolvePayType(Integer code) {
        for (PayTypeEnum p : PayTypeEnum.values()) {
            if (p.getCode().equals(code)) {
                return p;
            }
        }
        throw new BaseException(ErrorCode.INVALID_ARGUMENT, "无效的支付方式");
    }

    private ProductVO toProductVO(SysProduct p) {
        return ProductVO.builder()
                .id(p.getId())
                .name(p.getName())
                .targetRole(p.getTargetRole().getCode())
                .originalPrice(p.getOriginalPrice())
                .actualPrice(p.getActualPrice())
                .durationDays(p.getDurationDays())
                .privilege(p.getPrivilegeJson())
                .build();
    }

    private OrderVO toOrderVO(PayOrder o, String productName) {
        return OrderVO.builder()
                .id(o.getId())
                .orderNo(o.getOrderNo())
                .productName(productName)
                .amount(o.getAmount())
                .payType(o.getPayType() == null ? null : o.getPayType().getCode())
                .status(o.getStatus().getCode())
                .payTime(o.getPayTime())
                .createTime(o.getCreateTime())
                .build();
    }
}
