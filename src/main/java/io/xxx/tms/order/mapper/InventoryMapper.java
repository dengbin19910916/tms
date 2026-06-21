package io.xxx.tms.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import io.xxx.tms.order.entity.Inventory;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.util.Map;

@Mapper
public interface InventoryMapper extends BaseMapper<Inventory> {

    /**
     * 批量乐观锁扣减 DB 库存。仅当 available >= qty 时扣减，否则该 SKU 跳过。
     *
     * @param deductBySku key = skuId, value = 待扣减量
     * @return 实际更新的行数
     */
    default int reconcileInventory(Map<Long, Integer> deductBySku) {
        int rows = 0;
        for (Map.Entry<Long, Integer> e : deductBySku.entrySet()) {
            rows += updateAvailable(e.getKey(), e.getValue());
        }
        return rows;
    }

    @Update("UPDATE inventory SET available = available - #{qty}, version = version + 1 " +
            "WHERE sku_id = #{skuId} AND available >= #{qty}")
    int updateAvailable(@Param("skuId") Long skuId, @Param("qty") int qty);
}
