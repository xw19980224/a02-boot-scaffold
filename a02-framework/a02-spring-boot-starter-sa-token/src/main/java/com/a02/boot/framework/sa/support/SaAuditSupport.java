package com.a02.boot.framework.sa.support;

import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpLogic;
import com.a02.boot.framework.common.domain.LoginUser;
import com.a02.boot.framework.sa.helper.LoginHelper;
import com.a02.boot.framework.sa.provider.StpLogicProvider;

/**
 * 从当前 Sa-Token 会话解析审计字段（如 loginName）。
 */
public final class SaAuditSupport {

    /**
     * Sa-Token 会话中显式存放登录名的属性键
     */
    public static final String LOGIN_NAME_KEY = "loginName";

    private SaAuditSupport() {
    }

    /**
     * 获取当前登录用户名；优先读取会话中的 {@code loginName}，
     * 为空时回退读取 {@link LoginHelper#LOGIN_USER_KEY} 中 {@link LoginUser#getUsername()}。
     */
    public static String resolveLoginName(StpLogicProvider stpLogicProvider) {
        if (stpLogicProvider == null) {
            return null;
        }
        try {
            StpLogic stpLogic = stpLogicProvider.getStpLogic();
            if (stpLogic == null || !stpLogic.isLogin()) {
                return null;
            }
            SaSession session = stpLogic.getSession(false);
            if (session == null) {
                return null;
            }
            String loginName = session.getString(LOGIN_NAME_KEY);
            if (loginName != null && !loginName.isBlank()) {
                return loginName;
            }
            Object loginUser = session.get(LoginHelper.LOGIN_USER_KEY);
            if (loginUser instanceof LoginUser user
                    && user.getUsername() != null
                    && !user.getUsername().isBlank()) {
                return user.getUsername();
            }
            return null;
        } catch (Exception ignored) {
            return null;
        }
    }

}
