package com.a02.boot.framework.redis.config;

import cn.hutool.core.util.ObjectUtil;
import com.a02.boot.framework.redis.config.properties.RedissonProperties;
import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.deser.std.StdScalarDeserializer;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import lombok.extern.slf4j.Slf4j;
import org.redisson.client.codec.StringCodec;
import org.redisson.codec.CompositeCodec;
import org.redisson.codec.TypedJsonJacksonCodec;
import org.redisson.spring.starter.RedissonAutoConfigurationCustomizer;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.PropertyMapper;
import org.springframework.context.annotation.Bean;

import java.io.IOException;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.TimeZone;
import java.util.function.Function;

/**
 * Redis 自动配置（基于 Spring Data Redis）
 */
@Slf4j
@AutoConfiguration
@EnableConfigurationProperties(RedissonProperties.class)
public class RedisAutoConfiguration {

    private static <T> void addIsoTime(SimpleModule module, Class<T> type, Function<String, T> parse) {
        module.addSerializer(type, new ToStringSerializer(type) {
            @Override
            public void serialize(Object value, JsonGenerator gen, SerializerProvider provider) throws IOException {
                // 直接缓存的时间是 final 类型，NON_FINAL 不会写入类型。仅根值需要补上 Object 的类型信息。
                if (gen.getOutputContext().inRoot()) {
                    var ids = provider.findTypeSerializer(provider.constructType(Object.class));
                    if (ids != null) {
                        ToStringSerializer.instance.serializeWithType(value, gen, provider, ids);
                        return;
                    }
                }
                super.serialize(value, gen, provider);
            }
        });
        module.addDeserializer(type, new StdScalarDeserializer<T>(type) {
            @Override
            public T deserialize(JsonParser parser, DeserializationContext context) throws IOException {
                // 读写都使用 ISO，避免字段上的展示格式丢弃纳秒、偏移或地区时区。
                if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                    return type.cast(context.handleUnexpectedToken(type, parser));
                }
                String text = parser.getText();
                try {
                    return parse.apply(text);
                } catch (DateTimeException ex) {
                    throw context.weirdStringException(text, type, "Expected ISO date-time with offset");
                }
            }
        });
    }

    /**
     * 自定义 Redisson 序列化、线程与连接模式配置。
     *
     * @return Redisson 自动配置定制器
     */
    @Bean
    public RedissonAutoConfigurationCustomizer redissonCustomizer(RedissonProperties redissonProperties) {
        return config -> {
            SimpleModule simpleModule = new SimpleModule();
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
            simpleModule.addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(formatter));
            simpleModule.addDeserializer(LocalDateTime.class, new LocalDateTimeDeserializer(formatter));
            addIsoTime(simpleModule, OffsetDateTime.class, OffsetDateTime::parse);
            addIsoTime(simpleModule, ZonedDateTime.class, ZonedDateTime::parse);

            JsonMapper jsonMapper = JsonMapper.builder()
                    .addModule(simpleModule)
                    .defaultTimeZone(TimeZone.getDefault())
                    .visibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.ANY)
                    .activateDefaultTyping(
                            BasicPolymorphicTypeValidator.builder()
                                    .allowIfSubType("com.a02.boot.")
                                    .allowIfSubType("java.util.")
                                    .allowIfSubType("java.time.")
                                    .build(),
                            ObjectMapper.DefaultTyping.NON_FINAL,
                            JsonTypeInfo.As.PROPERTY)
                    .build();

            TypedJsonJacksonCodec jsonCodec = new TypedJsonJacksonCodec(Object.class, jsonMapper);
            CompositeCodec codec = new CompositeCodec(StringCodec.INSTANCE, jsonCodec, jsonCodec);

            config.setThreads(redissonProperties.getThreads())
                    .setNettyThreads(redissonProperties.getNettyThreads())
                    .setUseScriptCache(true)
                    .setCodec(codec);
            
            PropertyMapper mapper = PropertyMapper.get().alwaysApplyingWhenNonNull();
            // Spring Boot 已选定连接模式时，只应用对应的参数。空 Config 保留原来的初始化行为。
            boolean modeSelected = config.isSingleConfig() || config.isClusterConfig() || config.isSentinelConfig();
            var single = redissonProperties.getSingleServerConfig();
            if (single != null && (!modeSelected || config.isSingleConfig())) {
                var server = config.useSingleServer();
                mapper.from(single::getTimeout).to(server::setTimeout);
                mapper.from(single::getClientName).to(server::setClientName);
                mapper.from(single::getIdleConnectionTimeout).to(server::setIdleConnectionTimeout);
                mapper.from(single::getSubscriptionConnectionPoolSize).to(server::setSubscriptionConnectionPoolSize);
                mapper.from(single::getConnectionMinimumIdleSize).to(server::setConnectionMinimumIdleSize);
                mapper.from(single::getConnectionPoolSize).to(server::setConnectionPoolSize);
            }
            var cluster = redissonProperties.getClusterServersConfig();
            if (cluster != null && (!modeSelected || config.isClusterConfig())) {
                var server = config.useClusterServers();
                mapper.from(cluster::getTimeout).to(server::setTimeout);
                mapper.from(cluster::getClientName).to(server::setClientName);
                mapper.from(cluster::getIdleConnectionTimeout).to(server::setIdleConnectionTimeout);
                mapper.from(cluster::getSubscriptionConnectionPoolSize).to(server::setSubscriptionConnectionPoolSize);
                mapper.from(cluster::getMasterConnectionMinimumIdleSize).to(server::setMasterConnectionMinimumIdleSize);
                mapper.from(cluster::getMasterConnectionPoolSize).to(server::setMasterConnectionPoolSize);
                mapper.from(cluster::getSlaveConnectionMinimumIdleSize).to(server::setSlaveConnectionMinimumIdleSize);
                mapper.from(cluster::getSlaveConnectionPoolSize).to(server::setSlaveConnectionPoolSize);
                mapper.from(cluster::getReadMode).to(server::setReadMode);
                mapper.from(cluster::getSubscriptionMode).to(server::setSubscriptionMode);
            }

            log.info("初始化Redis配置");
        };
    }
}
