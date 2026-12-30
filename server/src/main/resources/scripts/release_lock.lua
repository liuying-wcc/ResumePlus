-- 原子安全释放分布式锁：仅当当前值与持有者 token 一致时删除，防止误删他人锁。
if redis.call('GET', KEYS[1]) == ARGV[1] then
    return redis.call('DEL', KEYS[1])
end
return 0
