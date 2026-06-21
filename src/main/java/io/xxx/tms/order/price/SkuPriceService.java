package io.xxx.tms.order.price;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.xxx.tms.common.exception.BizException;
import io.xxx.tms.common.exception.ErrorCode;
import io.xxx.tms.order.entity.SkuPrice;
import io.xxx.tms.order.mapper.SkuPriceMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 商品价格反查服务。
 *
 * <p>策略：本地 Caffeine 缓存（60min TTL，与 application.yaml 中 sku_price 缓存配置一致），
 * miss 时回源 DB。批量接口对热数据走缓存、对 miss 的 skuId 一次性 IN 查询 DB。
 *
 * <p>高 TPS 友好：每次下单仅一次本地缓存读，热数据零 DB 压力；
 * 冷启动或缓存过期时按 batch 回源，避免 N+1。
 *
 * <p>价格变更通过 {@link #changePrice(Long, BigDecimal)} 触发：同事务更新 DB，
 * 事务提交后发 Pulsar 事件广播失效所有节点的本地缓存（见 {@link SkuPriceChangedListener}）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SkuPriceService {

    /** 缓存 key 前缀，避免与其它使用同一 Caffeine 实例的缓存冲突。 */
    private static final String CACHE_KEY_PREFIX = "sku_price:";

    private final SkuPriceMapper skuPriceMapper;
    private final SkuPriceChangedProducer changedProducer;

    private Cache<String, SkuPrice> cache;

    @PostConstruct
    void initCache() {
        this.cache = Caffeine.newBuilder()
                .maximumSize(10_000)
                .expireAfterWrite(Duration.ofMinutes(60))
                .recordStats()
                .build();
    }

    /**
     * 批量反查价格。请求中的 unitPrice 会被返回值覆盖（防篡改）。
     *
     * @param skuIds 待反查的 skuId 集合
     * @return key = skuId, value = 价格（元）
     * @throws BizException 若任一 skuId 不存在或已下架
     */
    public Map<Long, BigDecimal> getPricesBySkuIds(Set<Long> skuIds) {
        if (skuIds.isEmpty()) {
            return Map.of();
        }

        Map<Long, BigDecimal> result = new HashMap<>(skuIds.size());
        // 第一阶段：缓存命中
        for (Long skuId : skuIds) {
            SkuPrice cached = cache.getIfPresent(CACHE_KEY_PREFIX + skuId);
            if (cached != null) {
                if (cached.getStatus() == null || cached.getStatus() != 1) {
                    throw new BizException(ErrorCode.PARAM_INVALID, "商品已下架 skuId=" + skuId);
                }
                result.put(skuId, cached.getPrice());
            }
        }

        // 第二阶段：miss 的批量回源 DB
        List<Long> missIds = skuIds.stream()
                .filter(id -> !result.containsKey(id))
                .toList();
        if (!missIds.isEmpty()) {
            List<SkuPrice> fromDb = skuPriceMapper.selectList(
                    new LambdaQueryWrapper<SkuPrice>().in(SkuPrice::getSkuId, missIds));
            Map<Long, SkuPrice> dbMap = new HashMap<>();
            for (SkuPrice p : fromDb) {
                dbMap.put(p.getSkuId(), p);
                cache.put(CACHE_KEY_PREFIX + p.getSkuId(), p);
            }
            for (Long id : missIds) {
                SkuPrice p = dbMap.get(id);
                if (p == null) {
                    throw new BizException(ErrorCode.PARAM_INVALID, "商品不存在 skuId=" + id);
                }
                if (p.getStatus() == null || p.getStatus() != 1) {
                    throw new BizException(ErrorCode.PARAM_INVALID, "商品已下架 skuId=" + id);
                }
                result.put(id, p.getPrice());
            }
        }
        return result;
    }

    /**
     * 主动失效某个 skuId 的价格缓存。价格变更时调用。
     */
    public void invalidate(Long skuId) {
        cache.invalidate(CACHE_KEY_PREFIX + skuId);
        log.info("失效商品价格缓存 skuId={}", skuId);
    }

    /**
     * 变更商品价格：同事务更新 DB，事务提交后发 Pulsar 事件广播失效所有节点缓存。
     *
     * <p>本节点失效通过事件回调完成（{@link SkuPriceChangedListener} 收到消息后调用 {@link #invalidate}），
     * 保证本节点与其它节点处理路径一致。
     *
     * @throws BizException 商品不存在
     */
    @Transactional(rollbackFor = Exception.class)
    public void changePrice(Long skuId, BigDecimal newPrice) {
        if (newPrice == null || newPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new BizException(ErrorCode.PARAM_INVALID, "价格非法 skuId=" + skuId + " price=" + newPrice);
        }
        SkuPrice existing = skuPriceMapper.selectById(skuId);
        if (existing == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "商品不存在 skuId=" + skuId);
        }
        skuPriceMapper.update(null,
                new LambdaUpdateWrapper<SkuPrice>()
                        .eq(SkuPrice::getSkuId, skuId)
                        .set(SkuPrice::getPrice, newPrice));
        log.info("商品价格变更落库 skuId={} oldPrice={} newPrice={}",
                skuId, existing.getPrice(), newPrice);
        // 事务提交后广播；发送失败不影响 DB 已落库的价格，缓存最迟 TTL 后自然失效
        changedProducer.send(skuId, newPrice);
    }
}
