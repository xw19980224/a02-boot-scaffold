package com.a02.boot.framework.redis.utils;

import java.time.Duration;
import java.util.Optional;

/** Redis PTTL 查询快照，保留原始毫秒值和两种特殊返回值。 */
public record CacheTtl(long millis) {

    /** 查询时键不存在、永久有效或设置了过期时间。 */
    public enum State { MISSING, PERSISTENT, EXPIRING }

    /** 校验 Redis 返回的毫秒值，拒绝未定义的负值。 */
    public CacheTtl {
        if (millis < -2) {
            throw new IllegalArgumentException("Unexpected PTTL: " + millis);
        }
    }

    /** 剩余 0 毫秒仍属于设置了过期时间的键。 */
    public State state() {
        if (millis == -2) return State.MISSING;
        if (millis == -1) return State.PERSISTENT;
        return State.EXPIRING;
    }

    /** 仅有过期时间的键返回时长，包括零。空值的具体原因见 state()。 */
    public Optional<Duration> remaining() {
        return millis < 0 ? Optional.empty() : Optional.of(Duration.ofMillis(millis));
    }
}
