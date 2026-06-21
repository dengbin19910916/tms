package io.xxx.tms.order.price;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class SkuPriceChangedListenerTest {

    @Mock SkuPriceService skuPriceService;

    @InjectMocks SkuPriceChangedListener listener;

    @Test
    void 收到价格变更事件_调用invalidate() {
        SkuPriceChangedMessage msg = new SkuPriceChangedMessage(
                1001L, new BigDecimal("3999.00"), LocalDateTime.now());

        listener.onMessage(msg);

        verify(skuPriceService, times(1)).invalidate(1001L);
    }

    @Test
    void 收到多个事件_逐个失效() {
        listener.onMessage(new SkuPriceChangedMessage(1001L, new BigDecimal("1.00"), LocalDateTime.now()));
        listener.onMessage(new SkuPriceChangedMessage(1002L, new BigDecimal("2.00"), LocalDateTime.now()));
        listener.onMessage(new SkuPriceChangedMessage(1003L, new BigDecimal("3.00"), LocalDateTime.now()));

        verify(skuPriceService, times(1)).invalidate(1001L);
        verify(skuPriceService, times(1)).invalidate(1002L);
        verify(skuPriceService, times(1)).invalidate(1003L);
    }
}
