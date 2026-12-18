package com.hmdp.ai;

import com.hmdp.ai.support.AiContext;
import com.hmdp.ai.tools.ShopAiTools;
import com.hmdp.ai.tools.VoucherAiTools;
import com.hmdp.dto.Result;
import com.hmdp.entity.Shop;
import com.hmdp.service.IBlogService;
import com.hmdp.service.IShopService;
import com.hmdp.service.IShopTypeService;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.service.IVoucherService;
import com.hmdp.utils.UserHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * AI 工具层单测（不依赖 Redis/MySQL/网络）：验证 @Tool 注册、参数调用、秒杀工具的用户上下文注入与清理。
 */
class AiToolsTest {

    @AfterEach
    void cleanup() {
        AiContext.clear();
        UserHolder.removeUser();
    }

    @Test
    void toolDefinitionsRegistered() {
        ShopAiTools shopTools = new ShopAiTools(mock(IShopService.class), mock(IShopTypeService.class), mock(IBlogService.class));
        VoucherAiTools voucherTools = new VoucherAiTools(mock(IVoucherService.class), mock(IVoucherOrderService.class));

        ToolCallback[] callbacks = ToolCallbacks.from(shopTools, voucherTools);
        Set<String> names = Arrays.stream(callbacks)
                .map(cb -> cb.getToolDefinition().name())
                .collect(Collectors.toSet());

        System.out.println("registered tools = " + names);
        assertTrue(names.containsAll(Set.of(
                "queryShopById", "queryShopByType", "listShopTypes", "queryHotBlogs", "queryBlogById",
                "listShopVouchers", "seckillVoucher", "createSeckillVoucher")));
        // 每个工具都要有可解析的 JSON Schema
        for (ToolCallback cb : callbacks) {
            assertFalse(cb.getToolDefinition().inputSchema().isBlank(), cb.getToolDefinition().name());
            assertNotNull(cb.getToolDefinition().description());
        }
    }

    @Test
    void queryShopByIdDelegatesToService() {
        IShopService shopService = mock(IShopService.class);
        Shop shop = new Shop();
        shop.setId(1L);
        shop.setName("阿山炭火烤肉");
        when(shopService.queryById(1L)).thenReturn(Result.ok(shop));

        ShopAiTools tools = new ShopAiTools(shopService, mock(IShopTypeService.class), mock(IBlogService.class));
        String json = tools.queryShopById(1L);

        assertTrue(json.contains("\"success\":true"));
        assertTrue(json.contains("阿山炭火烤肉"));
        verify(shopService).queryById(1L);
    }

    @Test
    void seckillToolRequiresUserId() {
        VoucherAiTools tools = new VoucherAiTools(mock(IVoucherService.class), mock(IVoucherOrderService.class));
        AiContext.init(null);

        String json = tools.seckillVoucher(100L);
        assertTrue(json.contains("\"success\":false"));
        assertTrue(json.contains("未登录"));
    }

    @Test
    void seckillToolInjectsUserContextAndCleansUp() {
        IVoucherOrderService orderService = mock(IVoucherOrderService.class);
        when(orderService.seckillVoucher(anyLong())).thenReturn(Result.ok(888L));
        VoucherAiTools tools = new VoucherAiTools(mock(IVoucherService.class), orderService);

        AiContext.init(7L);
        String json = tools.seckillVoucher(100L);

        assertTrue(json.contains("888"));
        verify(orderService).seckillVoucher(100L);
        assertNull(UserHolder.getUser(), "工具执行完必须清理 ThreadLocal 登录态");
    }
}
