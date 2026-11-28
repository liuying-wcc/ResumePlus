-- 计数以 JSON 整数保存；递增和首次设置 TTL 在同一次原子操作中完成。
local count = redis.call('INCR', KEYS[1])
if redis.call('PTTL', KEYS[1]) == -1 then
    redis.call('PEXPIRE', KEYS[1], tonumber(ARGV[1]))
end
return count
