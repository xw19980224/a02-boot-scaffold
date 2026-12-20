package com.a02.boot.framework.mybatisplus.handler;

import com.a02.boot.framework.common.domain.LoginUser;
import com.a02.boot.framework.common.entity.BaseEntity;
import com.a02.boot.framework.core.exception.BizException;
import com.a02.boot.framework.sa.helper.LoginHelper;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.reflection.MetaObject;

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

    @Override
    public void insertFill(MetaObject metaObject) {
        try {
            if (metaObject == null || !(metaObject.getOriginalObject() instanceof BaseEntity entity)) {
                return;
            }
            if (entity.getCreateTime() == null) {
                entity.setCreateTime(LocalDateTime.now());
            }
            if (entity.getUpdateTime() == null) {
                entity.setUpdateTime(entity.getCreateTime());
            }
            if (entity.getCreateBy() != null && entity.getUpdateBy() != null) {
                return;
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
        try {
            return LoginHelper.getLoginUser();
        } catch (Exception e) {
            // 未接入 Sa-Token 的纯 MyBatis-Plus 应用不应因为审计字段而启动/写入失败
            return null;
        }
    }
}
