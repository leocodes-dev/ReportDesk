# 待办：举报处理后的「处罚 / 奖励」一键操作 GUI（P2#21）

## 0. 需求（用户原话）
> 管理员处理举报后，会弹出来一个框，里面是预设好的「处罚被举报对象」以及「奖励举报对象」的模板，
> 管理员可以一键对被核实的被举报玩家进行处罚，也可以一键对举报的玩家进行奖励，也可以跳过。

## 1. 设计结论（已结合现有代码核实）

### 触发时机
- 走现有 verdict 流程：`clickVerdict` → `reportService().close(report, verdict, player, "")`。
- 仅当：
  - `post-process.enabled == true`（独立开关，默认 `false`，增强层）；且
  - 本次 verdict == `RESOLVED`（「核实成立」才对被举报者处罚 / 对举报者奖励）。
- 关闭时入口只做一次布尔判断即返回（AGENTS 第 5 条）；非 RESOLVED 直接走原 `afterDetailAction`，无任何额外计算。

### 配置（全部进 config.yml，代码不硬编码，AGENTS 第 2 条）
在 `config.yml` 新增顶层 `post-process` 段：
```
post-process:
  enabled: false
  punishment-commands: []   # 对被举报玩家 %player%（仅 RESOLVED 时展示）
  reward-commands: []        # 对举报玩家 %reporter%
  max-per-command: 10
```
- 占位符与 PunishmentService 一致：`%player% %reporter% %id% %staff% %verdict% %reason% %category%`。
- 与既有 `punishments.*`（自动联动处罚）相互独立：那是「关闭即自动执行」，本 GUI 是「人工一键确认」，二者不互相影响。
- `enabled` 做成可热切换（ConfigKey BOOLEAN，非 restart）；命令列表是结构项，仍属文件级配置（与 punishments 一致，不逐个进配置编辑器）。

### GUI（POST_PROCESS 面板）
- 新增 `ReportDeskHolder.Type.POST_PROCESS`，用 attribute 携带 `verdict`（以及需要时 reporter/target）。
- 版式（复用三层卡片框 + 底部导航条）：
  - 槽 4：信息卡（举报 #id、目标 %player%、举报人 %reporter%）。
  - 处罚区：10 标签「处罚目标」；11..15 最多 5 条处罚命令；38「一键处罚全部」。
  - 奖励区：19 标签「奖励举报人」；20..24 最多 5 条奖励命令；40「一键奖励全部」。
  - 48 返回（detail）、50 关闭、52 跳过（skip，关闭面板不做任何处罚/奖励）。
  - 某区无命令时隐藏该区的标签/按钮，只保留有命令的一侧。
- 点击权限：`reportdesk.admin.close` + `adminActionAllowed`（含 300ms 管理冷却，AGENTS 第 6 条）。
- 执行：复用 `PostProcessService.execute(role, commands, report, staff)`（主线程 dispatch + 异步审计，AGENTS 第 7 条），执行完回刷当前面板。

### 审计（AGENTS 第 6 条，异步）
- 手动执行写 `POST_PROCESS_PUNISH` / `POST_PROCESS_REWARD`，带命令条数与摘要，经 `plugin.audit(...)` 异步落盘。

## 2. 文件改动清单
1. `config/PluginConfig.java`：新增 `PostProcess` 记录；主记录加 `postProcess` 字段 + 默认值。
2. `config/ConfigLoader.java`：读取并校验 `post-process` 段，提供默认值与非法值回退。
3. `config/ConfigKeys.java`：注册 `post-process.enabled`（BOOLEAN 热切换）。
4. `config.yml`：新增 `post-process` 段（带中文注释）。
5. `service/PostProcessService.java`（新增）：`enabled()/punishmentCommands()/rewardCommands()/hasAny()/execute(...)`；execute 为纯主线程命令分发，占位符替换后 `dispatchCommand` + 异步审计。
6. `gui/ReportDeskHolder.java`：新增 `POST_PROCESS` 类型。
7. `gui/GuiService.java`：`openPostProcess(player, report, verdict)` + `clickPostProcess(...)`；`clickVerdict` 在 RESOLVED 且开关开启时改为打开本面板；新增常量 `POST_PROCESS_PUNISH_SLOTS/REWARD_SLOTS/PUNISH_ALL/REWARD_ALL/SKIP`；纯函数 slot 映射 + 门控静态方法供测试。
8. `gui/GuiClickListener.java`：`handleClick` 分发 `POST_PROCESS`。
9. `i18n/MessageKeys.java`：新增 `gui.post-process.*` 键。
10. `lang/*.yml`（12 个）：补齐新增键；`zh_CN`/`en_US` 额外补 `gui.admin.config-label/desc` 的 `post-process.enabled`。
11. `CHANGELOG.md`：按模板追加一条（未发布 1.3.0）。
12. 测试（新增/扩充）：
    - `config/ConfigLoaderPostProcessTest`：默认值、非法值回退、enabled 读取。
    - `service/PostProcessServiceTest`：`hasAny()`、占位符替换（纯函数可测部分）。
    - `gui/GuiServicePostProcessTest`：slot 映射、门控（enabled/verdict）纯函数行为。

## 3. 验收
- `./gradlew test build` 全绿（329 → 新增用例数）。
- 默认配置下 `post-process.enabled=false`，面板完全不出现（增强层默认关闭，AGENTS 第 5 条）。
- RESOLVED 且开启：关单后弹出面板，一键处罚 / 一键奖励 / 跳过均可；执行写审计。
- 非 RESOLVED：不弹面板，行为与旧版一致。
- 无高频事件、无主线程存储 IO；管理操作有权限 + 限流 + 审计。

## 4. 固定执行顺序
开前 commit → 改 → `./gradlew test build`（失败则修到通过）→ 更新 CHANGELOG.md → commit → push（工作树干净）。
