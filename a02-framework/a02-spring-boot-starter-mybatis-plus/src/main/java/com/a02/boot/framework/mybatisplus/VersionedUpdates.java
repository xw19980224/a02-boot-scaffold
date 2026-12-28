package com.a02.boot.framework.mybatisplus;

import com.a02.boot.framework.common.entity.BaseEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

/** 仅用于启用乐观锁、同步返回影响行数的单条更新。 */
public final class VersionedUpdates {
    private VersionedUpdates() {
    }

    /**
     * 保留成功时的新版本；影响零行或抛出异常时恢复入参的版本号。
     * 返回零行时应提示刷新，重新读取并核对改动。这里只恢复版本号，
     * 不恢复审计等其他字段，也不能感知后续的事务回滚。请勿用于批处理。
     */
    public static <T extends BaseEntity> int updateById(BaseMapper<T> mapper, T entity) {
        Integer expected = entity.getVersion();
        if (expected == null) {
            throw new IllegalArgumentException("请提供编辑前的版本号");
        }
        int rows = 0;
        try {
            rows = mapper.updateById(entity);
            return rows;
        } finally {
            if (rows == 0) {
                entity.setVersion(expected);
            }
        }
    }
}
