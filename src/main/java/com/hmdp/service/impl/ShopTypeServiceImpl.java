package com.hmdp.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.hmdp.dto.Result;
import com.hmdp.entity.ShopType;
import com.hmdp.mapper.ShopTypeMapper;
import com.hmdp.service.IShopTypeService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
public class ShopTypeServiceImpl extends ServiceImpl<ShopTypeMapper, ShopType> implements IShopTypeService {

    private final StringRedisTemplate stringRedisTemplate;

    public ShopTypeServiceImpl(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    @Override
    public Result queryShopType() {
        //Get data from Redis
        String shopTypeJson = stringRedisTemplate.opsForValue().get("CACHE_SHOP_TYPE_LIST_KEY");

        //Check if data exists in Redis
        if(StrUtil.isNotBlank(shopTypeJson)){
            List<ShopType> shopTypeList = JSONUtil.toList(shopTypeJson, ShopType.class);
            return Result.ok(shopTypeList);
        }

        //Query from Mysql
            List<ShopType> shopTypes = query().orderByAsc("sort").list();

        if(shopTypes == null){
            return Result.fail("category not exists");
        }
        stringRedisTemplate.opsForValue().set("CACHE_SHOP_TYPE_LIST_KEY", JSONUtil.toJsonStr(shopTypes));
        
        return Result.ok(shopTypes);
    }
}
