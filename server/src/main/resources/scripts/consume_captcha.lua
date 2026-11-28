-- 返回：0 已过期/已消费，-1 不匹配，1 匹配且已消费。答案为 JSON 字符串。
local cached = redis.call('GET', KEYS[1])
if not cached then
    return 0
end
local answer = cjson.decode(cached)
if string.lower(answer) ~= string.lower(ARGV[1]) then
    return -1
end
redis.call('DEL', KEYS[1])
return 1
