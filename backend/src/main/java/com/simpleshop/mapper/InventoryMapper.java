package com.simpleshop.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simpleshop.entity.Inventory;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface InventoryMapper extends BaseMapper<Inventory> {

    @Select("SELECT * FROM inventories WHERE sku_id = #{skuId} FOR UPDATE")
    Inventory lockBySkuId(@Param("skuId") Long skuId);

    @Select("SELECT * FROM inventories WHERE sku_id = #{skuId}")
    Inventory selectBySkuId(@Param("skuId") Long skuId);

    @Update("UPDATE inventories SET stock = #{stock}, version = version + 1 WHERE sku_id = #{skuId}")
    int updateStock(@Param("skuId") Long skuId, @Param("stock") int stock);
}
