# Redis 项目轻量审计报告

> 项目：hm-dianping（黑马点评 Demo）
> 审计范围：Redis 配置、缓存工具、分布式锁、秒杀、登录 Token、Feed/关注/签到等 Redis 相关业务代码
> 结论：作为 Demo 项目整体可用，但有几处**确定会运行时报错**的 bug 和若干工程化隐患，建议顺手修一下。

---

## 一、必改项（不修改会报错或功能异常）

| # | 问题 | 位置 | 影响 | 建议修复 |
|---|------|------|------|----------|
| 1 | **Redisson 配置对象未生效** | `config/RedissonConfig.java` | 虽然默认连到 `127.0.0.1:6379` 看似能跑，但 `config.useSingleServer()` 的整段配置都被 `Redisson.create()` 空参调用忽略了 | 改为 `return Redisson.create(config);` |
| 2 | **Lua 解锁脚本变量名错误** | `resources/Update.lua` | `KEY[1]` 应为 `KEYS[1]`，执行 unlock 脚本会直接抛 `ERR Error compiling script` | 改为 `KEYS[1]` |
| 3 | **SimpleRedisLock 加载的 Lua 文件名大小写不匹配** | `utils/SimpleRedisLock.java` | 代码加载 `update.lua`，实际文件名为 `Update.lua`。Windows 本地可能不区分大小写，Linux 部署必挂 | 统一文件名（推荐全小写 `unlock.lua`）并同步修改 `setLocation` |
| 4 | **ShopType 缓存 key 写死成字符串** | `service/impl/ShopTypeServiceImpl.java` | 实际写入/读取的 key 是字面量 `"CACHE_SHOP_TYPE_LIST_KEY"`，而不是常量 `CACHE_SHOP_TYPE_LIST_KEY`，且**没有设置 TTL** | 使用常量并加合理过期时间 |
| 5 | **CacheClient 递归自旋锁可能栈溢出** | `utils/CacheClient.java` `queryWithMutex` | 高并发下大量线程递归调用 `queryWithMutex(...)`，最终 `StackOverflowError` | 改为 `while` 循环自旋 |

---

## 二、建议优化项（Demo 可不改，但上线前必须处理）

| # | 问题 | 位置 | 说明 | 建议 |
|---|------|------|------|------|
| 6 | 内存布隆过滤器无法同步 | `utils/CacheClient.java` | `BloomFilter` 是 JVM 内存对象，多实例/新增商铺后无法同步 | 要么用 Redis Bloom/Bitmap 实现，要么初始化后提供重建机制 |
| 7 | 商铺更新存在缓存不一致风险 | `service/impl/ShopServiceImpl.java` | 先更新 DB 再删缓存，删缓存失败则缓存长期脏读 | 加 try/catch + 重试，或用 Canal/MQ 保证最终一致 |
| 8 | 秒杀 Lua 脚本健壮性不足 | `resources/SECKILL_SCRIPT.lua` | 若 `seckill:stock:{voucherId}` 不存在，`tonumber(nil)` 会直接报错；订单 Set 与 Stream 无过期 | 脚本开头判空；给秒杀相关 key 加 TTL |
| 9 | Redisson 锁未设置租约/等待时间 | `service/impl/VoucherOrderServiceImpl.java` | `lock.tryLock()` 无参会阻塞到获取锁，持有锁的线程挂掉后可能长期阻塞 | 使用 `tryLock(waitTime, leaseTime, TimeUnit)` |
| 10 | 异步消费线程可能 NPE | `service/impl/VoucherOrderServiceImpl.java` | `proxy` 字段在 `seckillVoucher` 中赋值，异步 `VoucherOrderHandler` 若先运行会 NPE | 在 `init()` 中初始化代理，或用 ApplicationContextAware 注入 |
| 11 | 登录验证码无频率限制 | `service/impl/UserServiceImpl.java` | 可无限调用 `sendCode` 刷短信/Redis | 增加 60s 内不可重发、单日上限 |
| 12 | Feed/关注/点赞/签到等 key 无过期 | 多处 | `FEED_KEY`、`BLOG_LIKED_KEY`、`follows:`、`sign:` 等均为永久 key | 按业务给 TTL，冷数据定期清理 |
| 13 | 重复类 `RedisData` | `utils/RedisData.java` & `entity/RedisData.java` | 内容完全相同，维护两份容易出错 | 删除一个，统一引用 |
| 14 | 逻辑过期反序列化强转 JSONObject | `utils/CacheClient.java` | `redisData.getData()` 在不同版本可能是 `LinkedHashMap`，强转可能 ClassCastException | 用 `JSONUtil.parseObj(data)` 再转 Bean |
| 15 | 依赖版本管理混乱 | `pom.xml` | Spring Boot 2.3.12 却手动覆盖 `spring-data-redis`、`lettuce`；Redisson 两个依赖版本不一致（3.22.0 vs 3.21.2） | 去掉手动覆盖，让 Spring Boot 管理；Redisson 统一版本 |
| 16 | MySQL 驱动已废弃 | `application.yaml` | `com.mysql.jdbc.Driver` 已废弃，启动会有警告 | 改为 `com.mysql.cj.jdbc.Driver` |
| 17 | 登录 Token 续期存在并发覆盖 | `utils/RefreshTokenInterceptor.java` | 每次请求都 `expire` 续期，高频请求下并发安全但不是最佳实践 | 可用滑动窗口/双 Token，Demo 可忽略 |
| 18 | Geo 分页每次都取前 `end` 条 | `service/impl/ShopServiceImpl.java` | 深分页时越拉越多，性能差 | 大页码时考虑只返回固定距离内前 N 条 |
| 19 | 线程池无优雅关闭 | `utils/CacheClient.java`、`service/impl/VoucherOrderServiceImpl.java` | `@PreDestroy` 未关闭，应用退出可能丢任务 | 加 `@PreDestroy` 关闭线程池 |
| 20 | 缓存空值 TTL 过短 | `utils/RedisConstants.java` | `CACHE_NULL_TTL = 2L` 分钟，恶意穿透流量仍可能较多 | 可延长至 10~30 分钟，并结合布隆过滤器 |

---

## 三、亮点

- 使用了 **StringRedisTemplate** + JSON 序列化，key 可读性好。
- 缓存穿透、击穿、雪崩三类问题都有对应实现（空值、互斥锁、逻辑过期）。
- 秒杀采用 **Lua + Redis Stream** 异步下单，架构思路上是合理的。
- 登录态用 Redis Hash + Token 刷新拦截器，符合常见做法。
- 签到用 Bitmap，Feed/点赞用 Sorted Set，数据结构选型合适。

---

## 四、修复优先级建议

1. **立刻修**：RedissonConfig、Update.lua、SimpleRedisLock 文件名、ShopType key 常量、queryWithMutex 递归。
2. **近期修**：Lua 判空、Redisson 锁超时、代理 NPE、验证码频率限制、RedisData 去重。
3. **上线前修**：缓存一致性、key 过期策略、依赖版本、线程池优雅关闭。
