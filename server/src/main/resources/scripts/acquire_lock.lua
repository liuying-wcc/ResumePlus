-- 原子抢占缓存重建互斥锁：仅在键不存在时写入持有者 token 并设置毫秒级 TTL。
-- 返回 1 表示抢锁成功，0 表示锁已被其他线程持有。
if redis.call('SET', KEYS[1], ARGV[1], 'NX', 'PX', tonumber(ARGV[2])) then
    return 1
end
return 0
