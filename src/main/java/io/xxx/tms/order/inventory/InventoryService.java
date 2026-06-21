package io.xxx.tms.order.inventory;

import io.xxx.tms.common.exception.BizException;
import io.xxx.tms.common.exception.ErrorCode;
import io.xxx.tms.order.dto.CreateOrderRequest.OrderItemDTO;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryService {

    private static final String STOCK_KEY_PREFIX = "stock:goods:";

    private final StringRedisTemplate redis;

    private DefaultRedisScript<String> deductScript;

    private DefaultRedisScript<String> rollbackScript;

    @PostConstruct
    void initScripts() {
        deductScript = new DefaultRedisScript<>();
        deductScript.setScriptSource(new ResourceScriptSource(new ClassPathResource("lua/stock_deduct.lua")));
        deductScript.setResultType(String.class);

        rollbackScript = new DefaultRedisScript<>();
        rollbackScript.setScriptSource(new ResourceScriptSource(new ClassPathResource("lua/stock_rollback.lua")));
        rollbackScript.setResultType(String.class);
    }

    /**
     * 预扣库存。全有或全无：任一 SKU 库存不足即整体失败，不扣减任何库存。
     *
     * @throws BizException ErrorCode.STOCK_SHORT 库存不足
     */
    public void preDeduct(List<OrderItemDTO> items) {
        List<String> keys = new ArrayList<>(items.size());
        List<String> args = new ArrayList<>(items.size());
        for (OrderItemDTO item : items) {
            keys.add(STOCK_KEY_PREFIX + item.getSkuId());
            args.add(String.valueOf(item.getQuantity()));
        }

        String result = redis.execute(deductScript, keys, args.toArray());
        if (!"OK".equals(result)) {
            log.warn("库存预扣失败 result={} items={}", result, items);
            throw new BizException(ErrorCode.STOCK_SHORT, result);
        }
    }

    /**
     * 回滚库存。用于 DB 落库失败等异常路径的补偿。
     * <p>本方法不抛业务异常：补偿失败仅记日志，由异步对账兜底。
     */
    public void rollback(List<OrderItemDTO> items) {
        try {
            List<String> keys = new ArrayList<>(items.size());
            List<String> args = new ArrayList<>(items.size());
            for (OrderItemDTO item : items) {
                keys.add(STOCK_KEY_PREFIX + item.getSkuId());
                args.add(String.valueOf(item.getQuantity()));
            }
            redis.execute(rollbackScript, keys, args.toArray());
        } catch (Exception e) {
            log.error("库存回滚失败，等待异步对账补偿 items={}", items, e);
        }
    }
}
