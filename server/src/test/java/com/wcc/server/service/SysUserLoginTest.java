package com.wcc.server.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.wcc.common.exception.BaseException;
import com.wcc.pojo.dto.LoginDTO;
import com.wcc.pojo.entity.SysAdmin;
import com.wcc.pojo.entity.SysUser;
import com.wcc.pojo.enums.AdminTypeEnum;
import com.wcc.pojo.enums.UserTypeEnum;
import com.wcc.pojo.vo.LoginVO;
import com.wcc.pojo.vo.TokenVO;
import com.wcc.server.config.properties.ResumePlusProperties;
import com.wcc.server.mapper.SysAdminMapper;
import com.wcc.server.mapper.SysUserMapper;
import com.wcc.server.security.LoginUser;
import com.wcc.server.security.RefreshTokenSessionService;
import com.wcc.server.security.UserDetailsServiceImpl;
import com.wcc.server.service.impl.SysUserServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SysUserLoginTest {

    @Mock
    private SysUserMapper userMapper;
    @Mock
    private SysAdminMapper adminMapper;
    @Mock
    private StringRedisTemplate redis;
    @Mock
    private ValueOperations<String, String> values;
    @Mock
    private RefreshTokenSessionService refreshSessions;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private AuthenticationManager authenticationManager;
    private SysUserServiceImpl service;
    private LoginDTO dto;

    @BeforeEach
    void setUp() {
        // 使用真实认证提供者和 BCrypt，仅模拟数据库、验证码存储及 token 签发。
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(new UserDetailsServiceImpl(userMapper));
        provider.setPasswordEncoder(passwordEncoder);
        authenticationManager = new ProviderManager(provider);
        service = new SysUserServiceImpl(null, redis, authenticationManager, null, null,
                refreshSessions, userMapper, adminMapper, passwordEncoder, new ResumePlusProperties());

        dto = new LoginDTO();
        dto.setUsername("zhangsan");
        dto.setPassword("correct-password");
        dto.setCaptchaKey("login-test");
        dto.setCaptchaCode("abcd");
    }

    @ParameterizedTest
    @EnumSource(UserTypeEnum.class)
    void loginQueriesUserOnceAndPreservesProfileAndRole(UserTypeEnum userType) {
        stubCaptcha();
        when(userMapper.selectOne(any(Wrapper.class))).thenReturn(user(userType));
        String role = switch (userType) {
            case JOB_SEEKER -> "APPLICANT";
            case RECRUITER -> "RECRUITER";
            case ADMIN -> "ADMIN";
        };
        when(refreshSessions.create(42L, role)).thenReturn(new TokenVO("access", "refresh"));
        if (userType == UserTypeEnum.ADMIN) {
            when(adminMapper.selectOne(any(Wrapper.class))).thenReturn(SysAdmin.builder()
                    .userId(42L).adminType(AdminTypeEnum.REVIEWER).build());
        }

        LoginVO result = service.login(dto);

        assertAll(
                () -> assertEquals(42L, result.getUserId()),
                () -> assertEquals("zhangsan", result.getUserName()),
                () -> assertEquals("/uploads/avatar.png", result.getAvatar()),
                () -> assertEquals(userType.getCode(), result.getUserType()),
                () -> assertEquals("access", result.getToken()),
                () -> assertEquals("refresh", result.getRefreshToken()),
                () -> assertEquals(userType == UserTypeEnum.ADMIN
                        ? AdminTypeEnum.REVIEWER.getCode() : null, result.getAdminType())
        );
        verify(userMapper).selectOne(any(Wrapper.class));
        verifyNoMoreInteractions(userMapper);
        verify(refreshSessions).create(42L, role);
        if (userType == UserTypeEnum.ADMIN) {
            verify(adminMapper).selectOne(any(Wrapper.class));
        } else {
            verifyNoInteractions(adminMapper);
        }
    }

    @Test
    void authenticationRetainsProfileAndAuthoritiesAfterErasingPassword() {
        when(userMapper.selectOne(any(Wrapper.class))).thenReturn(user(UserTypeEnum.JOB_SEEKER));

        Authentication result = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(dto.getUsername(), dto.getPassword()));

        LoginUser principal = assertInstanceOf(LoginUser.class, result.getPrincipal());
        assertTrue(result.isAuthenticated());
        assertEquals("zhangsan", result.getName());
        assertEquals(42L, principal.getUserId());
        assertEquals("/uploads/avatar.png", principal.getAvatar());
        assertEquals(UserTypeEnum.JOB_SEEKER, principal.getUserType());
        assertTrue(result.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_APPLICANT".equals(authority.getAuthority())));
        assertNull(result.getCredentials());
        assertNull(principal.getPassword());
    }

    @ParameterizedTest
    @ValueSource(strings = {"wrong-password", "missing-user", "disabled-user"})
    void failedAuthenticationDoesNotIssueTokens(String failure) {
        stubCaptcha();
        SysUser user = user(UserTypeEnum.JOB_SEEKER);
        if ("wrong-password".equals(failure)) {
            dto.setPassword("incorrect-password");
        } else if ("disabled-user".equals(failure)) {
            user.setStatus((byte) 0);
        }
        when(userMapper.selectOne(any(Wrapper.class)))
                .thenReturn("missing-user".equals(failure) ? null : user);

        BaseException error = assertThrows(BaseException.class, () -> service.login(dto));

        assertEquals(4001, error.getCode());
        verify(userMapper).selectOne(any(Wrapper.class));
        verifyNoMoreInteractions(userMapper);
        verifyNoInteractions(refreshSessions, adminMapper);
    }

    private void stubCaptcha() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.get("captcha:login-test")).thenReturn("ABCD");
    }

    private SysUser user(UserTypeEnum userType) {
        return SysUser.builder()
                .id(42L)
                .userName("zhangsan")
                .passWord(passwordEncoder.encode("correct-password"))
                .avatar("/uploads/avatar.png")
                .userType(userType)
                .status((byte) 1)
                .isDeleted((byte) 0)
                .build();
    }
}
