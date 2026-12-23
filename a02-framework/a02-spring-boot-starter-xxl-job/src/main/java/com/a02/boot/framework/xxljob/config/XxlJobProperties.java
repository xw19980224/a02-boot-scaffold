package com.a02.boot.framework.xxljob.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * XXL-Job 配置属性
 *
 * @author a02-boot
 */
@Data
@ConfigurationProperties(prefix = "a02.xxl.job", ignoreInvalidFields = true)
public class XxlJobProperties {

    /**
     * 是否启用 XXL-Job（默认：true）
     */
    private boolean enabled = true;

    /**
     * 任务结束时是否发布 Spring JobLog 事件。默认关闭，开启前请检查任务参数、返回值及异常信息。
     */
    private boolean publishLogEvent;

    /**
     * 任务调度中心的 accessToken，用于安全校验
     */
    private String accessToken;

    /**
     * 调度中心配置
     */
    private Admin admin = new Admin();

    /**
     * 执行器配置
     */
    private Executor executor = new Executor();

    /**
     * 获取调度中心地址
     *
     * @return 调度中心地址
     */
    public String getAdminAddresses() {
        return admin != null ? admin.getAddresses() : null;
    }

    /**
     * 获取执行器地址
     *
     * @return 执行器地址
     */
    public String getExecutorAddress() {
        return executor != null ? executor.getAddress() : null;
    }

    /**
     * 获取执行器应用名称
     *
     * @return 执行器应用名称
     */
    public String getExecutorAppName() {
        return executor != null ? executor.getAppName() : null;
    }

    /**
     * 获取执行器 IP
     *
     * @return 执行器 IP
     */
    public String getExecutorIp() {
        return executor != null ? executor.getIp() : null;
    }

    /**
     * 获取执行器端口
     *
     * @return 执行器端口
     */
    public int getExecutorPort() {
        return executor != null ? executor.getPort() : 9999;
    }

    /**
     * 获取执行器日志路径
     *
     * @return 执行器日志路径
     */
    public String getExecutorLogPath() {
        return executor != null ? executor.getLogPath() : null;
    }

    /**
     * 获取执行器日志保留天数
     *
     * @return 执行器日志保留天数
     */
    public int getExecutorLogRetentionDays() {
        return executor != null ? executor.getLogRetentionDays() : 30;
    }

    /**
     * 调度中心配置
     */
    @Data
    public static class Admin {
        /**
         * 调度中心地址列表，多个地址用逗号分隔
         * 例如：http://127.0.0.1:8080/xxl-job-admin
         */
        private String addresses;
    }

    /**
     * 执行器配置
     */
    @Data
    public static class Executor {
        /**
         * 执行器注册地址，为空则自动获取
         */
        private String address;

        /**
         * 执行器应用名称
         */
        private String appName;

        /**
         * 执行器 IP，为空则自动获取
         */
        private String ip;

        /**
         * 执行器端口（默认：9999）
         */
        private int port = 9999;

        /**
         * 执行器日志保存路径
         */
        private String logPath;

        /**
         * 执行器日志保留天数（默认：30）
         */
        private int logRetentionDays = 30;
    }
}
