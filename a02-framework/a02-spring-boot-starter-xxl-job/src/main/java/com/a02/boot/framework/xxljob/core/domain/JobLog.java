package com.a02.boot.framework.xxljob.core.domain;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 定时任务日志实体
 * <p>开启 {@code a02.xxl.job.publish-log-event=true} 后，业务 Bean 可通过
 * {@code @EventListener} 监听此类型。每次任务结束时发布一次，请按只读方式处理。
 * 默认同步执行，耗时操作应自行异步处理，异步监听器用 {@link #getTraceId()} 关联任务。
 * 保存日志前请按需处理任务参数、返回值及异常信息。
 *
 * @author a02-boot
 */
@Data
public class JobLog implements Serializable {
    /**
     * 追踪编号
     */
    private String traceId;

    /**
     * 任务名称
     */
    private String jobName;

    /**
     * 任务参数
     */
    private String jobParam;

    /**
     * 执行结果
     */
    private String result;

    /**
     * 异常信息
     */
    private String errorMsg;

    /**
     * 开始时间
     */
    private LocalDateTime startTime;

    /**
     * 结束时间
     */
    private LocalDateTime endTime;

    /**
     * 唯一标识
     */
    private String uniqueId;

    /**
     * 执行状态（true: 成功, false: 失败）
     */
    private boolean flag;
}

