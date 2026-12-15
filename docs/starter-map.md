# 应用与 starter 依赖表

由 `java tools/StarterMap.java` 生成。表中省略 `a02-spring-boot-starter-` 前缀。

| 应用 | 直接声明 | 仅间接引入 |
| --- | --- | --- |
| `a02-admin` | `mybatis-plus`、`redis`、`sa-token`、`web` | `core` |
| `a02-demo` | `web` | `core` |
| `a02-event` | `kafka`、`web`、`xxl-job` | `core` |
| `a02-portal` | `mybatis-plus`、`redis`、`sa-token`、`web` | `core` |

当前各应用均未引入的 starter

`crypto`、`protection`、`rabbitmq`、`social`

[统计范围及复核方法](../README.md#starter-map)
