package com.a02.boot.framework.mybatisplus.handler;

import com.a02.boot.framework.common.domain.LoginUser;
import com.a02.boot.framework.common.entity.BaseEntity;
import com.a02.boot.framework.core.exception.BizException;
import com.a02.boot.framework.sa.helper.LoginHelper;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.util.ClassUtils;

import java.time.LocalDateTime;

/**
 * MyBatis-Plus 审计字段自动填充处理器。
 *
 * <p>插入时填充 createTime / updateTime / createBy / updateBy，更新时填充
 * updateTime / updateBy。未登录或未接入 Sa-Token 时操作人记为 {@code system}。
 */
@Slf4j
public class InjectionMetaObjectHandler implements MetaObjectHandler {

    /**
     * 无法解析登录用户时使用的操作人
     */
    private static final String DEFAULT_OPERATOR = "system";

    // 纯数据服务可排除 Sa-Token starter，缺失类时不能直接调用 LoginHelper。
    private static final boolean HAS_LOGIN_HELPER = ClassUtils.isPresent(
            "com.a02.boot.framework.sa.helper.LoginHelper", InjectionMetaObjectHandler.class.getClassLoader());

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
     * 当前操作人：优先用户 ID，其次用户名，均取不到时使用 {@code system}。
     */
    private String currentOperator() {
        LoginUser loginUser = getLoginUser();
        if (loginUser == null) {
            return DEFAULT_OPERATOR;
        }
        if (loginUser.getUserId() != null) {
            return String.valueOf(loginUser.getUserId());
        }
        if (loginUser.getUsername() != null && !loginUser.getUsername().isBlank()) {
            return loginUser.getUsername();
        }
        return DEFAULT_OPERATOR;
    }

    private LoginUser getLoginUser() {
        if (!HAS_LOGIN_HELPER) {
            return null;
        }
        try {
            return LoginHelper.getLoginUser();
        } catch (Exception e) {
            // 已接入 Sa-Token，但后台任务等场景可能没有请求上下文。
            return null;
        }
    }
}
