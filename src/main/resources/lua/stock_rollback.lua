-- 库存回滚（DB 落库失败等异常路径补偿）
-- KEYS   = [stock:goods:{skuId1}, stock:goods:{skuId2}, ...]
-- ARGV   = [qty1, qty2, ...]
-- 返回值：恒为 "OK"
local n = #KEYS
for i = 1, n do
  redis.call('INCRBY', KEYS[i], tonumber(ARGV[i]))
end
return 'OK'
