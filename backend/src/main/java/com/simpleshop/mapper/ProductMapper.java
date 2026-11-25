package com.simpleshop.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simpleshop.entity.Product;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ProductMapper extends BaseMapper<Product> {

    @Update("UPDATE products SET stock = stock - #{qty} "
            + "WHERE id = #{id} AND stock >= #{qty} AND status = 1 AND deleted = 0")
    int deductStock(@Param("id") Long id, @Param("qty") int qty);

    @Update("UPDATE products SET stock = stock + #{qty} WHERE id = #{id} AND deleted = 0")
    int restoreStock(@Param("id") Long id, @Param("qty") int qty);

    @Update("UPDATE products SET sales = sales + #{qty} WHERE id = #{id} AND deleted = 0")
    int increaseSales(@Param("id") Long id, @Param("qty") int qty);
}
