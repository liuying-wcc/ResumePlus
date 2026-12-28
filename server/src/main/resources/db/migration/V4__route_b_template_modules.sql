-- =====================================================================
-- V4: 路线 B 简历模板九大标准模块配置对齐
--   - 统一九大标准模块 + 自定义模块顺序（含 9=个人总结, 10=实习经历, 11=开源贡献）
--   - 校园类模板（academic / sky-campus）采用 [3, 9, 10, 4, 11, 2, 5, 8, 6]
--   - 其余模板统一采用 [9, 3, 2, 10, 4, 11, 5, 8, 6]
--   - 统一 regions.sidebar = []（侧栏仅承载个人信息），并移除已废弃的 $.skillStyle
-- =====================================================================

UPDATE template
SET config_json = JSON_SET(
        JSON_REMOVE(config_json, '$.skillStyle'),
        '$.sectionOrder', CAST('[3, 9, 10, 4, 11, 2, 5, 8, 6]' AS JSON),
        '$.regions', CAST('{"sidebar": [], "main": [3, 9, 10, 4, 11, 2, 5, 8, 6]}' AS JSON)
    ),
    update_time = NOW()
WHERE is_deleted = 0
  AND JSON_UNQUOTE(JSON_EXTRACT(config_json, '$.templateKey')) IN ('academic', 'sky-campus');

UPDATE template
SET config_json = JSON_SET(
        JSON_REMOVE(config_json, '$.skillStyle'),
        '$.sectionOrder', CAST('[9, 3, 2, 10, 4, 11, 5, 8, 6]' AS JSON),
        '$.regions', CAST('{"sidebar": [], "main": [9, 3, 2, 10, 4, 11, 5, 8, 6]}' AS JSON)
    ),
    update_time = NOW()
WHERE is_deleted = 0
  AND (
      JSON_EXTRACT(config_json, '$.templateKey') IS NULL
      OR JSON_UNQUOTE(JSON_EXTRACT(config_json, '$.templateKey')) NOT IN ('academic', 'sky-campus')
  );
