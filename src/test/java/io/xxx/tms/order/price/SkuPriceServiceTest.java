package io.xxx.tms.order.price;

import io.xxx.tms.common.exception.BizException;
import io.xxx.tms.order.entity.SkuPrice;
import io.xxx.tms.order.mapper.SkuPriceMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SkuPriceServiceTest {

    @Mock SkuPriceMapper skuPriceMapper;
    @Mock SkuPriceChangedProducer changedProducer;

    @InjectMocks SkuPriceService service;

    @BeforeEach
    void initCache() {
        service.initCache();
    }

    @Test
    void 缓存miss_回源DB_写入缓存_后续命中不再查DB() {
        SkuPrice p = new SkuPrice();
        p.setSkuId(1001L);
        p.setPrice(new BigDecimal("4999.00"));
        p.setStatus(1);
        when(skuPriceMapper.selectList(any())).thenReturn(List.of(p));

        // 第一次：miss → 查 DB
        var r1 = service.getPricesBySkuIds(Set.of(1001L));
        assertThat(r1).containsEntry(1001L, new BigDecimal("4999.00"));
        verify(skuPriceMapper, times(1)).selectList(any());

        // 第二次：应命中缓存，不再查 DB
        var r2 = service.getPricesBySkuIds(Set.of(1001L));
        assertThat(r2).containsEntry(1001L, new BigDecimal("4999.00"));
        verify(skuPriceMapper, times(1)).selectList(any()); // 仍然是 1 次
    }

    @Test
    void 商品不存在_抛异常() {
        when(skuPriceMapper.selectList(any())).thenReturn(List.of());

        assertThatThrownBy(() -> service.getPricesBySkuIds(Set.of(9999L)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("商品不存在 skuId=9999");
    }

    @Test
    void 商品已下架_抛异常() {
        SkuPrice p = new SkuPrice();
        p.setSkuId(1002L);
        p.setPrice(new BigDecimal("9.00"));
        p.setStatus(0); // 下架
        when(skuPriceMapper.selectList(any())).thenReturn(List.of(p));

        assertThatThrownBy(() -> service.getPricesBySkuIds(Set.of(1002L)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("商品已下架 skuId=1002");
    }

    @Test
    void invalidate后_下次查询重新回源DB() {
        SkuPrice p = new SkuPrice();
        p.setSkuId(1001L);
        p.setPrice(new BigDecimal("4999.00"));
        p.setStatus(1);
        when(skuPriceMapper.selectList(any())).thenReturn(List.of(p));

        service.getPricesBySkuIds(Set.of(1001L));
        service.invalidate(1001L);
        service.getPricesBySkuIds(Set.of(1001L));

        // 失效后应再查一次 DB
        verify(skuPriceMapper, times(2)).selectList(any());
    }

    @Test
    void 部分命中部分miss_仅查miss部分() {
        // 预热 1001
        SkuPrice p1 = new SkuPrice();
        p1.setSkuId(1001L);
        p1.setPrice(new BigDecimal("10.00"));
        p1.setStatus(1);
        when(skuPriceMapper.selectList(any())).thenReturn(List.of(p1));
        service.getPricesBySkuIds(Set.of(1001L));

        // 再查 1001 + 1002，1002 miss
        SkuPrice p2 = new SkuPrice();
        p2.setSkuId(1002L);
        p2.setPrice(new BigDecimal("20.00"));
        p2.setStatus(1);
        when(skuPriceMapper.selectList(any())).thenReturn(List.of(p2));

        var r = service.getPricesBySkuIds(Set.of(1001L, 1002L));
        assertThat(r).hasSize(2)
                .containsEntry(1001L, new BigDecimal("10.00"))
                .containsEntry(1002L, new BigDecimal("20.00"));

        // DB 共查 2 次（第一次预热 + 第二次查 1002）
        verify(skuPriceMapper, times(2)).selectList(any());
    }

    @Test
    void 空集合_直接返回空Map_不查DB() {
        var r = service.getPricesBySkuIds(Set.of());
        assertThat(r).isEmpty();
        verify(skuPriceMapper, never()).selectList(any());
    }

    @Test
    void changePrice_商品存在_更新DB并发事件() {
        SkuPrice existing = new SkuPrice();
        existing.setSkuId(1001L);
        existing.setPrice(new BigDecimal("4999.00"));
        existing.setStatus(1);
        when(skuPriceMapper.selectById(1001L)).thenReturn(existing);

        service.changePrice(1001L, new BigDecimal("3999.00"));

        verify(skuPriceMapper, times(1)).update(any(), any());
        verify(changedProducer, times(1)).send(eq(1001L), eq(new BigDecimal("3999.00")));
    }

    @Test
    void changePrice_商品不存在_抛异常_不发事件() {
        when(skuPriceMapper.selectById(9999L)).thenReturn(null);

        assertThatThrownBy(() -> service.changePrice(9999L, new BigDecimal("1.00")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("商品不存在 skuId=9999");

        verify(skuPriceMapper, never()).update(any(), any());
        verify(changedProducer, never()).send(any(), any());
    }

    @Test
    void changePrice_价格为负_抛异常_不查DB不发事件() {
        assertThatThrownBy(() -> service.changePrice(1001L, new BigDecimal("-1.00")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("价格非法");

        verify(skuPriceMapper, never()).selectById(any());
        verify(skuPriceMapper, never()).update(any(), any());
        verify(changedProducer, never()).send(any(), any());
    }
}
