package com.a02.boot.framework.sa;

import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import com.a02.boot.framework.common.domain.LoginUser;
import com.a02.boot.framework.sa.helper.LoginHelper;
import com.a02.boot.framework.sa.provider.StpLogicProvider;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 验证多账号体系下 {@link LoginHelper} 的会话读写、注销隔离与空安全行为。
 */
class LoginHelperMultiAccountTest {

    @Test
    void loginGetAndLogoutShouldOperateOnTargetStpLogicOnly() {
        StpLogic adminLogic = mock(StpLogic.class);
        StpLogic userLogic = mock(StpLogic.class);
        SaSession adminSession = new SaSession("admin-session");
        when(adminLogic.getSession()).thenReturn(adminSession);
        when(adminLogic.isLogin()).thenReturn(true);
        when(adminLogic.getLoginId()).thenReturn(1001L);
        when(userLogic.isLogin()).thenReturn(false);

        LoginUser admin = new LoginUser();
        admin.setUserId(1001L);
        admin.setUsername("ops_admin");

        LoginHelper.login(adminLogic, admin);
        verify(adminLogic).login(1001L);
        assertSame(admin, LoginHelper.getLoginUser(adminLogic));
        assertSame(admin, LoginHelper.getLoginUser(() -> adminLogic));
        assertEquals(1001L, LoginHelper.getLoginId(adminLogic));
        assertEquals(1001L, LoginHelper.getLoginId(() -> adminLogic));
        assertNull(LoginHelper.getLoginUser(userLogic));
        assertNull(LoginHelper.getLoginId(userLogic));

        LoginHelper.logout(adminLogic);
        LoginHelper.logout(() -> adminLogic);
        verify(adminLogic, times(2)).logout();
        verify(userLogic, never()).logout();
    }

    @Test
    void loginAndLogoutShouldValidateRequiredArguments() {
        StpLogic logic = mock(StpLogic.class);
        SaSession session = new SaSession("param-session");
        when(logic.getSession()).thenReturn(session);

        LoginUser missingId = new LoginUser();
        missingId.setUsername("no_id");

        assertThrows(NullPointerException.class, () -> LoginHelper.login(null, missingId));
        assertThrows(NullPointerException.class, () -> LoginHelper.login(logic, null));
        assertThrows(NullPointerException.class, () -> LoginHelper.login(logic, missingId));
        assertThrows(NullPointerException.class, () -> LoginHelper.logout((StpLogic) null));
        assertThrows(NullPointerException.class, () -> LoginHelper.logout((StpLogicProvider) null));
        assertThrows(NullPointerException.class, () -> LoginHelper.logout(() -> null));

        LoginUser valid = new LoginUser();
        valid.setUserId(2002L);
        valid.setUsername("portal_user");
        SaLoginParameter param = new SaLoginParameter();
        LoginHelper.login(logic, valid, param);
        verify(logic).login(2002L, param);
        assertSame(valid, session.get(LoginHelper.LOGIN_USER_KEY));
    }

    @Test
    void nullLogicOrProviderShouldSafelyReturnNull() {
        assertNull(LoginHelper.getLoginUser((StpLogic) null));
        assertNull(LoginHelper.getLoginUser((StpLogicProvider) null));
        assertNull(LoginHelper.getLoginUser(() -> null));
        assertNull(LoginHelper.getLoginId((StpLogic) null));
        assertNull(LoginHelper.getLoginId((StpLogicProvider) null));
        assertNull(LoginHelper.getLoginId(() -> null));
    }

    @Test
    void getLoginIdShouldParseNumericStringAndIgnoreInvalidValues() {
        StpLogic logic = mock(StpLogic.class);
        when(logic.isLogin()).thenReturn(true);
        when(logic.getLoginId()).thenReturn("3003");
        assertEquals(3003L, LoginHelper.getLoginId(logic));

        when(logic.getLoginId()).thenReturn("non-numeric");
        assertNull(LoginHelper.getLoginId(logic));
    }
}
