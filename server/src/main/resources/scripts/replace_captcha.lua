-- 答案使用 JSON 字符串，与 RedisTemplate 和 consume_captcha.lua 保持一致。
redis.call('SET', KEYS[1], cjson.encode(ARGV[1]), 'PX', ARGV[2])
if KEYS[2] and KEYS[2] ~= KEYS[1] then
    redis.call('DEL', KEYS[2])
end
return 1
