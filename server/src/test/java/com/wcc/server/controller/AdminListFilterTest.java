package com.wcc.server.controller;

import com.wcc.server.service.AdminService;
import com.wcc.server.service.CompanyService;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.*;

/** 验证“全部”与数值为 0 的筛选值不会混淆；无需数据库或额外测试依赖。 */
class AdminListFilterTest {
    private Object[] received;

    private <T> T recorder(Class<T> service) {
        return service.cast(Proxy.newProxyInstance(service.getClassLoader(), new Class<?>[]{service},
                (proxy, method, args) -> { received = args; return null; }));
    }

    @Test
    void allCompanyStatusesRemoveOnlyTheStatusConstraint() {
        var controller = new AdminController(null, recorder(CompanyService.class), null);
        controller.listCompanies(-1, "company", "it", "large", 2, 20);
        assertArrayEquals(new Object[]{null, "company", "it", "large", 2, 20}, received);
    }

    @Test
    void unauthenticatedCompaniesRemainAnExplicitStatus() {
        var controller = new AdminController(null, recorder(CompanyService.class), null);
        controller.listCompanies(0, null, null, null, 1, 10);
        assertArrayEquals(new Object[]{0, null, null, null, 1, 10}, received);
    }

    @Test
    void frozenUsersCombineWithUserTypeAndPaging() {
        var controller = new AdminController(recorder(AdminService.class), null, null);
        controller.listUsers("alice", 2, 0, 2, 20);
        assertArrayEquals(new Object[]{"alice", 2, 0, 2, 20}, received);
    }

    @Test
    void offShelfJobsCombineWithJobType() {
        var controller = new AdminController(recorder(AdminService.class), null, null);
        controller.listAllJobs("java", 0, 3, 1, 10);
        assertArrayEquals(new Object[]{"java", 0, 3, 1, 10}, received);
    }
}
