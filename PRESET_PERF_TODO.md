# 配置预设 + 性能优化（本轮）

## 性能（纯优化，零行为变化）
- [ ] Messages: 静态（无占位符）文案 legacy 字符串缓存（STATIC_LEGACY_CACHE / STATIC_PLAIN_CACHE）
- [ ] ReportViewService.cachedCounts(): 60s TTL 计数缓存（computeCounts）
- [ ] AdminGuiService.openHub / openMisc 改用 cachedCounts()

## 配置预设（一键应用推荐配置）
- [ ] ConfigPresets 注册表（default/lenient/strict/minimal）
- [ ] ConfigEditService.applyPreset(id) 批量校验 + 原子写 + 备份 + 回滚 + 审计
- [ ] ReportDeskHolder.Type.ADMIN_CONFIG_PRESETS + 模板选择页
- [ ] GuiService 路由 + isAdminType
- [ ] AdminGuiService: 分区页「预设」入口卡 + 预设列表页 + 确认流程
- [ ] /reports config preset list/apply/show
- [ ] MessageKeys + 12 语言文件
- [ ] ConfigPresetsTest + YamlDocument 复用验证
- [ ] 构建 ./gradlew test build 全绿
- [ ] CHANGELOG 追加
- [ ] git commit + push
