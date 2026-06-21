package io.xxx.tms.order.idempotent;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * 幂等服务：基于 Redis SETNX 实现。
 *
 * <p>语义：
 * <ul>
 *   <li>首次标记返回 null —— 调用方可继续后续业务流程。</li>
 *   <li>已存在返回原值 —— 调用方应直接返回已有结果。</li>
 * </ul>
 *
 * <p>注意：调用方拿到非 null 后即视为命中幂等，必须放弃后续写操作。
 */
@Service
@RequiredArgsConstructor
public class IdempotentService {

    /** 幂等键 Redis 前缀。 */
    private static final String KEY_PREFIX = "order:idempotent:";

    /** 幂等键 TTL。 */
    private static final Duration TTL = Duration.ofHours(24);

    private final StringRedisTemplate redis;

    /**
     * 抢占幂等标记。
     *
     * @param orderKey 客户端传入的幂等键
     * @param value    首次标记要写入的值（通常为 orderNo）
     * @return 若该 orderKey 已存在，返回已有值；否则返回 null（表示首次标记成功）
     */
    public String checkAndMark(String orderKey, String value) {
        String key = KEY_PREFIX + orderKey;
        Boolean ok = redis.opsForValue().setIfAbsent(key, value, TTL);
        if (Boolean.TRUE.equals(ok)) {
            return null;
        }
        return redis.opsForValue().get(key);
    }
}
