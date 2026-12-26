package com.a02.boot.framework.xxljob.config;

import com.a02.boot.framework.xxljob.core.aspect.XxlJobLogAspect;
import com.xxl.job.core.executor.impl.XxlJobSpringExecutor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * XXL-Job 自动配置类
 *
 * @author a02-boot
 */
@Slf4j
@AutoConfiguration
@EnableConfigurationProperties(XxlJobProperties.class)
@ConditionalOnProperty(prefix = "a02.xxl.job", name = "enabled", havingValue = "true", matchIfMissing = true)
public class XxlJobAutoConfiguration {

    // 单独判断切面，保留默认导入时的 Bean 名，也不影响执行器的创建。
    @ConditionalOnMissingBean(XxlJobLogAspect.class)
    @Import(XxlJobLogAspect.class)
    static class JobLogConfiguration {
    }

    /**
     * 创建 XXL-Job 执行器
     *
     * @param xxlJobProperties XXL-Job 配置属性
     * @return XxlJobSpringExecutor
     */
    @Bean
    @ConditionalOnMissingBean
    public XxlJobSpringExecutor xxlJobExecutor(XxlJobProperties xxlJobProperties) {
        log.info(">>>>>>>>>>> xxl-job config init.");

        XxlJobSpringExecutor xxlJobSpringExecutor = new XxlJobSpringExecutor();
        xxlJobSpringExecutor.setAdminAddresses(xxlJobProperties.getAdminAddresses());
        xxlJobSpringExecutor.setAppname(xxlJobProperties.getExecutorAppName());
        xxlJobSpringExecutor.setAddress(xxlJobProperties.getExecutorAddress());
        xxlJobSpringExecutor.setIp(xxlJobProperties.getExecutorIp());
        xxlJobSpringExecutor.setPort(xxlJobProperties.getExecutorPort());
        xxlJobSpringExecutor.setAccessToken(xxlJobProperties.getAccessToken());
        xxlJobSpringExecutor.setLogPath(xxlJobProperties.getExecutorLogPath());
        xxlJobSpringExecutor.setLogRetentionDays(xxlJobProperties.getExecutorLogRetentionDays());

        log.info(">>>>>>>>>>> xxl-job config init success. adminAddresses: {}, appname: {}",
                xxlJobProperties.getAdminAddresses(), xxlJobProperties.getExecutorAppName());

        return xxlJobSpringExecutor;
    }
}

