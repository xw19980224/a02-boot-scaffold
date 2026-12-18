package com.a02.boot.framework.sa.helper;

import cn.dev33.satoken.stp.StpLogic;
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import com.a02.boot.framework.common.domain.LoginUser;
import com.a02.boot.framework.sa.utils.StpKit;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Sa-Token 登录辅助类。
 *
 * <p>登录时把 {@link LoginUser} 写入当前账号体系的 Session，业务代码可通过
 * {@link #getLoginUser()} 直接拿到用户上下文，避免到处重复 {@code getSession().get(...)}。
 *
 * <p>多账号体系（admin / user）请使用带 {@link StpLogic} 参数的重载方法，例如
 * {@code LoginHelper.login(StpKit.ADMIN, loginUser)}。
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
     * @param stpLogic 账号体系，如 {@link StpKit#ADMIN}、{@link StpKit#USER}
     * @param loginUser 登录用户
     */
    public static void login(StpLogic stpLogic, LoginUser loginUser) {
        stpLogic.login(loginUser.getUserId());
        stpLogic.getSession().set(LOGIN_USER_KEY, loginUser);
    }

    /**
     * 使用指定账号体系登录，并附加登录参数。
     */
    public static void login(StpLogic stpLogic, LoginUser loginUser, SaLoginParameter loginParameter) {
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
     * 获取指定账号体系的登录用户；未登录时返回 {@code null}。
     */
    public static LoginUser getLoginUser(StpLogic stpLogic) {
        if (!stpLogic.isLogin()) {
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
     * 获取指定账号体系的登录 ID；未登录或 ID 无法精确表示为 {@code long} 时返回 {@code null}。
     *
     * <p>数值 ID 必须是范围内的整数，不对小数、溢出值或非有限浮点值进行截断转换。
     */
    public static Long getLoginId(StpLogic stpLogic) {
        if (!stpLogic.isLogin()) {
            return null;
        }
        Object loginId = stpLogic.getLoginId();
        try {
            if (loginId instanceof Long id) {
                return id;
            }
            if (loginId instanceof Integer || loginId instanceof Short || loginId instanceof Byte) {
                return ((Number) loginId).longValue();
            }
            if (loginId instanceof Double || loginId instanceof Float) {
                // 使用浮点值的实际数值，避免字符串舍入导致 long 边界值被误判。
                return new BigDecimal(((Number) loginId).doubleValue()).longValueExact();
            }
            if (loginId instanceof Number number) {
                return new BigDecimal(number.toString()).longValueExact();
            }
            return Long.parseLong(String.valueOf(loginId));
        } catch (NumberFormatException | ArithmeticException ex) {
            return null;
        }
    }

    /**
     * 注销默认账号体系。
     */
    public static void logout() {
        StpKit.DEFAULT.logout();
    }
}
