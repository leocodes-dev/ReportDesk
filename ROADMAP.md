# ReportDesk Roadmap

> **图例**（全篇统一，改动时沿用）：
> ✅ 已完成 · 🔧 进行中/半成品 · ⚠️ 不合理（建议删除或降级） · ⏸ 暂缓 · ⬜ 未开始
> 每次修订 ROADMAP 时，把对应条目前缀替换为最新状态；已核实完成的条目标 ✅ 并注明证据位置。

## v1.1.0

主题：在 v1.0.0 的完整举报工作流之上，补齐"多人协作、可观测性、数据深度"三块，并修复已确认的缺陷。保持向后兼容——`reports.json` 的既有记录可无损加载。

已完成（不在本路线图中）：性能优化（快照/WAL/异步存储）、玩家举报历史（命令 + GUI）、12 种语言、管理 GUI 全面重构（队列/详情/判定/确认/其它工具页）、智能优先级（smart-priority，默认关）、Webhook 测试发送按钮。

> 开发顺序建议：先 P0（数据预埋与已确认缺陷），再 P1（协作与观测），最后 P2（体验与扩展，按需求选做）。每个里程碑结束跑一次 `./gradlew clean test build` 全绿再提交。
>
> 本路线图为 2026-11 逐条核对代码后的修订版：已做的标注「已完成」，有误/无必要的条目已删除并汇总在文末「已删除/调整项」表。

---

## P0 · 数据预埋与已确认缺陷

### 1. 举报记录字段预埋 ✅
- 目标：为后续功能预埋数据，不做破坏性变更。
- 内容：
  - `Report` 增加可选字段 `reportedFrom`（提交入口：gui/command/chat，自动检测入口记 auto）；
  - 增加可选字段 `ipHash`（**默认关**，`security.ip-hash-enabled`；只存加盐哈希，永不落明文 IP）；
  - 新字段在 JSON 中缺省省略（紧凑），旧文件可直接读；`copy()` 全链路同步。
- 验收：旧 `reports.json` 回放成功；新增字段单测覆盖；ipHash 关闭时零采集。

### 2. Webhook 失败重试与告警 ✅
- 目标：webhook 发送失败当前只打日志，通道长期不可用无人知晓。
- 内容：
  - 失败后指数退避重试（次数与间隔进 `notifications.webhook` 配置，默认 2 次）；
  - 重试耗尽后向在线管理员发一次站内告警（可静音），日志保留详情；
  - 重试队列内存有界（上限进配置），重启即弃并在日志注明。
- 验收：单测覆盖"失败→重试→成功"与队列满丢弃；功能关闭时队列不分配。

### 3. 缺陷复核清单（先写复现测试，红→绿）✅
- GUI 证据页：补"快照文件缺失"分支的回归测试，确认空态兜底无 NPE；
- `YamlDocument`：补"替换带引号 key 时保留行尾注释"用例，如复现则修；
- 原"list 空格解析"与"审计写旧名"两项经复核为误判，已删除（见文末表）。
- 验收：每条保留项配一个先红后绿的回归测试。
- **核实（2026-11）**：
  - `YamlDocument` 引号 key 行尾注释：`YamlDocumentTest#quotedKeyReplacementKeepsQuotingAndTrailingComment` 已存在且通过；`YamlDocument.trailingComment` 保留行尾注释正确。
  - 证据页快照缺失：新增 `FileStorageTest#missingEvidenceSnapshotFileReturnsEmptyWithoutNpe` 与 `#corruptEvidenceSnapshotFileReturnsEmptyWithoutNpe`，确认缺失/损坏快照均返回空 Optional，GUI 空态兜底无 NPE。
  - 结论：两项保留项均无实际缺陷，测试已补全。

---

## P1 · 协作与可观测性

### 4. 多人协作：指派与转派（P1 首位）✅
- 目标：大型服务器里"认领"之外，还需要"指派给某管理员"。
- 内容：
  - `/reports assign <id> <管理员>`：把未处理举报指派给指定在线管理员；
  - 被指派者收到通知（可静音）；
  - 转派：已认领者可 `/reports transfer <id> <管理员>`；
  - 统计面板新增"人均处理量"；审计记录指派/转派动作。
- 验收：指派不重复通知（幂等）；转派保留原认领时间线。
- **完成（2026-11）**：纯核心规则 `ReportAssignmentService`（assign 幂等/冲突/终态拒绝；transfer 保留 `claimedAt`、非属主需覆盖、控制台需 `reportdesk.admin.close`），Bukkit 层 `ReportService#assign/transfer`（审计 ASSIGN/TRANSFER 异步 + `NotificationService#onAssigned` 定向提醒，`notifications.assign-notify-enabled` 默认开、无 staff 权限即静音）；统计面板 `/reports stats` 与 GUI 统计页新增 `ReportStats#perStaffClosed` 人均处理量；新权限 `reportdesk.admin.assign`；13 个文案键进 12 语言；单测 `ReportAssignmentServiceTest`（10 项）+ `ReportTest#transferKeepsTheOriginalClaimTime` + `ReportStatsTest` + `ConfigLoaderTest`。

### 5. 处理时限（SLA）报表（剩余部分）✅
- 目标：管理侧看到"谁在拖、哪类超得最多"。
- 已完成：管理首页与举报队列头部均已显示"逾期 N 条"徽章（原第 3 条内容）。
- 剩余（本版本完成）：
  - `/reports sla [days]` 子命令：按优先级、分类、管理员维度统计超时数量与平均超时时长 —— 已实现（`ReportsCommand#sla` + 纯内存聚合 `SlaStats.compute`，单测 `SlaStatsTest`）；
  - 可选周报：把 SLA 摘要推 Webhook（`notifications.sla.weekly-enabled` 默认关，属增强层）—— 已实现（`MaintenanceService#pushSlaWeekly` + `ReportDeskPlugin` 周期任务 + `WebhookService#slaBreach` 走 secondary-url 分流，`DetectPolicy`/周报入口单次开关短路）。
- 验收：`/reports overdue` 与新报表口径一致。
- **核实（2026-11）**：原 `reports.sla-weekly-enabled` 键名有误，实际为 `notifications.sla.weekly-enabled`。

### 6. 智能优先级复盘（新增，旗舰功能配套）✅
- 目标：smart-priority 上线一段时间后，管理员需要知道"标记得准不准、阈值该往哪调"。
- 内容：
  - `/reports smart review [days]`：把已关闭举报的 `smartScore` 与最终判定交叉统计，输出垃圾带精确率/召回率（被标记中真垃圾占比、真垃圾中被标记占比）与分数分布；
  - 队列 GUI 排序增加"按智能分"（现有 最新/最旧/优先级 第四项）；
  - 其它工具页"数据状态"卡补一行"垃圾标记率"。
- 验收：纯只读、内存聚合、主线程零 IO；功能关闭时命令提示而未计算。
- **完成（2026-11）**：`SmartReviewStats.compute` 纯单遍内存聚合（精确率/召回率/标记率/十分档分布，单测 `SmartReviewStatsTest` 5 项）；`/reports smart review [days]` 入口单次开关短路（smart 关仅提示不计算，`ReportsCommand#smartReview`）；`ReportFilter.SortOrder.SMART` 第四排序项（管理/玩家历史 GUI 循环 最新→优先级→智能分→最旧，`/reports list smart`，未评分沉底，单测 `ReportFilterTest#smartSortKeepsHighestScoreFirstThenNewest`）；其它工具页数据卡 `garbageFlagRateText` 垃圾标记率一行（关闭显示"已关闭"、无数据显示"无"，纯内存）。

### 7. 审计日志增强（部分 ✅ / 链式哈希 ⚠️ 砍）
- 目标：审计可查、可导出、可防篡改。
- 内容：
  - `/reports audit search <关键字>`、`audit export` ✅ —— 已实现（`ReportsCommand#auditSearch`/`auditExport` + `AuditStorage#search`/`exportCsv`，单测 `AuditStorageTest`）；
  - 每条审计行带链式哈希（前一行的 hash 嵌入本行），检测被手工改过 ⚠️ **砍** —— 对游戏内插件属过度设计（见文末表）；
  - 审计保留策略增加"按大小上限清理"（配合保留天数）✅ —— 已实现（`AuditStorage#purgeOverSize` + `MaintenanceService` 接入 `audit.max-size-mb`，单测 `purgeOverSizeDeletesOldestFilesFirst`）。
- 验收：导出为 CSV 与举报导出同风格（已满足）；篡改检测随链式哈希一并取消。
- **核实（2026-11）**：search/export/按大小清理完成；链式哈希记 ⚠️ 删除。

### 8. 数据迁移框架（schema-version，按需启动）⏸
- 说明：至今格式演进靠"新字段带默认值"约定（`smartScore` 即为先例），**首个破坏性变更到来时**再实现，不提前建框架；在此之前 P1 其它项先行。
- 内容：
  - `reports.json` 加 `schema-version`（当前 1）；
  - 启动时版本低于期望则按注册迁移链逐级转换（每步幂等、可单测）；
  - 迁移前备份原文件到 `backups/pre-migrate-*`；失败回滚，插件保持可用。
- 验收：`FileStorageTest` 增加"旧 v1 文件被 v2 代码读入"用例。

---

## P2 · 体验与扩展（按需求选做）

### 9. 数据看板：趋势增强 ✅
- 目标：不用开文件也能看"最近 7 天走势"（当前状态统计 GUI 统计页与 `/reports stats` 已有，缺的是时间维度）。
- 内容：`/reports stats` 增加最近 N 天新建/结案趋势（内存聚合，不落盘）与分类占比文本条形。
- 验收：输出带时间范围参数；聚合有缓存不重复扫描。
- **完成（2026-11）**：`TrendStats.compute` 纯内存单遍聚合（UTC 日桶新建/结案计数 + 全历史分类占比，`TrendStatsTest` 7 项）；`/reports stats [days 1-90]` 可选时间窗口参数，缺省用 `reports.stats-trend-days`（默认 7，进 `ConfigKeys` + 12 语言配置编辑器 label/desc）；输出含逐日 `新建|结案 ████` 条形与 TOP5 分类占比 `XX% ████`；趋势聚合带 60 秒 TTL 缓存（按窗口分桶），重复调用不重复扫描（`ReportViewService#trendFor`）。

### 10. Webhook 分流与事件扩展 ✅
- 目标：通知不止一个通道、不止三种事件。
- 已完成：测试发送按钮（其它工具页 22 号卡）、测试失败控制台告警。
- 剩余（本版本完成）：
  - 第二个 Webhook URL（分流：常规事件 → 群 A，SLA/告警类 → 群 B）✅ —— 已实现（`PluginConfig.Webhook.secondaryUrl` + `WebhookService` 的 `slaBreach` 走 secondary-url，默认事件仍走主 URL，两通道互不影响）；
  - 载荷增加 `sla_breach` 事件（与 P1#5 周报配套）✅ —— 已实现（`WebhookService#slaBreach` + `webhook.title-sla-breach`/`content-sla-breach` 文案，12 语言）。
- 已删：通知摘要 MiniMessage 模板（embed 已是结构化字段，无明确需求）。
- 验收：两个 URL 各自失败互不影响（单测 `slaBreachRoutesToSecondaryUrlWhenConfigured`）。

### 11. 生态互通：Java 事件（实用核心）✅
- 目标：把举报数据喂给其它插件。
- 内容：
  - 广播 `ReportSubmittedEvent`（可取消=拦截提交）、`ReportClaimedEvent`、`ReportClosedEvent`、`ReportEvidenceCapturedEvent`；
  - Javadoc 明确：事件主线程同步触发，监听器须线程安全且不得阻塞；
  - 文档给 LuckPerms 集成示例（结案联动处罚命令）。
- 可选子项：BStats 匿名统计（默认关，`telemetry.enabled`，关闭时零网络调用）——暂不做（外部统计服务，保持边界干净）。
- 验收：取消 Submitted 事件后提交管线终止且不落库。
- **完成（2026-11）**：可取消拦截由既有 `ReportPreSubmitEvent`（单测 `ReportEventsTest`）承担，取消后 `ReportService#submit` 直接返回 `CANCELLED` 不落库；新增 `ReportClaimedEvent`（claim 与 assign 后触发）、`ReportClosedEvent`（结案后，携带 `Verdict` 与结案管理员）、`ReportEvidenceCapturedEvent`（证据快照采集后），均主线程同步触发 + try/catch Throwable 隔离；各事件 Javadoc 写明线程契约；README 新增「API 事件与生态集成」章节（事件表 + LuckPerms 结案联动处罚监听器骨架，处罚命令走异步池）。BStats 子项保持不做。

### 12. 管理侧批量操作 ⬜→✅
- 目标：大服日常运维效率。
- 内容：
  - `/reports bulk close <id...> <裁决>`（限 `reportdesk.admin.delete`）；
  - `/reports bulk export <筛选>` 直接输出 CSV 到管理目录；
  - 批量操作写一条合并审计（含 id 列表）。
- 验收：单次批量上限可配，防误操作。
- **完成（2026-11）**：`/reports bulk close <裁决> <id...>`（裁决在前、id 可变尾，避免歧义；限 `reportdesk.admin.delete`）与 `/reports bulk export [status|overdue]`（异步 CSV，复用 `FileStorage#exportCsv`）；纯核心 `BulkClosePlan.plan`（关闭/跳过/缺失 三态分桶 + 截断，单测 `BulkClosePlanTest` 7 项）；批量上限 `reports.bulk-max`（默认 50，进 `ConfigKeys` + 12 语言配置编辑器 label/desc）；合并审计 `BULK_CLOSE`/`BULK_EXPORT` 各一条（含裁决/数量）；批量关闭对每条复用既有事件/通知/联动处罚管线。

### 13. 运维指标（新增）⏸
- 目标：不动数据文件也能回答"服务器现在健康吗"。
- 内容：`/reports metrics`：近 24h 提交/关闭数、逾期数、存储占用（reports/WAL/备份/审计文件体积）、审计行数、监控清单人数。
- 验收：只读、1 分钟 TTL 缓存、主线程零全表扫描。

### 14. 配置备份恢复（新增）⏸
- 目标：config-editor 已有"保存前备份"，缺"恢复"这半步。
- 内容：
  - `/reports config restore [latest|<编号>]` + 其它工具页一个恢复按钮；
  - 恢复前再自动备一份（防误操作），走破坏性确认；恢复后自动 reload 生效。
- 验收：单测"弄脏当前配置→恢复→逐 key 校验"。

### 15. 更多举报入口：玩家头颅右键 ⬜
- 目标：举报不只是一个命令。
- 内容：
  - 右键显示名含目标玩家名的头颅/物品 → 弹出举报菜单（`InventoryClickEvent` + 物品 meta 标记，不注册任何高频事件，不嗅探背包内容）；
  - 入口复用 `ReportService.submit`，冷却/限流口径与 `/report` 共享，可单独关闭（`gui.report-entry-head` 默认关，属增强层）。
- 已删："管理发放举报按钮物品"（物品管理成本与复制风险高，收益边际）。
- 验收：两入口冷却共享；入口可单独关闭。

### 16. 自动检测策略插件化 ✅
- 目标：阈值检测不止方块破坏。
- 内容：
  - 定义 `DetectPolicy` 接口（窗口、指标、阈值、动作）✅ —— 已实现（`com.reportdesk.service.DetectPolicy`，含 `Detection` 记录）；
  - 内置策略：方块破坏（现有，封装为 `BlockBreakDetectPolicy`）、高频聊天（刷屏/广告，`ChatSpamDetectPolicy`，采样进 `evidence.auto-detect.chat-spam-*` 命名空间）✅；
  - 策略可开关、可配阈值 ✅ —— `AutoDetectService` 改为策略驱动，各策略在 `enabled()` 单次开关判断短路；`chat-spam-enabled`/`chat-spam-threshold` 进 config.yml（默认关，增强层）。
- 验收：新增策略不改变现有默认行为（单测 `DetectPolicyTest` 验证各开关组合）；高频事件仍只在增强层注册且默认关。
- **核实（2026-11）**：`AutoDetectService` 调度条件从"必须方块破坏开"放宽为"evidence + auto-detect 开即注册，各策略自行短路"，聊天刷屏可独立启用。

### 17. 证据：轨迹数据增强 + 导出（回放砍掉）⬜
- 目标：把轨迹数据交给外部工具做后处理。
- 内容：
  - movement 采样增加 `yaw/pitch/velocity`（默认关，增强层）；
  - 轨迹导出 `.json` 供外部工具消费（异步）。
- 已删：GUI 内"准星 + 路径"动画回放——54 格静态 GUI 承载不了连续动画，逐帧刷新违反 AGENTS 主线程约束；可视化应交给外部工具。
- 验收：默认关；采样默认值不变；导出不落主线程。

### 18. Paper 1.21+ 前向兼容（新增）✅
- 目标：服务端版本往前推时插件不炸。
- 内容：
  - 清 deprecated API：`CommandSender.sendMessage(BaseComponent)` → 现代 `sendMessage(Component)`；
  - 保持 `api-version: '1.20'` 底线不变，在更新的 Paper（1.20.6+/1.21.x）跑核心流程回归。
- 验收：deprecation 警告清零；新版回归全绿。
- **核实（2026-11）**：全项目无 `BaseComponent`，已统一 `net.kyori.adventure.text.Component`；`api-version` 锁 `'1.20'` 未动。

### 19. Leaves 服务端核心支持 ✅
- 目标：让 ReportDesk 在 LeavesMC（Leaves，Paper 分支、修复原版特性的"生电"核心）上与 Spigot/Paper/Purpur/Folia 一样开箱即用。
- 结论：Leaves 的加载器（`PluginFileType` 的 `LEAVES / PAPER / SPIGOT` 三档）在没有可选的 `leaves-plugin.json` 时**回退到 `paper-plugin.yml`**，而 ReportDesk 本就随 jar 同发 `paper-plugin.yml`（`api-version: '1.20'`），故**无需任何描述符改动**即可在 Leaves 上加载运行。
- 内容：
  - 新增 `com.reportdesk.util.ServerCoreDetector`：纯反射（零编译期依赖）识别 `Leaves / Folia / Purpur / Paper / Spigot / unknown`；Leaves 用其专属 Feature API 类 `org.leavesmc.leaves.plugin.ServerFeatureManager` 强判定，Folia 走 `getRegionScheduler` 同源探测；Purpur/Spigot 为尽力而为（缺标归入 PAPER 系，与加载策略一致）；
  - `ReportDeskPlugin.onEnable()` 启动日志追加一行"检测到的服务端核心"，便于运维核对运行环境（非本地化日志行，不动 12 语言文件）；
  - README「支持版本」与 `paper-plugin.yml` 注释补上 Leaves/Purpur 说明；新增单测 `ServerCoreDetectorTest`（9 项，lambda 探针无需真服务器）。
- 验收：`./gradlew test build` 全绿；Leaves 上经 `paper-plugin.yml` 加载，启动日志报出 `Leaves`；单线程语义下 Folia region 路径在 Leaves 上自动关闭、无 region 违规。
- **可选后续（未做）**：面向 Leaves 1.21.4+ 的首级 `leaves-plugin.json` 描述符（可开 Mixin / AccessWidener、被 `paper-plugins` 归为 "Leaves Plugins"）；因 `LeavesPluginMeta` 对 `api-version` 设了 MINIMUM 门槛（master=1.21.4）且本项目锁 `'1.20'`，默认不生成，若需再单独门控权衡。

### 20. 结案后一键「处罚 / 奖励」操作面板（P2#21，增强层）✅
- 目标：管理员把举报判为「成立（RESOLVED）」并关单后，立即弹出一个确认面板，展示预设的**处罚被举报玩家**与**奖励举报玩家**两组命令模板；可分别「一键全部执行」，也可「跳过」（不执行任何命令）。区别于自动联动处罚 `punishments`（关单即自动跑），本面板是**人工一键确认**，二者相互独立。
- 内容：
  - 新增 `post-process` 配置段：`enabled`（默认 `false`，可热切换总开关）、`punishment-commands`（对 `%player%` 的处罚模板）、`reward-commands`（对 `%reporter%` 的奖励模板）、`max-per-command`（单条长度上限，默认 200，非法值钳制到 [1,2000]）。命令占位符与 `PunishmentService` 一致并额外支持 `%reporter%`。
  - 新增 `PostProcessService`（`enabled()/hasAny()/commands(Role)/execute(Role, Report, Verdict, Player)`）：执行主线程分发（离主线程则调度回主线程，与 `PunishmentService` 同口径），每条命令替换占位符后 `dispatchCommand` 并发异步审计（`POST_PROCESS_PUNISH` / `POST_PROCESS_REWARD`）；空列表或 null 举报直接返回 0。
  - GUI：`ReportDeskHolder.Type.POST_PROCESS` + `GuiService#openPostProcess`（信息卡 + 处罚区 11–15 + 奖励区 20–24 + 一键全部 38/42 + 跳过 40 + 返回/关闭）与 `clickPostProcess`；`postProcessAvailable()` 单次布尔门控（增强层，AGENTS 第 5 条）；空区不渲染。
  - 触发：`clickVerdict` 在关单成功且裁决为 `RESOLVED` 且面板可用时改弹本面板，否则走原 `afterDetailAction`；非 RESOLVED 逐字节保持旧行为。
  - 21 个 GUI 文案键进全部 12 个 `lang/*.yml`；`post-process.enabled` 进 `ConfigKeys`（热切换布尔），补 12 语言 config-label/desc。
- 验收：`./gradlew test build` 全绿（343 项，含 `PostProcessConfigTest` 5、`PostProcessServiceTest` 5、`GuiServicePostProcessTest` 4）；默认关闭时关单行为不变；一键执行写异步审计、主线程零存储 IO；面板走 `reportdesk.admin.close` + 300ms 管理限流。

---

## 技术债务与重构（与上面并行做）

- `ReportsCommand`（现 1852 行、30+ 子命令）拆成每子命令一个 handler 的策略类；
- 抽 `StorageTxn` 统一 WAL 追加与备份，`FileStorage` 瘦身；
- `GuiService`（现 5010 行）按"玩家流程 / 管理流程 / 配置流程"拆三个文件——当前最重的一项；
- `ReportSubmissionService` 的 `SubmitReason` 增加结构化错误码（稳定 ID），方便外部系统对接。

---

## 明确不做（保持边界）

- **不引入数据库**：存储继续走文件（WAL + JSON），保证"拷一个目录就能迁移"的运维特性；
- **不做网页管理面板**：管理入口保持"游戏内 + 控制台 + Webhook"，不做 HTTP 服务面；
- **不做跨服举报同步**：单服内闭环；
- **不自动处罚**：处罚永远需要管理员结案后触发（`punishments`），自动检测只报告不处置；
- **不做 1.20 以下版本兼容**：`api-version` 锁死 `'1.20'`，不降。

---

## 已删除/调整项及理由（2026-11 复核）

| 原条目 | 处理 | 理由 |
|---|---|---|
| #3「list 带空格关键字解析」 | 删 | 复核：`list` 无关键字参数，关键字走 `search` 且已 `join` 处理，误判 |
| #3「审计在改名后写旧名」 | 删 | `AuditEntry` 根本不含服务器名，该缺陷不存在 |
| #5「首页逾期徽章」 | 标注已完成 | 管理首页与队列头部 lore 均已显示逾期数 |
| #10 富文本渲染 | 删 | 玩家输入已走 `unparsed` 防注入；管理侧/webhook 渲染无明确需求 |
| #11 GUI 轨迹回放动画 | 砍 | 静态 GUI 无法承载逐帧动画且违反主线程约束；保留数据增强 + JSON 导出 |
| #9 举报按钮物品 | 删 | 管理发放物品成本高、可被复制，收益边际 |
| #15 语言文件热加载 | 删 | `/reports reload` 与 GUI 重新载入已覆盖需求，文件监听在 Windows 上不可靠 |
| #6 通知模板 | 删 | 载荷已是结构化 embed，模板无需求 |
| 债务「isOnGround 弃用警告」 | 删 | `Player.isOnGround` 非弃用 API，误判；真实的 deprecated API 并入 P2#18 |
| #7 审计链式哈希（防篡改） | 砍 | 对游戏内插件属过度设计：审计文件运维可直接改，链式哈希只能事后检测哪行被动过、挡不住主动篡改，投入（逐行嵌哈希+校验+单测）远大于产出 |

---

## 里程碑与排期（参考）

| 里程碑 | 内容 | 出口条件 |
|---|---|---|
| M1 | P0（#1–#3） | 字段预埋 + webhook 重试 + 缺陷复核，测试全绿 |
| M2 | P1 协作（#4 + #5） | 指派/转派 + SLA 报表，审计联动 |
| M3 | P1 观测（#6 + #7） | 智能优先级复盘 + 审计增强 |
| M4 | P1 数据（#8） | 首个破坏性变更前落地迁移框架 |
| M5 | P2 选做（#9–#18） | 按服务器需求挑选，每项独立配置开关 |
| 发布 | 全量测试 + 文档 + CHANGELOG | `v1.1.0` 正式 |

> 每个 PR 遵循 AGENTS.md 红线：改前 `git commit` 备份、改后工作树干净再推远端；批量脚本先备份。

## 开发前置检查（开工前）

- [ ] 新 `Report` 字段缺省可读旧文件（Gson 默认值约定，不破坏回放）；
- [ ] 新子命令的权限节点已在 `paper-plugin.yml` 声明；
- [ ] 新增文案 key 同时进 `MessageKeys` + **全部 12 个 `lang/*.yml`**（`MessagesTest` 全绿，12 文件 1:1 结构校验通过）；
- [ ] 新增强层功能默认关，入口单次开关判断短路；
- [ ] 高频事件仍只在增强层且默认不注册；
- [ ] 主线程零 IO 不变量通过代码审查；
- [ ] Webhook 重试队列有界且关闭时零分配。
