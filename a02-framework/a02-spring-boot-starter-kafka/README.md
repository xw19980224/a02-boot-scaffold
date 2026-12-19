# Kafka 消费失败后转发死信

使用 Spring Boot 默认的非事务、单条记录监听器时，可以显式开启死信处理。默认关闭，不会自动创建主题或额外的生产者。

例如，消费 `orders` 前先创建 `orders-dlt`，分区数至少和 `orders` 相同。连接、消费组、序列化等沿用 Spring Boot 的 `spring.kafka.*` 配置。确保当前生产者能序列化消费后的 key 和 value，并有权写入死信主题。

```yaml
spring:
  kafka:
    consumer:
      enable-auto-commit: false
    listener:
      ack-mode: record
    producer:
      acks: all
a02:
  kafka:
    dead-letter:
      enabled: true
      retries: 2     # 首次失败后的额外次数，0 表示不重试
      interval: 1s   # 阻塞重试间隔
```

可重试的同类异常默认尝试 3 次（首次 + 2 次重试），Spring Kafka 判定为不可重试的异常直接进入恢复流程。转发保留原分区、key 和 value，原主题、分区、偏移量及异常信息可从 `KafkaHeaders.DLT_*` 读取。死信中可能有业务数据与异常堆栈，请限制读取权限和保留时间。

- 转发失败（如缺少目标分区）时，该记录不会被标为已恢复，可能阻塞后续消费。排查写权限、分区和序列化配置后再恢复。转发与源偏移量提交并非原子操作，重放应按源主题、分区和偏移量去重。
- 不要让业务监听器订阅 `*-dlt`。再次处理死信失败时会保留失败状态，避免无限生成 `-dlt-dlt` 主题。
- 配置 `a02.kafka.enabled=false`、存在 `CommonErrorHandler` 或 `KafkaAwareTransactionManager`、没有唯一候选的 `KafkaTemplate` 时均不注册此处理器。
- 该处理器由 Boot 的默认监听容器工厂统一使用。批量消费、手动提交、自建工厂或按监听器区分策略的应用，应单独配置适合的错误处理器。
