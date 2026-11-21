-- KEYS: 旧会话、旧 token 的轮换结果、新会话、用户会话集合。
-- ARGV: userId、新 jti、access、refresh、剩余毫秒、宽限毫秒、旧 jti、当前毫秒。
local cached = redis.call('GET', KEYS[2])
if cached then
    local ok, pair = pcall(cjson.decode, cached)
    if ok and type(pair) == 'table' and pair[1] == ARGV[1]
        and tonumber(pair[5]) > tonumber(ARGV[8])
        and redis.call('SISMEMBER', KEYS[4], pair[2]) == 1 then
        return {pair[3], pair[4]}
    end
    return nil
end

if redis.call('GET', KEYS[1]) ~= ARGV[1]
    or redis.call('SISMEMBER', KEYS[4], ARGV[7]) ~= 1 then
    return nil
end

local ttl = tonumber(ARGV[5])
redis.call('SET', KEYS[3], ARGV[1], 'PX', ttl)
redis.call('SADD', KEYS[4], ARGV[2])
if redis.call('PTTL', KEYS[4]) < ttl then
    redis.call('PEXPIRE', KEYS[4], ttl)
end
local pair = cjson.encode({ARGV[1], ARGV[2], ARGV[3], ARGV[4], tonumber(ARGV[8]) + ttl})
redis.call('SET', KEYS[2], pair, 'PX', math.min(ttl, tonumber(ARGV[6])))
redis.call('DEL', KEYS[1])
redis.call('SREM', KEYS[4], ARGV[7])
return {ARGV[3], ARGV[4]}
