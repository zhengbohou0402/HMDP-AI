package com.hmdp.ai.tools;

import cn.hutool.json.JSONUtil;
import com.hmdp.ai.support.AiContext;
import com.hmdp.dto.Result;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.Voucher;
import com.hmdp.service.IVoucherOrderService;
import com.hmdp.service.IVoucherService;
import com.hmdp.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 优惠券类工具：运营发券（写）+ 用户秒杀下单（写）。
 * <p>
 * 秒杀工具直接复用原项目 {@link IVoucherOrderService#seckillVoucher(Long)}
 * （Lua 原子校验 + Redis Stream 异步下单 + Redisson 分布式锁），AI 层只负责把自然语言参数传进来。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VoucherAiTools {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final IVoucherService voucherService;
    private final IVoucherOrderService voucherOrderService;

    @Tool(description = "查询某店铺的优惠券列表（普通券 + 秒杀券，含面额、门槛、库存、有效期）")
    public String listShopVouchers(@ToolParam(description = "店铺 id") Long shopId) {
        AiContext.markToolInvoked();
        Result result = voucherService.queryVoucherOfShop(shopId);
        return JSONUtil.toJsonStr(result);
    }

    @Tool(description = "用户秒杀抢购一张秒杀券并生成订单。需要当前登录用户 id；返回订单 id 或失败原因（库存不足、重复下单）")
    public String seckillVoucher(@ToolParam(description = "秒杀券 id（优惠券 id）") Long voucherId) {
        AiContext.markToolInvoked();
        Long userId = AiContext.getUserId();
        if (userId == null) {
            return JSONUtil.toJsonStr(Result.fail("未登录，无法参与秒杀：请在请求里提供 userId"));
        }
        UserDTO user = new UserDTO();
        user.setId(userId);
        user.setNickName("ai_user");
        UserHolder.saveUser(user);
        try {
            Result result = voucherOrderService.seckillVoucher(voucherId);
            return JSONUtil.toJsonStr(result);
        } finally {
            UserHolder.removeUser();
        }
    }

    @Tool(description = "商家运营创建一张秒杀券（写操作）。payValue/actualValue 单位为分；时间格式 yyyy-MM-dd HH:mm:ss")
    public String createSeckillVoucher(@ToolParam(description = "店铺 id") Long shopId,
                                       @ToolParam(description = "券标题，如「100元代金券」") String title,
                                       @ToolParam(description = "副标题，如「周一到周五可用」", required = false) String subTitle,
                                       @ToolParam(description = "使用规则", required = false) String rules,
                                       @ToolParam(description = "支付金额（分），如 8000 表示 80 元") Long payValue,
                                       @ToolParam(description = "抵扣金额（分），如 10000 表示 100 元") Long actualValue,
                                       @ToolParam(description = "秒杀库存张数") Integer stock,
                                       @ToolParam(description = "开抢时间 yyyy-MM-dd HH:mm:ss") String beginTime,
                                       @ToolParam(description = "结束时间 yyyy-MM-dd HH:mm:ss") String endTime) {
        AiContext.markToolInvoked();
        try {
            Voucher voucher = new Voucher();
            voucher.setShopId(shopId);
            voucher.setTitle(title);
            voucher.setSubTitle(subTitle);
            voucher.setRules(rules);
            voucher.setPayValue(payValue);
            voucher.setActualValue(actualValue);
            voucher.setType(1);   // 1 = 秒杀券
            voucher.setStatus(1); // 1 = 上架
            voucher.setStock(stock);
            voucher.setBeginTime(LocalDateTime.parse(beginTime, TIME_FMT));
            voucher.setEndTime(LocalDateTime.parse(endTime, TIME_FMT));
            voucherService.addSeckillVoucher(voucher);
            return JSONUtil.toJsonStr(Result.ok(voucher.getId()));
        } catch (Exception e) {
            log.error("AI 创建秒杀券失败", e);
            return JSONUtil.toJsonStr(Result.fail("创建秒杀券失败：" + e.getMessage()));
        }
    }
}
