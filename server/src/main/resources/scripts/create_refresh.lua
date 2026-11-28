-- KEYS：会话、用户会话集合。ARGV：用户 ID、Refresh Token ID、剩余毫秒。
-- 与 Java JSON 序列化一致：字符串值和 Set 成员均为 JSON 字符串。
local ttl = tonumber(ARGV[3])
redis.call('SET', KEYS[1], cjson.encode(ARGV[1]), 'PX', ttl)
redis.call('SADD', KEYS[2], cjson.encode(ARGV[2]))
if redis.call('PTTL', KEYS[2]) < ttl then
    redis.call('PEXPIRE', KEYS[2], ttl)
end
return 1
