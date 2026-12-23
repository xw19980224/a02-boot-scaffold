package com.a02.boot.framework.sa.support;

import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpLogic;
import com.a02.boot.framework.common.domain.LoginUser;
import com.a02.boot.framework.sa.helper.LoginHelper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class SaAuditSupportTest {

    @Test
    void resolveLoginName_fallsBackToLoginUserUsername() {
        InMemorySession session = new InMemorySession();
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(1001L);
        loginUser.setUsername("alice");
        session.set(LoginHelper.LOGIN_USER_KEY, loginUser);

        StubStpLogic stpLogic = new StubStpLogic(true, session);

        assertEquals("alice", SaAuditSupport.resolveLoginName(() -> stpLogic));
        assertFalse(stpLogic.createSessionCalled, "只读解析登录名不应触发创建 Session");
    }

    @Test
    void resolveLoginName_prefersExplicitLoginName() {
        InMemorySession session = new InMemorySession();
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(1001L);
        loginUser.setUsername("alice");
        session.set("loginName", "legacy-admin");
        session.set(LoginHelper.LOGIN_USER_KEY, loginUser);

        StubStpLogic stpLogic = new StubStpLogic(true, session);

        assertEquals("legacy-admin", SaAuditSupport.resolveLoginName(() -> stpLogic));
    }

    @Test
    void resolveLoginName_fallsBackWhenExplicitLoginNameIsBlank() {
        InMemorySession session = new InMemorySession();
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(1001L);
        loginUser.setUsername("alice");
        session.set("loginName", "   ");
        session.set(LoginHelper.LOGIN_USER_KEY, loginUser);

        StubStpLogic stpLogic = new StubStpLogic(true, session);

        assertEquals("alice", SaAuditSupport.resolveLoginName(() -> stpLogic));
    }

    @Test
    void resolveLoginName_doesNotCreateSessionWhenMissing() {
        StubStpLogic stpLogic = new StubStpLogic(true, null);

        assertNull(SaAuditSupport.resolveLoginName(() -> stpLogic));
        assertFalse(stpLogic.createSessionCalled, "Session 不存在时不应调用 getSession(true) 建空会话");
    }

    @Test
    void resolveLoginName_returnsNullForUnauthenticatedNullOrBlankCases() {
        assertNull(SaAuditSupport.resolveLoginName(null));
        assertNull(SaAuditSupport.resolveLoginName(() -> null));

        InMemorySession session = new InMemorySession();
        LoginUser loginUser = new LoginUser();
        loginUser.setUsername("alice");
        session.set(LoginHelper.LOGIN_USER_KEY, loginUser);
        assertNull(SaAuditSupport.resolveLoginName(() -> new StubStpLogic(false, session)));

        InMemorySession blankUserSession = new InMemorySession();
        LoginUser blankUser = new LoginUser();
        blankUser.setUsername("  ");
        blankUserSession.set(LoginHelper.LOGIN_USER_KEY, blankUser);
        assertNull(SaAuditSupport.resolveLoginName(() -> new StubStpLogic(true, blankUserSession)));

        InMemorySession nullUserSession = new InMemorySession();
        nullUserSession.set(LoginHelper.LOGIN_USER_KEY, new LoginUser());
        assertNull(SaAuditSupport.resolveLoginName(() -> new StubStpLogic(true, nullUserSession)));

        InMemorySession wrongTypeSession = new InMemorySession();
        wrongTypeSession.set(LoginHelper.LOGIN_USER_KEY, "not-a-login-user");
        assertNull(SaAuditSupport.resolveLoginName(() -> new StubStpLogic(true, wrongTypeSession)));

        StpLogic throwingLogic = new StpLogic("throwing") {
            @Override
            public boolean isLogin() {
                throw new IllegalStateException("no web context");
            }
        };
        assertNull(SaAuditSupport.resolveLoginName(() -> throwingLogic));
    }

    private static final class InMemorySession extends SaSession {
        private InMemorySession() {
            super("test-session");
        }

        @Override
        public void update() {
            // 仅在内存测试中使用，不触发 SaManager 持久化
        }
    }

    private static final class StubStpLogic extends StpLogic {
        private final boolean loggedIn;
        private final SaSession session;
        private boolean createSessionCalled;

        private StubStpLogic(boolean loggedIn, SaSession session) {
            super("test");
            this.loggedIn = loggedIn;
            this.session = session;
        }

        @Override
        public boolean isLogin() {
            return loggedIn;
        }

        @Override
        public SaSession getSession(boolean isCreate) {
            if (isCreate) {
                createSessionCalled = true;
                return session != null ? session : new InMemorySession();
            }
            return session;
        }

        @Override
        public SaSession getSession() {
            return getSession(true);
        }
    }
}
