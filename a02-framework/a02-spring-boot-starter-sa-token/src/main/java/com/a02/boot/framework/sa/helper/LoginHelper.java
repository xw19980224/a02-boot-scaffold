package com.a02.boot.framework.sa.helper;

import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import com.a02.boot.framework.common.domain.LoginUser;
import com.a02.boot.framework.sa.provider.StpLogicProvider;
import com.a02.boot.framework.sa.utils.StpKit;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Objects;

/**
 * Sa-Token 登录辅助类。
 *
 * <p>登录时把 {@link LoginUser} 写入当前账号体系的 Session，业务代码可通过
 * {@link #getLoginUser()} 直接拿到用户上下文，避免到处重复 {@code getSession().get(...)}。
 *
 * <p>多账号体系（admin / user）请使用带 {@link StpLogic} 或 {@link StpLogicProvider} 参数的重载方法，
 * 例如 {@code LoginHelper.login(StpKit.ADMIN, loginUser)}、{@code LoginHelper.logout(StpKit.ADMIN)}。
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class LoginHelper {

    /**
     * 登录用户对象在 Sa-Token Session 中的 key
     */
    public static final String LOGIN_USER_KEY = "loginUser";

    /**
     * 使用默认账号体系登录。
     */
    public static void login(LoginUser loginUser) {
        login(StpKit.DEFAULT, loginUser);
    }

    /**
     * 使用默认账号体系登录，并附加登录参数。
     */
    public static void login(LoginUser loginUser, SaLoginParameter loginParameter) {
        login(StpKit.DEFAULT, loginUser, loginParameter);
    }

    /**
     * 使用指定账号体系登录。
     *
     * @param stpLogic  账号体系，如 {@link StpKit#ADMIN}、{@link StpKit#USER}
     * @param loginUser 登录用户
     */
    public static void login(StpLogic stpLogic, LoginUser loginUser) {
        requireLoginArgs(stpLogic, loginUser);
        stpLogic.login(loginUser.getUserId());
        stpLogic.getSession().set(LOGIN_USER_KEY, loginUser);
    }

    /**
     * 使用指定账号体系登录，并附加登录参数。
     */
    public static void login(StpLogic stpLogic, LoginUser loginUser, SaLoginParameter loginParameter) {
        requireLoginArgs(stpLogic, loginUser);
        stpLogic.login(loginUser.getUserId(), loginParameter);
        stpLogic.getSession().set(LOGIN_USER_KEY, loginUser);
    }

    /**
     * 获取默认账号体系的登录用户；未登录时返回 {@code null}。
     */
    public static LoginUser getLoginUser() {
        return getLoginUser(StpKit.DEFAULT);
    }

    /**
     * 按当前应用的 {@link StpLogicProvider} 获取登录用户；未登录或未配置时返回 {@code null}。
     */
    public static LoginUser getLoginUser(StpLogicProvider stpLogicProvider) {
        if (stpLogicProvider == null) {
            return null;
        }
        return getLoginUser(stpLogicProvider.getStpLogic());
    }

    /**
     * 获取指定账号体系的登录用户；未登录或 {@code stpLogic} 为 {@code null} 时返回 {@code null}。
     */
    public static LoginUser getLoginUser(StpLogic stpLogic) {
        if (stpLogic == null || !stpLogic.isLogin()) {
            return null;
        }
        Object loginUser = stpLogic.getSession().get(LOGIN_USER_KEY);
        return loginUser instanceof LoginUser user ? user : null;
    }

    /**
     * 获取默认账号体系的登录 ID；未登录时返回 {@code null}。
     */
    public static Long getLoginId() {
        return getLoginId(StpKit.DEFAULT);
    }

    /**
     * 按当前应用的 {@link StpLogicProvider} 获取登录 ID；未登录或未配置时返回 {@code null}。
     */
    public static Long getLoginId(StpLogicProvider stpLogicProvider) {
        if (stpLogicProvider == null) {
            return null;
        }
        return getLoginId(stpLogicProvider.getStpLogic());
    }

    /**
     * 获取指定账号体系的登录 ID；未登录或 {@code stpLogic} 为 {@code null} 时返回 {@code null}。
     */
    public static Long getLoginId(StpLogic stpLogic) {
        if (stpLogic == null || !stpLogic.isLogin()) {
            return null;
        }
        Object loginId = stpLogic.getLoginId();
        if (loginId instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(loginId));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /**
     * 注销默认账号体系。
     */
    public static void logout() {
        logout(StpKit.DEFAULT);
    }

    /**
     * 按当前应用的 {@link StpLogicProvider} 注销账号体系。
     */
    public static void logout(StpLogicProvider stpLogicProvider) {
        Objects.requireNonNull(stpLogicProvider, "stpLogicProvider must not be null");
        logout(stpLogicProvider.getStpLogic());
    }

    /**
     * 注销指定账号体系。
     *
     * @param stpLogic 账号体系，如 {@link StpKit#ADMIN}、{@link StpKit#USER}
     */
    public static void logout(StpLogic stpLogic) {
        Objects.requireNonNull(stpLogic, "stpLogic must not be null");
        stpLogic.logout();
    }

    private static void requireLoginArgs(StpLogic stpLogic, LoginUser loginUser) {
        Objects.requireNonNull(stpLogic, "stpLogic must not be null");
        Objects.requireNonNull(loginUser, "loginUser must not be null");
        Objects.requireNonNull(loginUser.getUserId(), "loginUser.userId must not be null");
    }
}
