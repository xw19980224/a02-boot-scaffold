package com.a02.boot.framework.mybatisplus.handler;

import cn.dev33.satoken.stp.StpLogic;
import com.a02.boot.framework.common.domain.LoginUser;
import com.a02.boot.framework.common.entity.BaseEntity;
import com.a02.boot.framework.core.exception.BizException;
import com.a02.boot.framework.sa.helper.LoginHelper;
import com.a02.boot.framework.sa.provider.StpLogicProvider;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.reflection.MetaObject;

import java.time.LocalDateTime;

/**
 * MyBatis-Plus 审计字段自动填充处理器。
 *
 * <p>插入时填充 createTime / updateTime / createBy / updateBy，更新时填充
 * updateTime / updateBy。当应用通过 {@link StpLogicProvider} 绑定了自定义账号体系
 * （如 {@code StpKit.ADMIN}、{@code StpKit.USER}）时，按该体系解析当前操作人；
 * 未登录或未接入 Sa-Token 时操作人记为 {@code system}。
 */
@Slf4j
public class InjectionMetaObjectHandler implements MetaObjectHandler {

    /**
     * 无法解析登录用户时使用的操作人
     */
    private static final String DEFAULT_OPERATOR = "system";

    private final StpLogicProvider stpLogicProvider;

    /**
     * 兼容无参构造：默认使用 {@link LoginHelper#getLoginUser()}（即 {@code StpKit.DEFAULT}）。
     */
    public InjectionMetaObjectHandler() {
        this(null);
    }

    /**
     * 按当前应用的 {@link StpLogicProvider} 解析审计操作人。
     *
     * @param stpLogicProvider Sa-Token 账号体系提供者；为 {@code null} 时回退到默认体系
     */
    public InjectionMetaObjectHandler(StpLogicProvider stpLogicProvider) {
        this.stpLogicProvider = stpLogicProvider;
    }

    @Override
    public void insertFill(MetaObject metaObject) {
        try {
            if (metaObject == null || !(metaObject.getOriginalObject() instanceof BaseEntity entity)) {
                return;
            }
            LocalDateTime now = LocalDateTime.now();
            if (entity.getCreateTime() == null) {
                entity.setCreateTime(now);
            }
            if (entity.getUpdateTime() == null) {
                entity.setUpdateTime(entity.getCreateTime());
            }
            String operator = currentOperator();
            if (entity.getCreateBy() == null) {
                entity.setCreateBy(operator);
            }
            if (entity.getUpdateBy() == null) {
                entity.setUpdateBy(operator);
            }
        } catch (Exception e) {
            throw new BizException("自动注入异常 => " + e.getMessage(), e);
        }
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        try {
            if (metaObject == null || !(metaObject.getOriginalObject() instanceof BaseEntity entity)) {
                return;
            }
            entity.setUpdateTime(LocalDateTime.now());
            entity.setUpdateBy(currentOperator());
        } catch (Exception e) {
            throw new BizException("自动注入异常 => " + e.getMessage(), e);
        }
    }

    /**
     * 当前操作人：优先用户 ID，其次非空白用户名，均取不到时使用 {@code system}。
     */
    private String currentOperator() {
        LoginUser loginUser = getLoginUser();
        if (loginUser != null) {
            if (loginUser.getUserId() != null) {
                return String.valueOf(loginUser.getUserId());
            }
            if (loginUser.getUsername() != null && !loginUser.getUsername().isBlank()) {
                return loginUser.getUsername();
            }
        }
        return DEFAULT_OPERATOR;
    }

    private LoginUser getLoginUser() {
        try {
            if (stpLogicProvider == null) {
                return LoginHelper.getLoginUser();
            }
            StpLogic stpLogic = stpLogicProvider.getStpLogic();
            if (stpLogic == null) {
                return LoginHelper.getLoginUser();
            }
            return LoginHelper.getLoginUser(stpLogic);
        } catch (Exception e) {
            // 未接入 Sa-Token 的纯 MyBatis-Plus 应用不应因为审计字段而启动/写入失败
            return null;
        }
    }
}
