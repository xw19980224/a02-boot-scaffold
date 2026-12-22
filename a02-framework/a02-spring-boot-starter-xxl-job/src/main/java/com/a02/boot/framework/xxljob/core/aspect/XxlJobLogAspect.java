package com.a02.boot.framework.xxljob.core.aspect;

import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.lang.UUID;
import com.a02.boot.framework.xxljob.core.domain.JobLog;
import com.alibaba.fastjson2.JSONObject;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

/**
 * XXL-Job 定时任务日志切面
 *
 * @author a02-boot
 */
@Aspect
@Component
@Order(1)
@RequiredArgsConstructor
public class XxlJobLogAspect {
    private static final Logger log = LoggerFactory.getLogger(XxlJobLogAspect.class);

    @Around("@annotation(xxlJob)")
    public Object around(ProceedingJoinPoint joinPoint, XxlJob xxlJob) throws Throwable {
        // 生成 traceId
        String traceId = UUID.fastUUID().toString(true);

        // 获取任务名称
        String jobName = xxlJob.value();

        // 获取任务参数
        String jobParam = XxlJobHelper.getJobParam();

        JobLog jobLog = new JobLog();
        jobLog.setUniqueId(UUID.fastUUID().toString());
        jobLog.setTraceId(traceId);
        // 本地时间用于展示，耗时用单调时钟，避免校时或夏令时切换造成跳变。
        long startNanos = System.nanoTime();
        jobLog.setStartTime(LocalDateTime.now());
        jobLog.setJobName(jobName);
        jobLog.setJobParam(jobParam);

        log.info("[XxlJobLog] 任务开始 | traceId: {} | 任务名称: {} | 任务参数: {}",
                traceId, jobName, jobParam);

        try {
            // 执行目标方法
            Object result = joinPoint.proceed();

            // 记录响应
            jobLog.setFlag(true);
            jobLog.setEndTime(LocalDateTime.now());
            long costTime = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);

            String resultStr = JSONObject.toJSONString(result);
            jobLog.setResult(resultStr);

            log.info("[XxlJobLog] 任务完成 | traceId: {} | 任务名称: {} | 耗时: {}ms | 执行结果: {}",
                    traceId, jobName, costTime, resultStr);

            return result;
        } catch (Throwable e) {
            // 记录异常
            jobLog.setFlag(false);
            jobLog.setEndTime(LocalDateTime.now());
            long costTime = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
            jobLog.setErrorMsg(ExceptionUtil.getMessage(e));

            log.error("[XxlJobLog] 任务异常 | traceId: {} | 任务名称: {} | 耗时: {}ms | 异常信息: {}",
                    traceId, jobName, costTime, jobLog.getErrorMsg());

            throw e;
        }
    }
}

