package com.a02.boot.framework.sa.config;

import com.a02.boot.framework.sa.provider.DefaultStpLogicProvider;
import com.a02.boot.framework.sa.provider.StpLogicProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * Sa-Token 扩展自动配置。
 */
@AutoConfiguration
public class SaTokenAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(StpLogicProvider.class)
    public StpLogicProvider stpLogicProvider() {
        return new DefaultStpLogicProvider();
    }

}
