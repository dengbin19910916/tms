package io.xxx.tms.order.price;

import io.xxx.tms.common.api.ApiResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

/**
 * 商品价格管理接口。
 *
 * <p>当前仅提供价格变更接口，供运营后台或外部系统调用。变更后会触发缓存失效广播。
 */
@RestController
@RequestMapping("/api/skus")
@RequiredArgsConstructor
@Validated
public class SkuPriceController {

    private final SkuPriceService skuPriceService;

    @PostMapping("/{skuId}/price")
    public ApiResult<Void> changePrice(@PathVariable Long skuId,
                                       @Valid @RequestBody ChangePriceRequest request) {
        skuPriceService.changePrice(skuId, request.getNewPrice());
        return ApiResult.success(null);
    }

    public static class ChangePriceRequest {

        @NotNull
        @DecimalMin("0.00")
        private BigDecimal newPrice;

        public BigDecimal getNewPrice() {
            return newPrice;
        }

        public void setNewPrice(BigDecimal newPrice) {
            this.newPrice = newPrice;
        }
    }
}
