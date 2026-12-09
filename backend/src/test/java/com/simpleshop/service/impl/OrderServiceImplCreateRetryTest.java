package com.simpleshop.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.simpleshop.entity.Inventory;
import com.simpleshop.entity.Order;
import com.simpleshop.entity.Product;
import com.simpleshop.entity.ProductSku;
import com.simpleshop.entity.UserAddress;
import com.simpleshop.mapper.CartItemMapper;
import com.simpleshop.mapper.InventoryMapper;
import com.simpleshop.mapper.OrderItemMapper;
import com.simpleshop.mapper.OrderMapper;
import com.simpleshop.mapper.ProductMapper;
import com.simpleshop.mapper.ProductSkuMapper;
import com.simpleshop.mapper.ShopSettingMapper;
import com.simpleshop.mapper.UserAddressMapper;
import com.simpleshop.service.InventoryService;
import com.simpleshop.service.OrderService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceImplCreateRetryTest {

    @Mock
    private OrderMapper orderMapper;

    @Mock
    private OrderItemMapper orderItemMapper;

    @Mock
    private ProductMapper productMapper;

    @Mock
    private ProductSkuMapper productSkuMapper;

    @Mock
    private InventoryMapper inventoryMapper;

    @Mock
    private CartItemMapper cartItemMapper;

    @Mock
    private InventoryService inventoryService;

    @Mock
    private UserAddressMapper addressMapper;

    @Mock
    private ShopSettingMapper settingMapper;

    @Mock
    private ObjectMapper objectMapper;

    @Mock
    private TransactionTemplate transactionTemplate;

    @InjectMocks
    private OrderServiceImpl orderService;

    @Test
    void createRetriesWithNewOrderNoWhenOrderNoConflicts() {
        stubBasics();
        AtomicInteger insertAttempts = new AtomicInteger();
        when(orderMapper.insert(any(Order.class))).thenAnswer(invocation -> {
            if (insertAttempts.incrementAndGet() == 1) {
                throw new DuplicateKeyException(
                        "Duplicate entry '20261209000000AAAAAA' for key 'orders.uk_order_no'");
            }
            Order order = invocation.getArgument(0);
            order.setId(500L);
            return 1;
        });

        OrderServiceImpl service = spy(orderService);
        doReturn("20261209000000AAAAAA").doReturn("20261209000000BBBBBB")
                .when(service).generateOrderNo();

        String orderNo = service.create(7L, createRequest());

        assertEquals("20261209000000BBBBBB", orderNo);
        verify(orderMapper, times(2)).insert(any(Order.class));
        verify(inventoryService, times(1)).deduct(eq(39L), eq(1), eq("20261209000000BBBBBB"));
    }

    @Test
    void createRethrowsOtherDuplicateKeyWithoutRetry() {
        stubBasics();
        when(orderMapper.insert(any(Order.class)))
                .thenThrow(new DuplicateKeyException(
                        "Duplicate entry 'x' for key 'uk_inventory_log_biz'"));

        OrderServiceImpl service = spy(orderService);
        doReturn("20261209000000AAAAAA").when(service).generateOrderNo();

        assertThrows(DuplicateKeyException.class, () -> service.create(7L, createRequest()));
        verify(orderMapper, times(1)).insert(any(Order.class));
    }

    private void stubBasics() {
        ProductSku sku = new ProductSku();
        sku.setId(39L);
        sku.setProductId(100L);
        sku.setPrice(new BigDecimal("68.00"));
        sku.setSpecText("中度烘焙");
        sku.setStatus(1);
        Product product = new Product();
        product.setId(100L);
        product.setName("测试咖啡豆");
        product.setCoverImage("");
        product.setStatus(1);
        Inventory inventory = new Inventory();
        inventory.setSkuId(39L);
        inventory.setStock(10);
        UserAddress address = new UserAddress();
        address.setId(9L);
        address.setUserId(7L);
        address.setReceiverName("张三");
        address.setReceiverPhone("13700000000");
        address.setDetail("科技园 1 号");

        when(productSkuMapper.selectById(39L)).thenReturn(sku);
        when(productMapper.selectById(100L)).thenReturn(product);
        when(inventoryMapper.selectBySkuId(39L)).thenReturn(inventory);
        when(addressMapper.selectById(9L)).thenReturn(address);
        // 事务模板直接用真实回调，验证「事务外重试、事务内写库」的结构
        doAnswer(invocation -> {
            Consumer<TransactionStatus> action = invocation.getArgument(0);
            action.accept(null);
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());
    }

    private OrderService.CreateRequest createRequest() {
        OrderService.CreateRequest request = new OrderService.CreateRequest();
        request.setAddressId(9L);
        OrderService.Item item = new OrderService.Item();
        item.setSkuId(39L);
        item.setQuantity(1);
        request.setItems(List.of(item));
        return request;
    }
}
