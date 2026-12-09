-- 每次校验都消费验证码，包括答案错误。返回：0 已过期/已消费，-1 不匹配，1 匹配。
-- 答案为 JSON 字符串；读取、删除、比较在同一个脚本内原子执行。
local cached = redis.call('GET', KEYS[1])
if not cached then
    return 0
end
redis.call('DEL', KEYS[1])
local answer = cjson.decode(cached)
if string.lower(answer) ~= string.lower(ARGV[1]) then
    return -1
end
return 1
