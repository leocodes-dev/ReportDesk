# ReportDesk — Leaves 服务端核心支持 · 待办清单

> 本文件为「给 ReportDesk 增加 Leaves 服务端核心支持」的任务待办。先写清楚再动手。
> 遵循 AGENTS.md 红线：改前 git commit 备份 → 改动 → `./gradlew test build` 全绿 → 更新 CHANGELOG.md → git commit → 推远端。

## 0. 研究结论（联网核实，含来源）

Leaves（LeavesMC）是一个 **Paper 分支**（部分元素来自 Folia），目标是"修复被 Paper 破坏的原版特性"，完全兼容 Paper/Spigot/Bukkit 插件生态。
- 官网：https://leavesmc.org/software/leaves
- GitHub：https://github.com/LeavesMC/Leaves
- 文档：https://docs.leavesmc.org

Leaves 的插件加载器（`leaves-server`）支持 **三种描述符**（源码 `io.papermc.paper.plugin.provider.type.PluginFileType`）：
- `VALUES = List.of(LEAVES, PAPER, SPIGOT)`（0013-Leaves-Plugin.patch）
  - `leaves-plugin.json`（`LeavesPluginMeta`，可选，带 features/mixin 扩展）
  - `paper-plugin.yml`（`PaperPluginMeta`）
  - `plugin.yml`（Spigot 旧式）
- 描述符选择逻辑（`PluginRemapper`）：`leaves-plugin.json` 存在 → 走 LEAVES 类型；否则按 PAPER / SPIGOT 回退。
  - 关键：**没有 `leaves-plugin.json` 时，jar 回退到 `paper-plugin.yml`** —— ReportDesk 现在就带 `paper-plugin.yml`。

`leaves-plugin.json` 路径（`LeavesPluginMeta.create`）的风险点：
- master 版强制 `ApiVersion MINIMUM = 1.21.4`，`api-version` 低于该值会抛 "too old for a leaves plugin"。
- ReportDesk 被 AGENTS.md 锁定 `api-version: '1.20'`。
- 结论：默认 **不** 生成 `leaves-plugin.json`（否则在新版 Leaves 上反而被拒载、在旧版上又因 api-version 顶格失败），保持零风险的 `paper-plugin.yml` 加载路径（与 Purpur 同为"Paper 分支，靠 paper-plugin.yml 加载"）。`leaves-plugin.json`/Mixin 首级支持记为**可选后续**（见 §7）。

### 结论摘要
- Leaves 是 Paper 分支 → **ReportDesk 通过现有 `paper-plugin.yml` 即可在 Leaves 上正常加载与运行**（与 Purpur 同策略）。
- 真正要"加"的是：**运行时把 Leaves 作为独立核心识别出来**（区别于 Paper/Purpur），并在启动日志中报出当前核心；**补齐文档矩阵**；**加单测**。
- 单线程语义（非 Folia region-threaded）：ReportDesk 的 Folia 专用路径（`TaskScheduler` 经 `getRegionScheduler` 反射探测）在 Leaves 上因无该方法而自动关闭，**不会触发 region 违规**。

## 1. 目标与验收
- [ ] 新增 `com.reportdesk.util.ServerCoreDetector`：纯反射、零编译期依赖，识别 `SPIGOT / PAPER / PURPUR / FOLIA / LEAVES / UNKNOWN`；Leaves 与 Folia 判定确定性高，Purpur/Spigot 为尽力而为（Paper 系兜底归为 PAPER，与加载策略一致）。
- [ ] `ReportDeskPlugin.onEnable()` 启动日志打印检测到的核心（非本地化日志行，不改 12 语言文件，避免文案 churn）。
- [ ] 单测 `ServerCoreDetectorTest`：覆盖 Leaves / Folia / Paper / 未知 判定（用注入的 lambda 探针，无需真服务器）。
- [ ] 文档：README 支持核心表新增 Leaves 行；ROADMAP 记录一项；`paper-plugin.yml` 头部注释说明 Leaves/Purpur 均由此描述符承载。
- [ ] `./gradlew test build` 全绿；更新 CHANGELOG.md；git 备份与推送。
- [ ] **不** 引入任何业务阈值硬编码；**不** 注册高频事件；增强层默认关 约束保持不变。

## 2. 实现步骤（逐行）
- [ ] 2.1 写 `ServerCoreDetector`（枚举 + 可测分类器 `classify(...)` + 真实 `detect()`）。
  - 探针（`Class.forName` 存在即真，catch Throwable 归 false）：
    - Leaves：`org.leavesmc.leaves.plugin.ServerFeatureManager`（Leaves 专属，`CraftServer.getFeatureManager` 返回它）。
    - Folia：server 有 `getRegionScheduler()` 方法（与 TaskScheduler 同源）或类 `io.papermc.paper.threadedregions.scheduler.FoliaGlobalRegionScheduler`。
    - Paper 系兜底：`io.papermc.paper.configuration.PaperConfig`（Paper/Purpur/Leaves 都有；单独出现=Plain Paper）。
    - Purpur（尽力而为）：探测 `dev.jomur.purpur` 相关类；探测不到则并入 PAPER（Purpur 本就是 Paper 分支、加载一致）。
  - 判定优先级：Leaves > Folia > Purpur > Paper > Spigot > UNKNOWN。
- [ ] 2.2 `ReportDeskPlugin`：`import` 探测器；`onEnable()` 末尾加一行 `getLogger().info("Detected server core: " + ServerCoreDetector.detect());`。
- [ ] 2.3 写 `ServerCoreDetectorTest`（JUnit，lambda 探针）。
- [ ] 2.4 README：支持核心矩阵加 Leaves（说明：Paper 分支，paper-plugin.yml 承载，可选 leaves-plugin.json/Mixin 后续）。
- [ ] 2.5 ROADMAP：加"Leaves 核心支持"条目（✅ 完成说明 + leaves-plugin.json 可选后续记 ⏸/⬜）。
- [ ] 2.6 `paper-plugin.yml`：注释补一句"Paper / Purpur / Leaves 等 Paper 系分支均由此描述符承载"。

## 3. 风险与取舍
- `leaves-plugin.json` MINIMUM 版本门槛（master=1.21.4）与 1.20 锁冲突 → **默认不生成**；文档标注为可选后续（§7）。
- 核心判定中 Purpur/Spigot 非确定 → 文档与测试明确"PAPER 为 Paper 系兜底"，只把 Leaves/Folia 当强判定。
- 反射探测全部 try/catch Throwable，任一失败回退 UNKNOWN，绝不影响启动。

## 4. 交付物清单
- `src/main/java/com/reportdesk/util/ServerCoreDetector.java`（新）
- `src/main/java/com/reportdesk/ReportDeskPlugin.java`（改：onEnable 一行 + import）
- `src/test/java/com/reportdesk/util/ServerCoreDetectorTest.java`（新）
- `README.md`（改：支持核心表）
- `ROADMAP.md`（改：Leaves 条目）
- `src/main/resources/paper-plugin.yml`（改：注释）
- `CHANGELOG.md`（追加一条）

## 5. 验收命令
- `git status --porcelain` 开工前应干净（已备份 b757830）。
- `./gradlew test build` 全绿。
- 更新 CHANGELOG.md 后 `git commit` 并 `git push`。

## 6. 回滚
- 若需回滚：`git revert` 本次提交；探测器与日志行均为纯新增，不影响既有行为。

## 7. 可选后续（本次不实现，仅记录）
- ⬜ 面向 Leaves 1.21.4+ 的 `leaves-plugin.json` 首级描述符（识别为"Leaves Plugins"、可开 Mixin/AccessWidener）；需单独产物或按目标版本门控 `api-version`，与 1.20 锁定策略权衡后再做。
