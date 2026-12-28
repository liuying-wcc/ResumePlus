-- =====================================================================
-- V5: 取消个人设置「简历选项」维护页，删除 sys_dictionary 表
--   - 学历与学习形式为固定领域有限集，统一收口至后端 DegreeEnum / StudyTypeEnum
--   - 经 GET /common/enums/{type} 按需读取并缓存于 Redis（resumeplus:cache:enum:{type}）
--   - 历史备份保留于 Temp/resume_plus_before_V3_20261227.sql
-- =====================================================================

DROP TABLE IF EXISTS sys_dictionary;
