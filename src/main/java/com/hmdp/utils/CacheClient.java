package com.hmdp.utils;

import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.google.common.hash.BloomFilter;
import com.google.common.hash.Funnels;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static com.hmdp.utils.RedisConstants.*;

@Slf4j
@Component
public class CacheClient {
    private final BloomFilter<String> bloomFilter = BloomFilter.create(
            Funnels.stringFunnel(StandardCharsets.UTF_8),
            1000000, // 预计元素数量
            0.01 // 误判率 1%
    );
    private static final ExecutorService CACHE_REBUILD_EXECUTOR = Executors.newFixedThreadPool(10);
    private final StringRedisTemplate stringRedisTemplate;

    public CacheClient(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    public void addBloomFilter(String id) {
        bloomFilter.put(id);
    }

    public void set(String key, Object value, Long time, TimeUnit timeUnit) {
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(value), time, timeUnit);
    }

    public void setWithLogicalExpire(String key, Object value, Long time, TimeUnit timeUnit) {
        RedisData redisData = new RedisData();
        redisData.setData(value);
        redisData.setExpireTime(LocalDateTime.now().plusSeconds(timeUnit.toSeconds(time)));
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(redisData));
    }

    /**
     * 专门用于复习：带随机 TTL 的 set 方法，防止缓存雪崩
     */
    public void setWithRandomTtl(String key, Object value, Long time, TimeUnit timeUnit) {
        // 防止缓存雪崩：将传入的时间转换为秒，并加上 1~60 秒的随机抖动时间
        long timeoutSeconds = timeUnit.toSeconds(time) + cn.hutool.core.util.RandomUtil.randomInt(1, 60);
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(value), timeoutSeconds, TimeUnit.SECONDS);
    }

    /**
     * 专门用于复习：带随机 TTL 的缓存穿透兜底方案，防止缓存雪崩
     */
    public <R, ID> R queryWithPassThroughAndRandomTtl(
            String keyPrefix, ID id, Class<R> type, Function<ID, R> dbFallback, Long time,
            TimeUnit unit) {
        String key = keyPrefix + id;
        String json = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isNotBlank(json)) {
            return JSONUtil.toBean(json, type);
        }
        if (json != null) {
            return null;
        }
        R r = dbFallback.apply(id);
        if (r == null) {
            // 防止缓存雪崩：空值的缓存时间也加上随机秒数
            long nullTimeoutSeconds = TimeUnit.MINUTES.toSeconds(CACHE_NULL_TTL) + cn.hutool.core.util.RandomUtil.randomInt(1, 60);
            stringRedisTemplate.opsForValue().set(key, "", nullTimeoutSeconds, TimeUnit.SECONDS);
            return null;
        }
        // 调用带随机 TTL 的 set 方法
        this.setWithRandomTtl(key, r, time, unit);
        return r;
    }

    // PassThrough
    public <R, ID> R queryWithPassThrough(
            String keyPrefix, ID id, Class<R> type, Function<ID, R> dbFallback, Long time,
            TimeUnit unit) {
        // Get shop cache from Redis
        String key = keyPrefix + id;
        String json = stringRedisTemplate.opsForValue().get(key);
        // Check if data exists
        if (StrUtil.isNotBlank(json)) {
            return JSONUtil.toBean(json, type);
        }
        if (json != null) {
            return null;
        }
        R r = dbFallback.apply(id);
        if (r == null) {
            stringRedisTemplate.opsForValue().set(key, "", CACHE_NULL_TTL, TimeUnit.MINUTES);
            return null;
        }
        // Shop exists, then store info into Redis
        this.set(key, r, time, unit);
        return r;
    }

    // 布隆过滤器避免缓存穿透
    public <R, ID> R queryWithBloom(
            String keyPrefix, ID id, Class<R> type,
            Function<ID, R> dbFallback, Long time, TimeUnit unit) {
        String idStr = String.valueOf(id); // Long -> String
        // 先检查布隆过滤器
        if (!bloomFilter.mightContain(idStr)) {
            return null;
        }
        // 继续原来的缓存穿透逻辑
        return this.queryWithPassThrough(keyPrefix, id, type, dbFallback, time, unit);
    }

    // LogicalExpire
    public <R, ID> R queryWithLogicalExpire(
            String keyPrefix, ID id, Class<R> type, Function<ID, R> dbFallback,
            Long time, TimeUnit unit) {
        // Get shop cache from Redis
        String key = keyPrefix + id;
        String json = stringRedisTemplate.opsForValue().get(key);
        // Check if data exists
        if (StrUtil.isBlank(json)) {
            return null;
        }
        // Hit, deserialize the JSON into an object.
        RedisData redisData = JSONUtil.toBean(json, RedisData.class);
        JSONObject data = (JSONObject) redisData.getData();
        R r = JSONUtil.toBean(data, type);
        LocalDateTime expireTime = redisData.getExpireTime();
        if (expireTime.isAfter(LocalDateTime.now())) {
            return r;
        }
        String lockKey = LOCK_SHOP_KEY + id;
        boolean isLock = tryLock(lockKey);
        if (isLock) {
            try {
                CACHE_REBUILD_EXECUTOR.submit(() -> {
                    try {
                        R newR = dbFallback.apply((id));
                        this.setWithLogicalExpire(key, newR, time, unit);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    } finally {
                        unlock(lockKey);
                    }
                });
            } catch (Exception e) {
                unlock(lockKey);
                throw new RuntimeException(e);
            }
        }
        return r;
    }

    // Query With Mutex
    public <R, ID> R queryWithMutex(
            String keyPrefix, ID id, Class<R> type,
            Function<ID, R> dbFallback, Long time, TimeUnit unit) {
        // Get shop cache from Redis
        String key = keyPrefix + id;
        String shopJson = stringRedisTemplate.opsForValue().get(key);
        // Check if data exists
        if (StrUtil.isNotBlank(shopJson)) {
            return JSONUtil.toBean(shopJson, type);
        }
        if (shopJson != null) {
            return null;
        }
        // Rebuild cache
        // Get mutex Lock
        String lockKey = LOCK_SHOP_KEY + id;
        R r = null;
        try {
            while (!tryLock(lockKey)) {
                Thread.sleep(50);
                // 重新查一次缓存
                shopJson = stringRedisTemplate.opsForValue().get(key);
                if (StrUtil.isNotBlank(shopJson)) {
                    return JSONUtil.toBean(shopJson, type);
                }
                if (shopJson != null) {
                    return null;
                }
            }
            r = dbFallback.apply(id);
            if (r == null) {
                stringRedisTemplate.opsForValue().set(key, "",
                        CACHE_NULL_TTL, TimeUnit.MINUTES);
                return null;
            }
            // Shop exists, then store info into Redis
            this.set(key, r, time, unit);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } finally {
            // Release MutexLock
            unlock(lockKey);
        }
        return r;
    }

    private boolean tryLock(String key) {
        Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(key, "1", 10, TimeUnit.SECONDS);
        return BooleanUtil.isTrue(flag);
    }

    private void unlock(String key) {
        stringRedisTemplate.delete(key);
    }
}
