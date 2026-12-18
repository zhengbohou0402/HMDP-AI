package com.hmdp.ai.tools;

import cn.hutool.json.JSONUtil;
import com.hmdp.ai.support.AiContext;
import com.hmdp.dto.Result;
import com.hmdp.service.IBlogService;
import com.hmdp.service.IShopService;
import com.hmdp.service.IShopTypeService;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * 导购类工具（只读查询）：供 AI 导购 Copilot 通过 Tool Calling 调用。
 * <p>
 * 全部复用原项目 Service 层（自带 Redis 缓存 / GEO / 分页逻辑），AI 层不重复实现业务。
 */
@Component
@RequiredArgsConstructor
public class ShopAiTools {

    private final IShopService shopService;
    private final IShopTypeService shopTypeService;
    private final IBlogService blogService;

    @Tool(description = "根据店铺 id 查询店铺详细信息：店名、分类、商圈、地址、经纬度、人均消费、销量等")
    public String queryShopById(@ToolParam(description = "店铺 id") Long shopId) {
        AiContext.markToolInvoked();
        Result result = shopService.queryById(shopId);
        return JSONUtil.toJsonStr(result);
    }

    @Tool(description = "按店铺分类分页查询店铺列表；可传经纬度 x/y 按距离由近到远查询附近店铺（单位：度）")
    public String queryShopByType(@ToolParam(description = "店铺分类 id，例如 1 美食、2 ktv、3 丽人") Integer typeId,
                                  @ToolParam(description = "页码，从 1 开始", required = false) Integer current,
                                  @ToolParam(description = "用户所在经度，查附近店铺时传", required = false) Double x,
                                  @ToolParam(description = "用户所在纬度，查附近店铺时传", required = false) Double y) {
        AiContext.markToolInvoked();
        Result result = shopService.queryShopByType(typeId, current == null ? 1 : current, x, y);
        return JSONUtil.toJsonStr(result);
    }

    @Tool(description = "按店名关键字模糊搜索店铺（分页，返回匹配的店铺列表）")
    public String searchShopsByName(@ToolParam(description = "店铺名称关键字，如「蓝蛙」「咖啡」") String name,
                                    @ToolParam(description = "页码，从 1 开始", required = false) Integer current) {
        AiContext.markToolInvoked();
        Result result = shopService.queryShopByName(name, current == null ? 1 : current);
        return JSONUtil.toJsonStr(result);
    }

    @Tool(description = "查询所有店铺分类（id 与名称的对应关系）")
    public String listShopTypes() {
        AiContext.markToolInvoked();
        Result result = shopTypeService.queryShopType();
        return JSONUtil.toJsonStr(result);
    }

    @Tool(description = "分页查询热门探店笔记（按点赞数排序），返回笔记内容、作者、点赞数等")
    public String queryHotBlogs(@ToolParam(description = "页码，从 1 开始", required = false) Integer current) {
        AiContext.markToolInvoked();
        Result result = blogService.queryHotBlog(current == null ? 1 : current);
        return JSONUtil.toJsonStr(result);
    }

    @Tool(description = "根据笔记 id 查询探店笔记详情")
    public String queryBlogById(@ToolParam(description = "笔记 id") Long blogId) {
        AiContext.markToolInvoked();
        Result result = blogService.queryBlogById(blogId);
        return JSONUtil.toJsonStr(result);
    }
}
