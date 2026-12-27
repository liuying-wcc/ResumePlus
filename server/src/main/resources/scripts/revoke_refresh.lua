if ARGV[3] ~= 'resumeplus:auth:refresh-token:' then return redis.error_reply('invalid key prefix') end
-- 登出与轮换互斥执行；若旧 token 已轮换，同时注销其后继会话。
-- 会话集合是有效性依据，删除成员后宽限缓存也无法恢复该会话。
redis.call('DEL', KEYS[1])
redis.call('SREM', KEYS[3], cjson.encode(ARGV[1]))
local cached = redis.call('GET', KEYS[2])
redis.call('DEL', KEYS[2])
if cached then
    local ok, pair = pcall(cjson.decode, cached)
    if ok and type(pair) == 'table' and pair.userId == ARGV[2] then
        redis.call('DEL', ARGV[3] .. pair.refreshTokenId)
        redis.call('SREM', KEYS[3], cjson.encode(pair.refreshTokenId))
        return pair.accessToken
    end
end
return ''
