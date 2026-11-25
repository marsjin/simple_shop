package com.simpleshop.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simpleshop.entity.CartItem;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface CartItemMapper extends BaseMapper<CartItem> {
}
