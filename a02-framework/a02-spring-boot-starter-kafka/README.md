# Kafka 健康检查

应用已引入本 starter 和 `spring-boot-starter-actuator` 时，可显式开启检查。

```properties
spring.kafka.bootstrap-servers=localhost:9092
management.health.kafka.enabled=true
```

访问应用的 `/actuator/health`。若允许查看组件详情，`kafka` 项会显示本次查询结果。

- 查到至少一个 broker 时为 `UP`，并返回 `brokerCount`。无节点、超时或查询失败时为 `DOWN`。
- 检查只读取集群元数据，不建主题，也不验证具体主题的读写权限。查询等待上限为 2 秒，首次创建客户端和解析地址会额外耗时。
- 沿用 Spring 的 `KafkaAdmin` 配置，首次检查才创建专用客户端，容器关闭时释放。多个 `KafkaAdmin` 请用 `@Primary` 指定一个，否则跳过。
- 默认不开启。未引入 Actuator、设置了 `a02.kafka.enabled=false` 或应用已有名为 `kafkaHealthIndicator` / `kafkaHealthContributor` 的 Bean 时，不注册本检查。开关不控制 Spring Boot 自带的 Kafka 客户端。

启用后 Kafka 不可用会影响汇总健康状态。若应用允许降级运行，不要把此项加入存活探针。
