# ReportDesk 更新日志

> 本文件按语义化版本（SemVer）记录 ReportDesk 的全部变更，格式遵循 `AGENTS.md` 第 10 节模板：
> 每条日志包含版本号、发布日期、中英文概述各一段，以及按分类的更新一览。已有文件只追加、不覆盖。

---

## Unreleased（下一版本：1.3.0）

> 以下为未发布变更，发版时定版为 `v1.3.0`。

### 1.3.0 更新一览（2026-11-21，持续更新中）

### 修复 Web 页面缺失占位页被永久缓存的问题（Bug 修复，2026-12-05）

ReportDesk 1.0.0（未发布）修复了网页控制台的一个隐蔽缺陷：`WebApiServer#serveIndex` 的懒加载会把「加载结果」永久缓存进 `indexBytes`。若插件启动早期 `getResource("/web/index.html")` 返回 null（例如 jar 尚未就位或热替换），占位页就会被固化，此后即使 jar 里已包含 web 页面，访问 `http://localhost:8888/` 也永远显示 "Web UI missing"，只能重启服务器才能恢复。现在只有真正读到的页面（非空）才会被缓存；加载失败时返回 null 不缓存，下次请求会重新读取资源实现自愈，并把 "not bundled" 告警节流为每分钟一条，避免刷屏。

ReportDesk 1.0.0 (unreleased) fixes a subtle defect in the web console: `WebApiServer#serveIndex` cached the *load result* permanently into `indexBytes`. When `getResource("/web/index.html")` returned null early in startup (e.g. before the jar was in place or during a hot swap), the placeholder page got frozen in; from then on, even with the web page present in the jar, `http://localhost:8888/` kept showing "Web UI missing" until a server restart. Now only a successfully read, non-empty page is cached; a failed load returns null without caching, so the next request re-reads the resource and recovers automatically, with the "not bundled" warning throttled to at most one per minute.

**修复**
- `WebApiServer#serveIndex`：加载失败（`getResource` 返回 null 或读取异常）不再缓存，下次请求重新读取资源，热替换 jar 后无需重启即可恢复网页控制台。
- "web/index.html is not bundled" 告警节流为每分钟最多一条。

**测试**
- `./gradlew test build` 全绿。

### 删除开发笔记文件 + Web 后台可选 Cloudflare Turnstile 登录护栏（清理 / 安全，2026-12-05）

ReportDesk 1.0.0（未发布）移除了仓库中三个开发期笔记文件（`LEAVES_SUPPORT_TODO.md`、`POST_PROCESS_GUI_TODO.md`、`PRESET_PERF_TODO.md`），它们不影响打包产物（jar 仅含 config/lang/web 资源与代码）。同时为内置网页管理后台新增一项默认关闭的登录护栏：可选的 Cloudflare Turnstile 人机验证。开启后，登录页动态加载 Turnstile 小部件，登录请求必须附带有效的人机验证 token，服务端会向 `challenges.cloudflare.com` 复核并在复核失败或网络异常时一律拒绝（fail-closed）；默认关闭时登录行为与旧版完全一致，前端也不会加载任何外部脚本，CSP 仅在开启时才放行 Cloudflare 域。

ReportDesk 1.0.0 (unreleased) removes three development-note files from the repository (`LEAVES_SUPPORT_TODO.md`, `POST_PROCESS_GUI_TODO.md`, `PRESET_PERF_TODO.md`); none of them affect the shipped jar. It also adds an opt-in login guard for the built-in web console: Cloudflare Turnstile human verification. When enabled, the login page loads the Turnstile widget and every login must carry a valid token, which the server re-verifies against `challenges.cloudflare.com` and rejects fail-closed on any verification error or network failure. When disabled (the default) the login flow is identical to before and no external script is loaded; the CSP only opens up Cloudflare origins while the guard is on.

**清理**
- 删除仓库根目录的 `LEAVES_SUPPORT_TODO.md`、`POST_PROCESS_GUI_TODO.md`、`PRESET_PERF_TODO.md` 三个开发笔记文件（不进 jar）。

**新增**
- `config.yml` 的 `web-api` 段新增 `turnstile-enabled`（默认 `false`）、`turnstile-site-key`、`turnstile-secret-key`。
- `GET /api/turnstile` 公开端点，前端据此决定是否渲染人机验证小部件。
- `WebSecurityTest` 新增 2 项测试：Turnstile 默认关闭、key 的 trim/null 归一化。

**安全**
- 开启 Turnstile 后，登录在服务端 fail-closed：secret 为空、复核非 200、`success!=true` 或网络异常均拒绝；未通过人机验证直接返回 403。
- CSP 仅在开启时放行 `https://challenges.cloudflare.com`（script/connect/frame-src），默认关闭时策略保持原样，不受放宽。
- 该护栏为增强层，默认关闭；默认 `127.0.0.1` 回环部署建议保持关闭，仅面向公网/局域网防机器撞库时开启。

**配置**
- 无既有配置项被改动；三个新键默认值均为安全值（`false` / 空）。版本号保持 1.0.0。

**测试**
- `./gradlew test build` 全绿，新增 2 项 Turnstile 测试通过。

### 补齐 Folia region-thread 残留违规（兼容性，2026-12-05）

ReportDesk 1.3.0（未发布）在已有 Folia 修复（F-1~F-7）基础上，补齐了三处仍会把实体操作留在全局线程、从而触发 Folia region 违规的调用点：GUI 详情页与玩家档案页的「传送到目标」按钮，以及通知层面向玩家实体的聊天消息发送。两处传送按钮过去直接 `player.teleport(target.getLocation())`，在目标处于其他 region 时读取位置并跨区传送；现在统一改为「目标 region 读取位置/在线状态 → 管理员 region 执行传送与反馈」的两跳路由，非 Folia 核心保持原同步行为不变。通知层过去在 `runSync`（Folia 即全局线程）任务内对举报人、被举报目标、全服广播、定向指派与关注者逐个 `sendMessage`；现新增 `playerMessage` / `playSoundForPlayer` 两个 region 感知辅助方法，Folia 上按玩家归属 region 路由、其余核心退化为同步直发，`sendStaff` / `playStaffSound` 同步收敛到这两条路径。`/reports tp` 的收尾改读预取的 `targetName` / 在线标志，避免在传送线程再读跨区目标实体。另将管理端与玩家端 Tab 补全的举报 ID 遍历由全量 `all()`（复制+排序）改为未排序的 `snapshot()`，按键开销降为线性。

ReportDesk 1.3.0 (unreleased), building on the earlier Folia fixes (F-1~F-7), closes three remaining call sites that still left entity operations on the global thread and thus violated Folia region rules: the "teleport to target" buttons on the GUI detail and player-profile pages, and player-entity chat sends in the notification layer. Both teleport buttons previously called `player.teleport(target.getLocation())` directly, reading the target's location and teleporting across regions when the target lived in another region; they now use a two-hop route ("read location/online state on the target's region, then perform the teleport and feedback on the admin's region") while non-Folia cores keep the original synchronous behaviour. The notification layer used to call `sendMessage` on the reporter, the reported target, the server-wide broadcast, the targeted assignee and watchers inside `runSync` tasks (the global thread on Folia); it now adds region-aware `playerMessage` / `playSoundForPlayer` helpers that route to each player's owning region on Folia and degrade to plain synchronous sends elsewhere, with `sendStaff` / `playStaffSound` consolidated onto the same paths. The `/reports tp` finish step now reads a pre-captured target name / online flag instead of touching the cross-region target entity on the teleport thread. Admin and player tab-completion now walks the unsorted `snapshot()` instead of the full `all()` copy-and-sort, making each keypress linear.

**修复**
- GUI 详情页（`DETAIL_TELEPORT_SLOT`）与玩家档案页（`case 28`）的传送按钮在 Folia 上改为两跳 region 路由，非 Folia 行为不变。
- 通知层面向玩家实体的 4 类 `sendMessage`（全服广播、举报人、被举报目标、定向指派）与关注者提醒统一改走 region 感知的 `playerMessage`，Folia 不再在 global 线程对实体发消息。

**优化**
- `sendStaff` / `playStaffSound` 收敛到 `playerMessage` / `playSoundForPlayer` 两条 region 感知路径，消除重复的分流代码。
- `/reports tp` 收尾读取预取的 `targetName` 与在线标志，避免在传送线程再读跨区目标实体。
- 管理端 `reportIds()` 与玩家端 `ownReportIds()` 改用未排序 `snapshot()` 遍历，Tab 补全按键开销由全量复制+排序降为线性。

**配置**
- 无新增配置项；所有改动均为线程/性能路径，业务阈值不变。

**安全**
- 不涉及权限或输入校验变化。

**测试**
- `./gradlew test build` 全绿，全部既有测试通过；改动均在非 Folia 核心退化为原同步行为，Spigot/Paper/Purpur 零行为变化。

### 修复消息前缀渐变标签在 legacy 字符串边界渲染成乱码的问题（Bug 修复，2026-12-05）

ReportDesk 1.0.0（未发布）修复了一个影响所有核心（Spigot/Paper/Folia）的消息渲染缺陷：语言文件的 `prefix` 使用 MiniMessage 的 `<gradient:#00c6ff:#0072ff>…</gradient>` 渐变标签，而本插件按设计把每条消息最终都序列化为 legacy `§` 颜色码字符串发给 Bukkit 消费者。渐变在 legacy 格式中无法表达，`LegacyComponentSerializer` 会将其**逐字符展开成一长串 `§#` 十六进制色码**，导致每条带前缀的提示都显示成 `§#00c6ff…§#0072ff` 乱码（用户看到的 "QOc6ffFOOObdfe…" 即此）。本次修复：(1) 在 `Messages#renderComponent` 入口新增 `downgradeGradients` 兜底，渲染前把 `<gradient:A:B>` 统一降级为渐变色末端单色 `<color:B>`，该兜底对**任何来源**的 lang 文件（包括服务器数据目录里旧版写死的 gradient 文件）都生效，无需重新 saveResource；(2) 同时修正 12 个内置语言文件的 `prefix` 为单色，新安装直接干净；(3) 新增回归测试锁定"渐变不再泄漏 hex 色码长串"。

ReportDesk 1.0.0 (unreleased) fixes a message-rendering defect that affected every core (Spigot/Paper/Folia): the language `prefix` used the MiniMessage `<gradient:#00c6ff:#0072ff>…</gradient>` tag, while the plugin — by design — serializes every message to a legacy `§` color-code string at the Bukkit boundary. Gradients cannot be represented in the legacy format, so the serializer expanded them **per character into a long run of `§#` hex color codes**, making every prefixed prompt display as garbage like "QOc6ffFOOObdfe…". The fix: (1) a new `downgradeGradients` guard at the `Messages#renderComponent` entry point collapses any `<gradient:A:B>` to the gradient's end colour `<color:B>` before rendering; this guard works for **any** lang-file source (including older on-disk data files still holding the gradient text), so no re-save of resources is needed; (2) the 12 bundled language files' `prefix` is also corrected to a solid colour so fresh installs are clean; (3) a regression test locks in that "gradients no longer leak a hex run".

**修复**
- `Messages#renderComponent`：渲染前将 `<gradient:…>` 降级为渐变色末端单色，彻底消除 legacy 字符串边界的 hex 色码长串（影响 Spigot/Paper/Folia 全核心，聊天提示、GUI、通知等所有带前缀消息）。
- 该兜底对所有来源的 lang 文件生效（含服务器数据目录里旧版写死的 gradient），无需重新生成资源。

**配置**
- 12 个内置 `lang/*.yml` 的 `prefix` 由 `<gradient:#00c6ff:#0072ff>` 改为 `<color:#0072ff>` 单色。

**测试**
- 新增 2 项回归测试（gradient 降级后 legacy 渲染仅保留单一色码、降级幂等性）；全量 364 项测试通过。

### 修复 stripColors 漏处理新版 hex 前缀 + 内置前缀降为 16 标准色（Bug 修复，2026-12-05）

ReportDesk 1.0.0（未发布）修复了上一个版本把渐变前缀降级为 hex 色 `<color:#0072ff>` 后带出的两个连锁问题。shaded 的 Adventure 4.x legacy 序列化器把 hex 颜色输出为现代 `§#RRGGBB` 标记，而 `Messages.stripColors` 此前只识别旧式 `§x RRGGBB`，导致所有纯文本消费者（webhook 标题/内容、证据快照、处罚命令渲染、类别名展示）会残留 `§#0072ff` 脏字符；同时 `§#` 在 1.20.x 客户端上渲染不稳定（跨版本差异）。本次修复：(1) `stripColors` 同时识别 `§x` 与 `§#` 两种 hex 标记，无论来自哪代 shaded 库都不会再漏剥；(2) 12 个内置语言文件的 `prefix` 从 `<color:#0072ff>` 改为 16 标准色 `<light_blue>`（即 `§9` 蓝），全版本/全核心渲染零分歧，且 `stripColors` 天然处理得了单字符颜色码；(3) 新增回归测试锁定"现代 `§#` 与旧式 `§x` hex 段都能被剥掉"。

ReportDesk 1.0.0 (unreleased) fixes two follow-on issues introduced when the previous release downgraded the gradient prefix to a hex colour. The shaded Adventure 4.x legacy serializer emits the modern `§#RRGGBB` marker for hex colours, but `Messages.stripColors` only recognised the older `§x RRGGBB` form, leaving a stray `§#0072ff` fragment in every plain-text consumer (webhook titles/content, evidence snapshots, punishment command rendering, category labels); on top of that, `§#` is unstable across 1.20.x client versions. The fix: (1) `stripColors` now recognises both `§x` and `§#` hex markers so no stray hex code leaks through regardless of which shaded-Adventure generation is in use; (2) the 12 bundled language files' `prefix` is changed from `<color:#0072ff>` to the 16 standard colour `<light_blue>` (`§9` blue), which renders identically across every vanilla version and core; and (3) a regression test locks in that both the modern `§#` and legacy `§x` hex runs are stripped.

**修复**
- `Messages.stripColors`：hex 段识别从 `§x`/`&x` 扩展到 `§#`/`&#`，纯文本消费者（webhook、证据快照、处罚命令、类别名）不再残留 `§#0072ff` 脏字符。
- 12 个内置 `lang/*.yml` 的 `prefix` 由 `<color:#0072ff>`（hex 色）改为 `<light_blue>`（16 标准色 `§9` 蓝），消除跨版本 `§#`/`§x` 兼容分歧。

**测试**
- 新增 `MessagesTest#stripColorsRemovesBothModernAndLegacyHexMarkers`；全量测试通过。

### 修复聊天输入超时任务在 Folia 上的 region 违规（线程安全，2026-12-05）

ReportDesk 1.0.0（未发布）修复了聊天输入超时清理任务的 Folia region 违规。`ChatInputService.expire()` 由全局调度器每 20 tick 触发，此前对每个到期玩家直接 `Bukkit.getPlayer(...)` 读实体并发消息；在 Folia 上这些玩家可能属于其它 region 线程，等价于跨 region 触达玩家实体，违反 region-thread 模型。现在改为：先把到期项从内存 map 里移除（`ConcurrentHashMap.remove(key, value)` 保证并发下只删一次，且玩家无法再消费已过期提示），再通过 `TaskScheduler.forPlayer(uuid, …)` 把超时消息路由到该玩家自己的 region 线程投递，消息内容仍按玩家各自的界面语言渲染。非 Folia 核心行为不变。

ReportDesk 1.0.0 (unreleased) fixes a Folia region violation in the chat-input timeout sweep. `ChatInputService.expire()` is triggered by the global scheduler every 20 ticks and previously called `Bukkit.getPlayer(...)` and sent a message for each expiring player; on Folia those players may belong to a different region thread, so this crossed regions. It now first removes the expired entry from the in-memory map (`ConcurrentHashMap.remove(key, value)`, so it is only removed once under concurrency and a player can no longer consume an already-expired prompt), then routes the timeout message onto the player's own region thread via `TaskScheduler.forPlayer(uuid, …)`, still rendering the text in that player's interface language. Non-Folia cores are unchanged.

**修复**
- `ChatInputService.expire()`：超时消息改经 `taskScheduler().forPlayer` 路由到玩家自身 region，消除 Folia 上跨 region 读/发消息的违规；到期项以 CAS 语义先移除，玩家无法再消费过期提示。

**测试**
- `./gradlew test build` 全绿。

### 修复 Paper 1.21.11 点击 GUI 报错（兼容性，2026-12-05）

ReportDesk 1.3.0（未发布）修复了一个在 Paper 1.21.11 上点击任意 GUI 都会抛 `IncompatibleClassChangeError: Found interface org.bukkit.inventory.InventoryView, but class was expected` 的严重兼容性问题。Paper 在 1.21 系列把 `InventoryView` 从抽象类改成了接口，而插件基于 1.20.1 API 编译，`event.getView().getTopInventory()` 会生成针对 class 的 `invokevirtual` 指令，运行时遇到 interface 即失败，导致所有 GUI 按钮失效。现在全部改用 `InventoryEvent#getInventory()`（声明在稳定的 `InventoryEvent` 类上，语义同样返回顶层 inventory），覆盖点击监听、拖拽监听与 `GuiService#handleClick` 的 4 处调用。

ReportDesk 1.3.0 (unreleased) fixes a severe compatibility issue where clicking any GUI on Paper 1.21.11 threw `IncompatibleClassChangeError: Found interface org.bukkit.inventory.InventoryView, but class was expected`. Paper 1.21 changed `InventoryView` from an abstract class into an interface, while the plugin is compiled against the 1.20.1 API; `event.getView().getTopInventory()` compiles to an `invokevirtual` against a class and fails at runtime against an interface, breaking every GUI button. All four call sites (click listener, drag listener and `GuiService#handleClick`) now use `InventoryEvent#getInventory()`, a method declared on the stable `InventoryEvent` class with identical top-inventory semantics.

**修复**
- `GuiClickListener#onClick` / `#onDrag`、`GuiService#handleClick` 统一把 `getView().getTopInventory()` 换成 `getInventory()`；源码中不再有 `getView()` 调用。
- 不需要升级编译 API 版本或改变 `api-version: '1.20'`，1.20 与 1.21 服务端均可正常加载。

**测试**
- 新增 `GuiBinaryCompatibilityTest`：读取编译后的 `GuiClickListener` / `GuiService` 字节码，断言常量池不含 `getTopInventory` / `getBottomInventory`，防止回归。
- `./gradlew test build` 全绿，360 项测试全部通过。

### 发布前安全排查与加固（安全，2026-12-05）

ReportDesk 1.3.0（未发布）在发布前对插件做了一次覆盖 Web API、游戏内命令、存储与前端的漏洞排查，并修复了其中可直接利用的问题。HTTP 请求体过去先用 `readAllBytes()` 无上限读取再与 `max-body-bytes` 比较，单个请求即可把堆内存打满；现在改为按上限 +1 字节的流式有界读取，超限立即返回 413。举报详情接口过去会把完整证据快照附加到响应中，绕过了专供证据端点使用的 `evidence` 权限；现在只有具备该权限的会话才能拿到完整证据。SSE 连接数量过去没有上限，持有账号的攻击者可以开大量长连接耗尽 HTTP 工作线程；新增配置项 `web-api.max-sse-clients`（默认 25）并在注册连接时原子校验。EventSource 无法携带自定义请求头，过去直接把完整会话 token 放进 URL，可能被引擎访问日志记录；现在浏览器先调用 `/api/stream-token` 换取两分钟有效、仅可用于 `/api/events` 的只读流 token，且退出登录会立即吊销。所有响应统一补充 `X-Content-Type-Options`、`X-Frame-Options`、`Referrer-Policy` 与限制性 `Content-Security-Policy`，前端对分类名、颜色与管理员选项补上 HTML/CSS 转义。命令权限、文件存储路径与配置写入路径经复核未发现越权或路径穿越问题。

ReportDesk 1.3.0 (unreleased) completes a pre-release vulnerability sweep across the Web API, in-game commands, storage and bundled front end, and fixes the issues that were directly exploitable. HTTP bodies were previously read without a bound via `readAllBytes()` and only then compared with `max-body-bytes`, allowing a single request to exhaust the heap; reads are now streamed up to the configured limit plus one byte, with an immediate 413 response when exceeded. The report detail endpoint attached the full evidence snapshot without checking the `evidence` permission enforced by the dedicated evidence endpoint; full evidence is now only returned to sessions holding that permission. SSE connections were unbounded, so an account holder could exhaust the HTTP worker pool with long-lived streams; the new `web-api.max-sse-clients` setting (default 25) caps concurrent streams at registration time. Because EventSource cannot send custom headers, the full session token used to appear in the URL where access logs could capture it; the browser now exchanges it at `/api/stream-token` for a two-minute, read-only stream token restricted to `/api/events`, revoked on logout. All responses now carry `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy` and a restrictive `Content-Security-Policy`, and the front end escapes category names, colours and staff options. Command permissions, storage paths and config write paths were reviewed with no privilege-escalation or path-traversal findings.

**安全**
- `WebApiServer#readLimited` 流式读取请求体，最多读取 `max-body-bytes + 1` 字节；超限返回 413 `payload_too_large`，避免无认证的大 body 内存耗尽。
- 举报详情仅在会话具备 `evidence` 权限时附加完整证据；`full-evidence` 端点原有权限校验保持不变。
- 新增 `web-api.max-sse-clients`（1–200，默认 25）与 `WebSseHub` 的带上限注册，连接满时返回 503；新配置键已接入 `ConfigLoader`，旧配置无需修改。
- 新增 `/api/stream-token`：用会话 token 换取 120 秒有效、只能访问 `/api/events` 的只读 token；`WebAuth` 在会话过期、退出登录与失效全部会话时同步清理流 token。前端 `startSse` 改为换取流 token 后再建立 EventSource，并在错误时重新换取而非复用旧 token。
- 所有 HTTP 响应增加 `nosniff` / `DENY` / `no-referrer` / CSP 头，降低 MIME 嗅探、点击劫持与跨站数据外带风险。
- 前端 `escapeHTML` 覆盖分类名、指派对象与角色名；分类颜色新增 `safeColor` 白名单（仅允许 `#RGB` / `#RRGGBB` 等十六进制值），防止配置值注入 CSS。

**审计结论**
- 静态页面只服务 `/` 与 `/index.html`，无路径穿越；证据文件名只由数字举报 ID 拼成，也不受玩家名控制。
- 登录限流按真实远端 IP 而非可伪造的 `X-Forwarded-For` 计数，摘要比较为常量时间；token 由 `SecureRandom` 生成。
- 所有写操作仍强制校验对应权限键（`admin` / `close` / `assign` / `delete` / `config` / `watch` / `maintenance`），并调度到服务器主线程复用服务层；`/reports` 与 `/report` 命令的权限默认值保持 `op` / `true` 不变。
- 剩余建议（未改动，避免破坏现有配置）：账号密码当前仍为无盐 SHA-256，若用于公网建议改用专用密码哈希并限制绑定地址；前端 token 存于 `localStorage`，若担心 XSS 残留可改用 `sessionStorage`。

**测试**
- 新增 `WebSecurityTest`（6 项）：请求体边界与最大读取字节数、流 token 的只读性/过期/退出吊销、SSE 上限钳制。
- `./gradlew test build` 全绿，359 项测试通过；内嵌 JavaScript `node --check` 通过。

### 浏览器网页管理后台（功能 / 安全，2026-12-05）

ReportDesk 1.3.0（未发布）新增插件内置的浏览器管理后台：插件启动时内嵌 HTTP 服务并托管单文件网页，管理员访问 `http://localhost:8888` 即可在浏览器中审核举报、查看玩家档案与统计、维护关注列表、查阅审计日志、热改配置与执行维护操作。所有读写都通过 REST API 调用既有 `ReportService` / `WatchlistService` / `ConfigEditService` 等服务层，网页侧不再包含任何虚构数据；写操作统一调度到服务器主线程，审计与存储沿用既有异步路径。页面按用户要求移除了「提交举报」「我的举报」与「传送到目标」三类管理员不需要的入口，改用 SSE 在举报新增、状态变化和配置变更时自动刷新。浏览器账号独立于 Minecraft 账号，只保存 SHA-256 摘要；未配置账号时首次启动生成随机临时密码并仅在控制台打印一次。默认仅绑定 `127.0.0.1`，管理员可显式改为 `0.0.0.0` 以开放局域网 / 公网访问，并配合账号密码、限流与自身防火墙策略使用。

ReportDesk 1.3.0 (unreleased) adds a built-in browser admin console: the plugin starts an embedded HTTP server and hosts a self-contained page, so administrators can open `http://localhost:8888` to review reports, inspect player profiles and analytics, manage the watchlist, read the audit log, hot-edit configuration and run maintenance tasks. Every read and write goes through REST endpoints that delegate to the existing `ReportService` / `WatchlistService` / `ConfigEditService` layer; the page contains no mock data, writes are dispatched to the server thread, and auditing/storage keep using the established asynchronous paths. Per request the "submit report", "my reports" and "teleport to target" entries were removed, and SSE now refreshes the console automatically on new reports, status changes and config edits. Browser accounts are separate from Minecraft accounts and are stored only as SHA-256 digests; when none are configured the plugin generates a random bootstrap password and prints it once to the console. The listener binds to `127.0.0.1` by default; operators may explicitly set `0.0.0.0` for LAN/public access together with accounts, rate limits and their own firewall policy.

**新增**
- `com.reportdesk.web` 包：`WebApiServer`（JDK 内置 `HttpServer`，零新增依赖）、`WebApiConfig`、`WebAuth`、`WebDto`、`WebSseHub`。提供登录 / 会话、举报队列与详情、受理 / 释放 / 指派 / 转派 / 结案 / 重开 / 删除 / 备注 / 回复、批量结案、玩家档案、关注列表、审计、配置读写、维护操作、CSV 导出与 SSE 事件流。
- `src/main/resources/web/index.html`：插件自带网页后台，复用现有视觉样式，所有视图均从真实 API 取数；`web-api.snapshot-limit` 控制一次性传输的举报上限。
- `config.yml` 新增 `web-api` 段：`enabled`（默认 `true`）、`bind`（默认 `127.0.0.1`）、`port`（默认 `8888`）、`sse-enabled` / `sse-heartbeat-seconds`、`token-ttl-minutes`、`rate-limit-per-minute`、`login-limit-per-minute`、`max-body-bytes`、`page-size`、`snapshot-limit`、`accounts`。旧配置文件启动时自动补齐缺失键，不覆盖已有值。
- `ReportService` / `WatchlistService` 增加非 Player 身份的重载，网页操作与游戏内命令共用同一套校验、通知与审计规则；`ReportDeskPlugin#auditActor` 提供非玩家操作者的异步审计入口。

**优化**
- SSE 事件写入串行化到专用单线程池，慢客户端不会阻塞服务器主线程；HTTP 请求线程池改为可增长线程池，避免多个 SSE 连接占满请求处理。
- 所有涉及 Bukkit 状态的写入与查询统一经 `callOnMain` 调度到服务器线程并带超时保护；静态页面与存储读取只发生在 HTTP 工作线程。
- 前端保留既有 CSS 与交互结构，仅替换数据层；筛选、分页、图表与详情抽屉继续在浏览器本地渲染，服务端只提供数据。

**修复**
- 消除原 HTML 中 `mulberry32` 伪随机数据、硬编码 `admin/admin123` 与 `moderator/mod123` 账号、虚构举报 / 审计 / 关注列表，全部改为服务器真实数据。
- 按需求删除「提交举报」「我的举报」导航与视图，以及详情抽屉中的「传送」按钮和对应处理分支。
- 修复新增非 Player 审计重载后 `plugin.audit(..., null, ...)` 的重载歧义，统一为 `auditActor`；修复 `bulkClose` web 重载中的残留 Player 变量引用。

**配置**
- 新增 `web-api` 配置段及全部阈值（端口、绑定地址、TTL、限流、请求体上限、分页、SSE 心跳、快照上限），代码中无业务魔法数；账号密码仅接受 64 位 SHA-256 摘要。
- `.gitignore` 忽略本地助手工作区数据目录 `.workbuddy-ai/`，避免开发笔记进入版本库。

**安全**
- 浏览器账号与权限键（`admin` / `close` / `assign` / `delete` / `config` / `watch` / `evidence` / `maintenance`）独立于 Minecraft 权限；每个会话有请求限流，每个来源 IP 有登录失败限流，token 过期自动清理，摘要比对使用常量时间算法。
- SSE 仅通过仅读事件的 query token 建立连接；默认仅监听回环地址，开放 `0.0.0.0` 需管理员显式配置。

**测试**
- `./gradlew test build` 全绿；生成页通过 JavaScript 语法检查与 DOM 引用一致性检查；构建产物 `ReportDesk-1.0.0.jar` 已确认包含 `web/index.html` 与更新后的 `config.yml`。

### 游戏内 GUI 面板优化（优化 / 体验，2026-12-05）

ReportDesk 1.3.0（未发布）对游戏内 GUI 做了一轮覆盖管理主流程的体验优化。管理详情面板现在按举报状态与管理员权限实时判定每个操作是否可用：可执行的「受理 / 结案 / 下一个待处理」等主操作带统一的发光高亮，不可用的操作改为灰色物品并给出本地化原因（无权限、状态不符、目标离线、无待处理项），不再出现“看起来能点、点了才报错”的情况。管理 Hub 中「举报队列」在有未结举报时高亮，「快速处理」在有超时项时高亮，「配置中心」在有未保存改动时高亮；队列中紧急或超时条目同样获得高亮。举报提交确认页的「提交」、结案页的「成立」以及删除确认页的按钮也统一了视觉层级。动作可用性判定被提取为不依赖 Bukkit 的纯函数，并由 6 个新增单元测试覆盖；新增的一条提示文案已同步进全部 12 种语言。

ReportDesk 1.3.0 (unreleased) applies a usability pass across the main in-game GUI flows. The report detail panel now derives every action's availability from the report state and the viewer's permissions: executable primary actions (claim / close / next open report) share a consistent glow, while unavailable actions become grey items with a localized reason (no permission, wrong state, target offline, no open reports) instead of looking clickable and only failing on click. In the admin hub, "reports" highlights when open reports exist, "quick next" highlights when anything is overdue, and "config" highlights when there are unsaved edits; urgent or overdue rows in the queue are highlighted too. The report submission confirm button, the RESOLVED verdict and the delete-confirmation buttons now follow the same visual hierarchy. The availability rule is extracted into a Bukkit-free pure function covered by six new unit tests, and the one new hint string is translated into all 12 bundled languages.

**优化**
- `GuiService` 新增统一按钮样式助手：主操作 / 危险操作带发光效果，不可用操作灰显；所有改动只影响物品的外观与 lore，不改变命令、权限与业务规则。
- 管理详情面板按状态与权限渲染动作按钮：`claim` 仅 OPEN 可用，`release` 仅 CLAIMED 可用，`close` 仅未结案可用，`reopen` 仅已结案可用，`teleport` 需目标在线，删除与下一个按钮按各自条件灰显。
- 管理 Hub 与举报队列增加“有工作要做”的视觉提示，管理员无需逐个打开面板确认。
- 举报提交确认、结案与删除确认页的按钮采用同一视觉层级，降低误点风险。

**i18n**
- 新增 `gui.action-wrong-state`，同步进入全部 12 个 `lang/*.yml`；其余灰显原因复用既有的 `general.no-permission` / `general.target-offline` / `general.no-open-reports`。

**测试**
- 新增 `GuiServiceActionStateTest`（6 项），覆盖状态互斥、权限优先级、目标离线与无后续举报等分支；`./gradlew test build` 全绿，`MessagesTest` 的全键全语言校验通过。

### 游戏内 GUI 版式重排（优化 / 体验，2026-12-05）

ReportDesk 1.3.0（未发布）对游戏内举报管理面板做了一次真正的版式重排。举报队列把「筛选 / 超时 / 统计 / 搜索 / 下一个待处理」五个工具从外框移到卡片内部的专属工具栏行，举报卡片改为三行连续内容区，底部导航新增独立页码指示器，玩家无需悬停箭头即可知道当前页。举报详情面板从原先零散的槽位重排为「身份行 / 内容行 / 主操作行 / 次级操作行」四段：优先级、状态与目标卡片位于顶部，举报内容、证据、备注与聊天复核集中在第二行，主要审核动作排在第三行，回复与删除放在第四行。渲染与点击处理现在共用同一组命名槽位常量，并新增纯函数测试约束工具栏与内容区不重叠、详情槽位互不冲突且全部落在卡片内。

ReportDesk 1.3.0 (unreleased) applies a structural layout pass to the in-game report management panels. The report queue moves its five tools (filter / overdue / stats / search / next open) from the outer frame into a dedicated toolbar row inside the card, gives report entries a continuous three-row content area, and adds a dedicated page counter to the bottom bar so the current position is visible without hovering an arrow. The report detail panel is regrouped into four rows — identity, content, primary actions and secondary actions: priority, status and target sit at the top, report content / evidence / notes / chat review are grouped in the second row, core moderation actions occupy the third row, and replies / delete move to the fourth. Rendering and click handling now share one set of named slot constants, and new pure-function tests assert that the toolbar never overlaps the content grid and that every detail slot is unique and inside the card.

**优化**
- 举报队列新增 `TOOLBAR_*` 工具栏槽位（10/11/12/14/16）与 `CONTENT_GRID` 三行内容区（19–43），工具集中在卡片顶部、举报条目连续排列。
- 举报详情面板新增 `DETAIL_*` 命名槽位常量，按身份 / 内容 / 主操作 / 次级操作四行重排，渲染与点击同步使用常量，避免移动按钮时漏改点击分支。
- `pageNavigation` 在槽位 46 增加独立页码物品，上一页 / 下一页箭头保留原有 lore。

**修复**
- 修复举报详情「下一个待处理」按钮原先位于槽位 36（边框列）的问题，改为槽位 37 的卡片内部按钮。

**测试**
- `GuiServiceFrameTest` 新增 3 项纯函数测试：工具栏与内容网格不重叠、详情槽位唯一且不落在边框上、详情四行顺序符合身份→内容→操作。
- `./gradlew test build` 全绿，353 项测试全部通过，无失败、无错误、无跳过。

### 游戏内配置覆盖补全 + 配置键索引 O(1)（配置 / 性能，2026-12-05）

ReportDesk 1.3.0（未发布）补全了「config.yml 可改项 vs 游戏内可改项」的两处遗漏，并把在线配置编辑器的键查找从线性扫描优化为 O(1)。经逐项核对 `PluginConfig` / `ConfigLoader` 的全部可配置项与 `ConfigKeys` 注册表，确认 `bedrock-forms.enabled`（基岩版表单总开关）与 `post-process.max-per-command`（结案后一键处罚 / 奖励的单条模板长度上限）此前只存在于 config.yml、无法在 `/reports config set` 或管理 GUI 里热改，本批次将其注册为可热切换键并补齐 12 语言 `config-label` / `config-desc`（其中 `bedrock-forms` 成为首个带本地化的新 section）。同时 `ConfigKeys` 在类加载时预建「路径 → 键」与「区段 → 键组」两张索引，`find` / `sections` / `inSection` 由每次 O(n) 全表扫描降为 O(1)，键对象与语义完全不变；四类「结构项」（举报分类、处罚 / 奖励命令列表、违禁词）维持既有设计仅文件可编辑，不变。

ReportDesk 1.3.0 (unreleased) closes two gaps between "editable in config.yml" and "editable in game" and makes the online config editor's key lookup O(1). After cross-checking every configurable field in `PluginConfig` / `ConfigLoader` against the `ConfigKeys` registry, two scalar keys were found to be file-only: `bedrock-forms.enabled` (Bedrock-forms master switch) and `post-process.max-per-command` (per-template length cap for the post-processing panel). Both are now registered as hot-reloadable keys with full 12-language `config-label` / `config-desc` coverage (`bedrock-forms` becomes the first new section carrying localized text). In the same batch, `ConfigKeys` pre-builds two class-load-time indexes (path -> key and section -> key-group) so `find` / `sections` / `inSection` drop from an O(n) scan of every registered key to O(1), with the key objects and semantics unchanged; the four "structural" settings (report categories, punishment / reward command lists, blocked words) remain intentionally file-only.

**配置**
- 新增 2 个可热切换配置键：`bedrock-forms.enabled`（boolean）、`post-process.max-per-command`（integer，钳制 1–2000），进 `ConfigKeys` 注册，游戏内 `/reports config set` 与管理 GUI 均可即时修改，`config-label` / `config-desc` 补全 `zh_CN` / `en_US`。
- `bedrock-forms` 成为首个带本地化的新 section：`section` / `section-desc` 在 `zh_CN` / `en_US` 各补 label + desc，`ConfigLabelsTest` 全键全 section 校验通过。
- 结构项（`reports.categories.*`、`punishments.*-commands`、`post-process.*-commands`、`security.blocked-words`）维持有意 file-only 设计，不变。

**优化**
- `ConfigKeys` 类加载时预建 `BY_PATH`（路径 → 键）与 `BY_SECTION`（区段 → 键组）两张不可变索引；`find` 改单探针、`sections` / `inSection` 直接取分组，取代每次对全表流式过滤。键注册表顺序、`ConfigKey` 实例与既有行为均不变。

**测试**
- `PostProcessConfigTest` 新增 `postProcessMaxPerCommandAndBedrockFormsAreReloadableConfigKeys`（断言两键可 `find`、类型正确、非 restart、`bedrock-forms` 区段可达）；`ConfigKeysTest`（路径唯一且可读默认配置）与 `ConfigLabelsTest`（全键全 section 本地化）既有用例保持通过。`./gradlew clean test build` 全绿。

### 性能优化：静态文案渲染缓存 + 未处理举报数 O(1)（性能，2026-12-05）

ReportDesk 1.3.0（未发布）对两条高频热点路径做了性能优化，均保持**零行为变化**（纯优化，输出与既有完全一致）。其一，GUI 每次开面板 / 翻页 / 刷新列表都会把同一批**静态**文案（物品名、固定 lore、按钮文字）反复交给 MiniMessage 解析并序列化成 legacy 字符串，属于纯重复计算；现在 `Messages` 增加一个线程安全的静态文案渲染缓存，按模板文本复用已解析的 `Component`，把每次面板的数百次重复解析收敛为每模板一次（带占位符的动态文案不走缓存，行为不变）。其二，「未处理举报数」`ReportRepository#openCount` 过去每次都对全部目标分组求和（O(目标数)），而管理详情 / verdict 屏的「下一条未处理」徽标每次开面板都要读它；现在改为在 `indexOpenAdd` / `indexOpenRemove` 两个唯一增减入口上维护一个原子计数器，查询降为 O(1)。

ReportDesk 1.3.0 (unreleased) optimises two hot paths with **zero behavioural change** (pure performance, output identical to before). First, the GUI re-parses and re-serialises the same batch of **static** strings (item names, fixed lore, button labels) through MiniMessage on every panel open / page turn / list refresh — pure redundant work; `Messages` now carries a thread-safe static-render cache that reuses the parsed `Component` by template text, collapsing hundreds of identical parses per panel into one per template (placeholder-bearing dynamic renders bypass the cache and are unchanged). Second, the open-report count (`ReportRepository#openCount`) previously summed every target group (O(targets)) and is read on every admin detail / verdict screen for the "next open" badge; it is now an atomic counter maintained at the two only mutators (`indexOpenAdd` / `indexOpenRemove`), reducing the query to O(1).

**优化**
- `Messages` 静态文案渲染缓存：`renderComponent` 的空占位符分支（`placeholders` 为空，即固定文案）改为 `STATIC_COMPONENT_CACHE.computeIfAbsent(template, ...)`，按模板文本复用已解析的 `Component`；解析失败回退为纯文本并同样缓存（坏行只解析一次）。带占位符的动态文案（举报详情、时间戳、玩家名等）保持原逐次渲染，**输出与优化前逐字节一致**。
- `ReportRepository#openCount` O(1)：新增 `AtomicLong openCounter`，在 `indexOpenAdd`（`incrementAndGet`）与 `indexOpenRemove`（仅在实际移除时 `decrementAndGet`）维护；查询直接读计数器，替代过去遍历 `openByTarget.values()` 的 O(目标数) 求和。计数与既有 `openByTarget` 索引严格同步，语义不变。

**测试**
- `./gradlew test build` 全绿（343 项）；`ReportRepositoryTest`（含 `openIndexFollowsStatusChanges` / `removingAReportDecrementsBothIndexes` / `findOpenDuplicate...`）与 `MessagesTest`（静态渲染 / 占位符渲染 / 前缀拼接）既有用例全部保持通过，证明两条优化路径无行为回归。

**门控**
- 两条优化均为纯性能改动，不新增配置项、不改变默认值；静态缓存为进程内 `ConcurrentHashMap`，语言重载时旧 `Messages` 实例随 GC 回收、新实例建空缓存，无泄漏。

### 一键处罚 / 奖励面板健壮性修复 + 通知 Folia region 路由（修复 / 安全，2026-12-05）

ReportDesk 1.3.0（未发布）修复了一键「处罚 / 奖励」面板的三处健壮性问题，并对管理通知的 Folia region 线程模型做了一致性强化。三处修复：其一，「一键全部执行」按钮过去没有记忆已执行状态，管理员在 300ms 管理冷却过后再次点击会把封禁 / 扣物等预设命令**重复执行**，现改为把每侧的完成标记挂在 `ReportDeskHolder` 上，执行后该侧按钮置灰为「已执行」且再次点击不再下发命令；其二，面板每条命令过去只写一条「共 N 条」的合并审计，无法追溯到底执行了哪几条，现改为**逐条**写审计并记录解析后的具体命令，与 `PunishmentService` 的审计粒度对齐；其三，`execute` 过去无论主线程与否都返回「计划条数」，现主线程（GUI 正常路径）返回**实际执行数**，音效与提示更准确。同时对 `NotificationService#sendStaff` 做 Folia region 路由：玩家侧 `sendMessage` 现在按管理员逐一投递到各自 region（与 `playStaffSound` 既有模式一致），控制台消息保持全局线程，消除 Folia 上跨 region 发聊天消息的 region 违规。

ReportDesk 1.3.0 (unreleased) hardens the one-click "punish / reward" post-processing panel with three fixes and strengthens Folia region-thread consistency in admin notifications. The three fixes: (1) the "run all" button previously kept no executed-state, so after the 300 ms admin cooldown an admin could re-click and **re-execute** ban/inventory-type commands; the per-side done flag is now carried on the `ReportDeskHolder`, and after execution the button is dimmed to "already executed" so a second click dispatches nothing; (2) the panel previously wrote a single consolidated "N commands" audit line that could not trace which commands actually ran, and now writes **one audit line per command** with the resolved command, matching `PunishmentService` granularity; (3) `execute` previously returned the "planned" count regardless of thread, and now returns the **actual executed count** on the main thread (the normal GUI path), making the sound and message accurate. In addition, `NotificationService#sendStaff` now routes player `sendMessage` calls per admin to their owning region on Folia (mirroring the existing `playStaffSound` pattern), while the console message stays on the global thread, removing the cross-region chat-send region violation.

**修复**
- 一键处罚 / 奖励面板防重复执行：`openPostProcess` 增加 `punishDone` / `rewardDone` 参数，`clickPostProcess` 把每侧完成状态存进 `ReportDeskHolder`（`punish-done` / `reward-done`）；已执行的一侧按钮渲染为灰色 `GRAY_DYE` 并在 lore 追加「已执行」提示（新键 `gui.post-process-already-executed`），再次点击仅重开面板、不下发命令。
- `PostProcessService#execute` 审计粒度对齐 `PunishmentService`：每条命令解析成功后各写一条 `POST_PROCESS_PUNISH` / `POST_PROCESS_REWARD` 审计（含解析后的具体命令），替代过去单一的 `commands=N` 合并条目。
- `PostProcessService#execute` 返回值语义修正：主线程（GUI 正常路径）同步执行并返回**实际执行数**；离主线程时调度到下一 tick 并返回**计划数**（Javadoc 已说明两种语义）。
- `NotificationService#sendStaff` Folia region 路由：管理员侧 `sendMessage` 经 `TaskScheduler#forPlayer` 投递到各自 region；控制台 `sendMessage` 保持全局线程（非实体，Folia 上安全）。与 `playStaffSound` 既有模式一致，非 Folia 核心零行为变化。

**i18n**
- 新增 1 个 GUI 文案键 `gui.post-process-already-executed`，同步进入全部 12 个 `lang/*.yml`（`MessagesTest` 键完整性校验通过）。

**测试**
- `./gradlew clean test build` 全绿（343 项）；`GuiServicePostProcessTest` / `PostProcessServiceTest` / `PostProcessConfigTest` 既有用例全部保持通过。

**安全**
- 面板执行仍走 `reportdesk.admin.close` 权限 + 300ms 管理限流 + 异步审计（AGENTS 第 6 / 7 条）；防重复执行消除了封禁 / 扣物类命令被误触重复执行的风险。

### 结案后一键「处罚 / 奖励」操作面板（P2#21，增强层，2026-12-05）

ReportDesk 1.3.0（未发布）新增「结案后一键操作面板」：当管理员把某条举报判为**成立（RESOLVED）**、且增强层 `post-process.enabled` 开启并配置了至少一条模板时，关单完成后会立即弹出一个确认面板——上半区是**对「被举报玩家」的预设处罚模板**，下半区是**对「举报人」的预设奖励模板**，管理员可分别「一键全部执行」，也可以直接**跳过**（不执行任何命令）。面板沿用既有的三层卡片边框与统一导航栏；每条执行都会写异步审计日志（`POST_PROCESS_PUNISH` / `POST_PROCESS_REWARD`）。该层默认关闭、入口仅一次开关判断即短路，关闭时关单行为与旧版完全一致。

ReportDesk 1.3.0 (unreleased) adds a post-closure one-click action panel: when an admin resolves a report as **RESOLVED** and the enhancement layer `post-process.enabled` is on with at least one template configured, a confirmation panel pops up right after the report is closed — the top half shows **preset punishment templates for the reported player**, the bottom half shows **preset reward templates for the reporter**; the admin can "run all" each independently or simply **skip** (executing nothing). The panel reuses the existing three-tier card frame and shared navigation bar; every execution writes an asynchronous audit entry (`POST_PROCESS_PUNISH` / `POST_PROCESS_REWARD`). The layer is off by default, short-circuits on a single switch check, and closing a report behaves exactly as before when disabled.

**新增**
- `post-process` 配置段：`enabled`（默认 `false`，可热切换的总开关）、`punishment-commands`（对被举报玩家 `%player%` 的处罚模板列表）、`reward-commands`（对举报玩家 `%reporter%` 的奖励模板列表）、`max-per-command`（单条模板长度上限，默认 200，非法值回退）。命令占位符与 `PunishmentService` 一致并额外支持 `%reporter%`：`%player% %reporter% %reason% %id% %staff% %verdict% %category%`。
- `PostProcessService`（`com.reportdesk.service`）：`enabled()` / `hasAny()` / `punishmentCommands()` / `rewardCommands()` / `commands(Role)` / `execute(Role, Report, Verdict, Player)`。执行在主线程分发（离主线程则调度回主线程，与 `PunishmentService` 同口径），每条命令替换占位符后 `dispatchCommand` 并发一条异步审计；命令列表为空或举报为 null 时直接返回 0，不产生副作用。
- `PostProcessService.Role` 枚举：`PUNISH`（对 `%player%` 执行处罚模板）/ `REWARD`（对 `%reporter%` 执行奖励模板）。
- GUI：`ReportDeskHolder.Type.POST_PROCESS` 新类型 + `GuiService#openPostProcess(player, report, verdict, staffName)` 渲染面板、`GuiService#clickPostProcess` 处理点击。版式：槽 4 信息卡（#id / 被举报玩家 / 举报人）；处罚区 10 标签 + 11–15 最多 5 条模板 + 38「一键处罚全部」；奖励区 19 标签 + 20–24 最多 5 条模板 + 42「一键奖励全部」；40「跳过」、48 返回详情、50 关闭。某区无模板时整区（标签 + 按钮）不渲染。超 5 条时按钮 lore 追加「另有 N 条将全部执行」。
- 触发时机：`GuiService#clickVerdict` 在 `close` 成功且裁决为 `RESOLVED` 且 `postProcessAvailable()` 为真时改弹本面板，否则走原有 `afterDetailAction`。非 RESOLVED 裁决（REJECTED / DUPLICATE / INSUFFICIENT）不弹面板，行为与旧版逐字节一致。

**门控**
- `postProcessAvailable()` 为单次布尔判断（`postProcess().enabled() && postProcess().hasAny()`）：增强层默认关闭（AGENTS 第 5 条），关闭或空模板时入口一次判断即返回，不渲染、不分配、不做额外计算。

**安全**
- 面板点击走 `handleClick` 的 `POST_PROCESS` 分支，`isAdminType` 纳入 `POST_PROCESS`，因此非管理员打开即被拒；「一键执行」额外需 `reportdesk.admin.close` 权限 + `adminActionAllowed`（300ms 管理限流，AGENTS 第 6 条）。跳过 / 返回 / 关闭无需额外权限。每条命令执行经 `plugin.audit` 异步落盘（AGENTS 第 7 条），主线程零存储 IO。

**配置**
- 新增 4 个配置项（`post-process.enabled` / `punishment-commands` / `reward-commands` / `max-per-command`）均提供默认值与非法值回退；总开关 `post-process.enabled` 进 `ConfigKeys` 注册为热切换布尔键（非 restart），命令列表为结构项与 `punishments` 一致不进逐条编辑器。

**i18n**
- 新增 21 个 GUI 文案键（`gui.post-process-*`）同步进入全部 12 个 `lang/*.yml`（`MessagesTest` 键完整性校验通过）；`zh_CN` / `en_US` 额外补 `post-process.enabled` 的 config-label 与 config-desc、`post-process` 段的 section / section-desc。

**测试**
- 新增 `PostProcessConfigTest`（5 项：默认关闭且无模板、bundled 配置零告警、enabled 与模板读取、`max-per-command` 越界钳制到 [1,2000]、`post-process.enabled` 是可热切换键且归入 post-process 段）。
- 新增 `PostProcessServiceTest`（5 项：全占位符替换、前导 `/` 去除、null 裁决/操作人渲染为空串、裁决小写化、多行详情压平为单行）。
- 新增 `GuiServicePostProcessTest`（4 项：模板槽位保持在卡片内容区、操作按钮保持在导航栏上一行、标签不落在边框上、16 个槽位属主互不冲突）。
- 全量 `./gradlew test build` 通过（343 项）。

ReportDesk 1.3.0 (unreleased) adds a manual post-processing action layer (P2#21, enhancement, off by default). When a staff member closes a report as RESOLVED and `post-process.enabled` is true with at least one template configured, a confirmation panel opens immediately after the close: the top half lists preset punishment templates run against the reported player (`%player%`) and the bottom half lists preset reward templates run against the reporter (`%reporter%`). Each side has a "run all" button that executes every configured command in sequence; a "skip" button closes the panel without running anything. The panel reuses the shared three-tier card frame and bottom navigation bar, so it looks identical to every other ReportDesk menu. Every executed command is audited asynchronously (`POST_PROCESS_PUNISH` / `POST_PROCESS_REWARD`). Non-RESOLVED verdicts (REJECTED / DUPLICATE / INSUFFICIENT) and a disabled or empty layer fall through to the original `afterDetailAction` path, so the default behaviour is byte-for-byte unchanged.

Configuration is fully driven by the new `post-process` section of `config.yml`: `enabled` (hot-reloadable master switch, default `false`), `punishment-commands` and `reward-commands` (structural command lists with the same placeholder set as `PunishmentService` plus `%reporter%`), and `max-per-command` (per-template character cap, default 200, clamped to `[1, 2000]`). The command lists are structural settings, exactly like `punishments.resolved-commands`, and therefore do not enter the in-game per-key editor; only the master switch is registered in `ConfigKeys` as a reloadable boolean.

The new service class `PostProcessService` (in `com.reportdesk.service`) exposes `enabled()`, `hasAny()`, `commands(Role)` and `execute(Role, Report, Verdict, Player)` and is wired into the plugin as `plugin.postProcess()`. Execution mirrors `PunishmentService`: commands are dispatched on the main thread (or scheduled back onto it when called off-thread), and audit entries are written asynchronously through `plugin.audit`. The GUI surface adds `ReportDeskHolder.Type.POST_PROCESS`, a `postProcessAvailable()` single-boolean gate (AGENTS rule 5), and the render/click methods `openPostProcess` / `clickPostProcess` with the slot constants `POST_PROCESS_PUNISH_SLOTS` / `POST_PROCESS_REWARD_SLOTS` / `POST_PROCESS_PUNISH_ALL` / `POST_PROCESS_REWARD_ALL` / `POST_PROCESS_SKIP`. Twenty-one new GUI message keys ship in all 12 `lang/*.yml` files, and `zh_CN` / `en_US` additionally carry the config-editor label/description for the new key.

### 拖拽取消加固 + 回归测试（GUI 面板事件，修复，2026-12-05）

ReportDesk 1.3.0（未发布）加强了 GUI 面板的事件安全性：`GuiClickListener` 的拖拽处理（`onDrag`）过去带 `ignoreCancelled = true`，当其它插件或服务端先把拖拽事件取消时，本插件会**跳过**拖拽处理、不重新取消，导致面板物品在某些时序下**仍可被拖走**。本批次把 `onDrag` 改为无条件必触发（与 `onClick` 一致），并补上回归测试，杜绝"能随意拖拽、点了没反应"这类面板失控。

ReportDesk 1.3.0 (unreleased) hardens the GUI panel event safety: the drag handler (`onDrag`) previously used `ignoreCancelled = true`, so when another plugin or the server cancelled a drag event first, ReportDesk skipped its handler and never re-cancelled — leaving panel items draggable under some timing. This batch makes `onDrag` run unconditionally (matching `onClick`) and adds a regression test so panels can never end up free-draggable or click-dead.

**修复**
- `GuiClickListener#onDrag` 去掉 `ignoreCancelled = true`：无论事件是否已被上游取消，都进入处理并对 ReportDesk 库存重新 `setCancelled(true)`，保证面板物品在任何时序下都不可被拖入/拖出。

**测试**
- `GuiClickListenerTest` 新增 `dragHandlerReCancelsEvenWhenTheEventWasAlreadyCancelled`：反射断言 `onDrag` 的 `ignoreCancelled` 必须为 false（与既有的 `onClick` 断言同源），未来若被改回 `true` 立即测试失败。全量 `./gradlew test build` 通过。

### GUI 面板视觉升级（双色卡片边框 + 可配置边框材质，2026-12-05）

ReportDesk 1.3.0（未发布）对 GUI 面板做了视觉升级：把过去所有菜单统一的"整块深灰玻璃"填充位，改为**三层卡片边框**——四个外角用白色高光玻璃斜切倒角（最亮层，让卡片四角更精致），外圈用与品牌色（ReportDesk 前缀的青蓝渐变）呼应的浅蓝玻璃，内容区之外的内部背景用柔和的浅灰玻璃，让每个面板读起来像一个带高光边框的卡片，内容物品不再沉进一片同色玻璃里。边框、内部背景与四角高光材质均可通过 `config.yml` 配置，非法材质名在启动时告警并安全回退到内置默认。

ReportDesk 1.3.0 (unreleased) upgrades the GUI panel visuals: the previously uniform dark-gray glass filler across every menu is replaced with a **three-tier card frame** — the four outer corners in a crisp white-glass bevel (the brightest tier, refining the card edges), an outer perimeter in light blue that echoes the brand cyan-blue prefix gradient, and a soft light-gray interior background outside the content area — so each panel reads as one bordered card with a beveled edge and content items no longer sink into a sea of one color. The border, interior and corner-bevel materials are all configurable in `config.yml`, and an invalid material name warns at startup and safely falls back to the built-in defaults.

**新增**
- 三层卡片边框：`GuiService#fill` 现按 54 格箱子分三层填充——四个外角用**白色高光玻璃**做斜切倒角（最亮层，让卡片四角像被高光斜切、整体更精致），外圈（首行、末行、每行首/末列）填充品牌浅蓝玻璃，内容区之外的内部背景填充浅灰玻璃，取代旧的统一 `GRAY_STAINED_GLASS_PANE`。
- 三个可配置外观项：`gui.frame-border-material`（默认 `LIGHT_BLUE_STAINED_GLASS_PANE`）、`gui.frame-panel-material`（默认 `LIGHT_GRAY_STAINED_GLASS_PANE`）、`gui.frame-corner-material`（默认 `WHITE_STAINED_GLASS_PANE`），均随 `config.yml` 默认值与非法值回退提供；reload 后新值即时生效，无需重启。

**优化**
- 抽出三个纯函数便于单测与复用：`GuiService#isFrameCorner(slot)`（判定四个外角）、`GuiService#isFrameBorder(slot)`（判定外圈）与 `GuiService#safeMaterial(name, fallback)`（材质名解析，非法/空安全回退）；`fill` 按「角 → 边 → 内部」三层最特化优先取材质，并按当前配置解析、缓存三个边框材质。
- 排版统一：7 个玩家侧分页列表（选玩家 / 选分类 / 选聊天 / 备注 / 对话 / 管理员聊天审阅 / 历史对话）过去从 0 号格起排、会顶穿卡片顶边框，现统一走 `listSlot` 进入卡片内的 7×4 网格，并用新helper `GuiService#actionReservedListCapacity`（取前 3 行 = 21 格）给分页大小封顶，让底行空出来放各屏操作按钮与导航条；卡片框顶边与四角高光在所有分页屏都保持干净。
- 详情/确认屏重排：举报详情「优先级/状态/目标」三卡、确认页「目标/分类/详情/聊天/编辑」概览条从顶边框行（0/2/4/6/8）移到卡片内（18/20/22 与 20/22/24/28/30），避免盖住新加的顶边与四角高光；`clickConfirm` 的聊天编辑按钮随卡位由 8 号格同步改为 30 号格。

**测试**
- 新增 `GuiServiceFrameTest`（9 项）：覆盖 54 格首/末行与中间行首末列的外圈判定、内部槽位判定、四个外角的高光判定（含「角必为边、边未必为角」的层级关系）、`actionReservedListCapacity` 保证底行不被列表项占用，以及材质名解析与空白/非法名回退。全量 `./gradlew test build` 通过（328 项）。

**配置**
- `config.yml` 的 `gui:` 段新增 `frame-border-material`、`frame-panel-material`、`frame-corner-material` 三项并附中文注释；`zh_CN`/`en_US` 补全对应的 config-label 与 config-desc。

### Leaves 服务端核心支持（新增，2026-12-05）

ReportDesk 1.3.0（未发布）新增 Leaves 服务端核心支持：Leaves（LeavesMC）为基于 Paper 的"修复原版特性"生电核心，其加载器在缺少可选的 `leaves-plugin.json` 时回退到 `paper-plugin.yml`，故 ReportDesk 通过随 jar 同发的 `paper-plugin.yml`（`api-version: '1.20'`）即可在 Leaves 上直接加载运行，无需任何额外描述符。本批次新增 `ServerCoreDetector` 运行时核心识别并在启动日志中报出当前核心，补齐了 README 与描述符注释中的 Leaves/Purpur 说明。

ReportDesk 1.3.0 (unreleased) adds Leaves server-core support. Because Leaves (LeavesMC, a Paper fork that restores vanilla mechanics) falls back to `paper-plugin.yml` when its optional `leaves-plugin.json` descriptor is absent, ReportDesk loads and runs on Leaves out of the box with no extra descriptor. This batch adds a `ServerCoreDetector` for runtime core identification, reports the detected core in the startup log, and documents the Leaves/Purpur story in the README and the descriptor header.

**新增**
- Leaves 服务端核心支持：确认并记录 ReportDesk 经 `paper-plugin.yml` 在 Leaves 上可直接加载运行（Leaves 与 Purpur 同属 Paper 分支，缺少 `leaves-plugin.json` 时加载器回退到 `paper-plugin.yml`）；线程模型上 Leaves 为单线程 Paper 语义，Folia region 路径经 `TaskScheduler` 反射探测在 Leaves 上自动关闭，无 region 违规。
- `com.reportdesk.util.ServerCoreDetector`：纯反射（零编译期依赖）识别 `Leaves / Folia / Purpur / Paper / Spigot / unknown` 六类核心。Leaves 用其专属 Feature API 类 `org.leavesmc.leaves.plugin.ServerFeatureManager` 强判定，Folia 走与 `TaskScheduler` 同源的 `getRegionScheduler` 探测；Purpur/Spigot 为尽力而为（缺标归入 Paper 系，与加载策略一致）；判定优先级 `Leaves > Folia > Purpur > Paper > Spigot > unknown`，各探针独立 `try/catch(Throwable)`，任一失败只使该探针为 false，绝不影响启动。
- `ReportDeskPlugin#onEnable()` 启动日志追加一行"检测到的服务端核心"（`server core: Leaves` 等），便于运维核对运行环境；为非本地化日志行，未改动 12 语言文件。

**文档**
- README「支持版本」核心列表由 `Spigot / Paper / Folia` 扩展为 `Spigot / Paper / Folia / Purpur / Leaves`，并新增 Leaves（Paper 分支、`leaves-plugin.json` 可选、`paper-plugin.yml` 回退）与 `ServerCoreDetector` 启动日志的说明。
- `ROADMAP.md` 新增 P2#19「Leaves 服务端核心支持 ✅」，并把面向 Leaves 1.21.4+ 的首级 `leaves-plugin.json`（可开 Mixin / AccessWidener）记为可选后续（因 `LeavesPluginMeta` 对 `api-version` 设 MINIMUM 门槛且本项目锁 `'1.20'`，默认不生成）。
- `paper-plugin.yml` 顶部注释补充"Paper / Folia / Purpur / Leaves 均以此描述符承载，Leaves 缺 `leaves-plugin.json` 时回退至此"。

**测试**
- 新增 `ServerCoreDetectorTest`（9 项）：Leaves/Folia/Purpur 各自强判定、纯 Paper 归入 Paper 系、Spigot 地线、headless 归 unknown、判定优先级、`label` 稳定性与 null 安全、真实探针在裸测试 JVM 上不抛异常（`detect()` 恒返回枚举常量）。全量测试 `./gradlew test build` 通过。

### Folia 区域线程模型修复（四核心兼容审计，2026-12-05）

**背景**
- 针对「1.20+ 与 Paper / Spigot / Folia / Purpur 四核心兼容」目标做全量审计（结论记录在 `bug.txt`）：1.20+ 版本与 Spigot/Paper/Purpur 路径经核实满足（双描述符 + 命令反射兜底 + 随包 relocate 库 + legacy 字符串边界）；Folia 上发现 7 处 region-thread 违规（bug.txt F-1 ~ F-7），本批次全部修复。

**修复**
- 聊天输入回调（F-1）：`ChatInputListener` 原经 `Bukkit.getScheduler().runTask` 回投全局线程，其 GUI 回调在 Folia 上违反实体 region 归属；改为 `TaskScheduler#forPlayer`，Folia 路由到玩家 region，Spigot/Paper/Purpur 退化为原行为。
- GUI 重开任务（F-2）：`GuiService#runSync` 异步读盘后重开 GUI（证据页/聊天审阅/审计页/配置结果/维护/清理/导出/Webhook 测试共 8 处调用点）原走全局线程；新增 region 感知重载 `runSync(Player, Runnable)` 经 `TaskScheduler#forEntity` 路由，8 处调用点全部迁移。
- 证据快照跨区读取（F-3）：`ReportService#finalizeNewReport` 在增强层开启时于举报人线程/全局线程读取目标玩家实体状态（位置/物品栏/健康/Ping）；Folia 上仅将快照采集延迟到目标 region 执行，优先级/通知/垃圾举报处理保持同步，非 Folia 核心零行为变化。
- Folia 调度方法选择（F-4）：`TaskScheduler` 解析 `runTaskForEntity` 时可能先命中 Callable 重载导致 Runnable 参数不匹配、全部路由静默退化为全局线程；改为精确 Runnable 重载优先、宽松匹配仅兜底。
- 离线实体守卫（F-5）：`TaskScheduler#forEntity` 前置 `isValid()` 判断，离线实体直接走全局调度器（任务内在线守卫自然短路），避免 Folia 调度异常路径。
- 管理跨区传送（F-6）：`/reports tp` 原在管理员 region 读取目标位置并跨区传送达；Folia 上改为「目标 region 读位置 → 管理员 region 执行传送」两跳，非 Folia 保持同步直传。
- 新举报提示音（F-7）：`NotificationService#playStaffSound`（默认开启）原在全局线程对全体管理员 `playSound`；Folia 上按管理员逐人路由到各自 region，非 Folia 保持同步。

**测试**
- 新增 `TaskSchedulerTest`（9 项）：Runnable 重载优先于 Callable、仅 Callable 构建的宽松兜底、2 参回退、未知调度器返回 null、Plugin 引导/World 引导/2 参三种参数构造、null 与失效实体及离线玩家回退全局调度器。全量 42 个测试类 310 用例通过（`./gradlew test build` 全绿）。

**文档**
- 新增 `bug.txt` 审计报告：四核心兼容结论 + F-1 ~ F-7 逐条现象/位置/修复说明。

ReportDesk (unreleased 1.3.0, continued) completes a four-core compatibility audit (Spigot / Paper / Folia / Purpur on 1.20+) and fixes all seven Folia region-thread violations it uncovered (documented in `bug.txt` as F-1 through F-7): the chat-input callback now routes to the player's owning region instead of the global thread; the eight async-then-reopen GUI flows gained a region-aware `runSync(Player, Runnable)`; evidence snapshot capture of the reported target is deferred to the target's region only on Folia; region-scheduler resolution now prefers the exact `Runnable` overload of `runTaskForEntity` so the Folia path can no longer silently degrade to global-thread scheduling; invalid or offline entities skip the region call; `/reports tp` reads the target location on the target's region before teleporting on the admin's region; and the default-on staff notification sound is routed per staff member to their own region. A new `TaskSchedulerTest` (9 cases) covers overload selection, argument construction and the legacy fallback; the full suite passes at 310 tests, and non-Folia cores keep byte-for-byte previous behaviour because every new branch is gated on `TaskScheduler#isFolia`.

**新增**
- 多人协作：指派与转派（ROADMAP P1#4）。`/reports assign <id> <admin>` 把未认领（OPEN）举报指派给指定在线管理员，举报随之进入 CLAIMED；对已认领举报重复指派同一管理员为幂等无副作用。`/reports transfer <id> <admin>` 在管理员之间移交认领，保留原认领时间（`claimedAt` 不变），处理时限（SLA）时间线不重置。
- 指派/转派被指派者定向提醒：staff 广播（`notifications.staff.enabled`）开启时随广播发送 `notify.staff-assigned` / `notify.staff-transferred`；广播关闭时按 `notifications.assign-notify-enabled`（默认 true）单独提醒被指派管理员，且被指派者未持有 staff 权限（`notifications.staff.permission`）时保持静音。
- 统计面板「人均处理量」：`/reports stats` 与管理员 GUI 统计页新增每名处理员的平均结案数（`ReportStats#perStaffClosed`，纯内存聚合，主线程零 IO）。

**配置**
- 新增 `notifications.assign-notify-enabled`（默认 true），进 `ConfigKeys` 注册，12 语言配置编辑器 label/desc 同步补齐。

**安全**
- 新权限节点 `reportdesk.admin.assign`（OP 默认）；指派/转派目标必须在线且持有 `reportdesk.admin`；非认领人转派需 `reportdesk.admin.close` 覆盖（控制台可覆盖）；沿用管理操作限流（`security.admin-cooldown-millis`）与审计日志（异步写入）。

**i18n**
- 新增 13 个文案键（admin ×9、notify ×2、gui.admin ×2 组）并同步进入全部 12 个 `lang/*.yml`（`MessagesTest` 1:1 结构校验通过）。

**测试**
- 新增 `ReportAssignmentServiceTest`（10 项：指派/幂等/冲突/终态拒绝/转派时间线保留/非属主需覆盖/控制台覆盖）；`ReportTest` 补 `withTransfer` 保留 `claimedAt` 用例；`ReportStatsTest` 补人均结案口径；`ConfigLoaderTest` 补新键默认值断言。

**新增**
- 智能优先级复盘（ROADMAP P1#6）：`/reports smart review [days]` 把已结案举报的 `smartScore` 与最终判定交叉统计，输出垃圾带精确率（被标记中实为垃圾占比）、召回率（真垃圾中被标记占比）、垃圾标记率与 0-100 十分档分布条；`[days]` 限定最近 N 天窗口（0/省略=全部，非法值拒绝）。纯只读、纯内存聚合（`SmartReviewStats.compute` 单遍、无 IO）；smart 层关闭时命令仅提示不计算（入口一次开关短路）。
- 队列排序新增第四项「按智能分」（`ReportFilter.SortOrder.SMART`）：管理 GUI 与玩家历史 GUI 的排序菜单循环为 最新→优先级→智能分→最旧；`/reports list` 支持 `smart` 排序词；未评分举报自然沉底。
- 「其它工具」页数据状态卡新增「垃圾标记率」一行：smart 层开启时显示全历史已评分结案的标记占比，关闭时显示「已关闭」、无数据时显示「无」（纯内存）。

**配置**
- （无新增键；复盘完全复用既有 `smart-priority` 阈值，不引入新业务魔法数）

**安全**
- `smart` 子命令沿用 `reportdesk.admin` 权限与操作限流；只读命令不落盘、不触发事件、不写审计（审计仅记录变更类操作）。

**i18n**
- 新增 11 个文案键（admin ×10、gui.filter-sort-smart ×1）与 1 行 misc-data-lore 垃圾标记率，同步进入全部 12 个 `lang/*.yml`（`MessagesTest` 1:1 结构校验通过）。

**测试**
- 新增 `SmartReviewStatsTest`（5 项：精确率/召回率/标记率口径、十分档分布、未评分与未结案排除、窗口过滤、空窗口除零安全）；`ReportFilterTest` 补 `smartSortKeepsHighestScoreFirstThenNewest`。

**新增**
- 生态互通：Java 事件面（ROADMAP P2#11）。在既有 `ReportPreSubmitEvent`（可取消，拦截提交）、`ReportSubmittedEvent`、`ReportStatusChangedEvent` 之上，新增 3 个专用生命周期事件：`ReportClaimedEvent`（认领/指派后，携带认领管理员）、`ReportClosedEvent`（结案后，携带裁决/结案管理员）、`ReportEvidenceCapturedEvent`（证据快照采集后）。全部主线程同步触发，监听器异常被隔离（try/catch Throwable），永不中断核心流程；未评分/未开启证据层时对应事件自然不触发。
- README 新增「API 事件与生态集成」章节：事件时机/可取消性一览表 + 结案联动处罚的 LuckPerms 监听器骨架（处罚命令走异步线程池、主线程零 IO）；同时把 `/reports` 子命令表、权限节点表更新到当前实现（assign/transfer/sla/smart review/audit search 等）。

**安全**
- 新事件均为只读广播（不可取消），不改变既有提交/管理行为；监听器抛异常不影响插件（事件隔离与既有 `fireStatusChanged` 同口径）。

**文档**
- README 命令/权限表与实际实现同步；事件契约（主线程同步、线程安全、非阻塞）写入各事件 Javadoc 与 README。

**新增**
- 管理侧批量操作（ROADMAP P2#12）：`/reports bulk close <裁决> <id...>`（裁决在前、id 可变尾以避免歧义；限 `reportdesk.admin.delete`）与 `/reports bulk export [status|overdue]`（异步 CSV，复用 `FileStorage#exportCsv`，受同一上限约束）。批量关闭对每条复用既有事件/通知/联动处罚管线，但审计只写一条合并 `BULK_CLOSE`（含裁决与数量）；批量导出写一条 `BULK_EXPORT`。
- 纯核心 `BulkClosePlan.plan`：把一次批量拆成 关闭/跳过（已终态）/缺失 三态分桶，并对超长批次做截断（`BulkClosePlanTest` 7 项）。

**配置**
- 新增 `reports.bulk-max`（默认 50，范围 1-1000）：单次批量操作可处理的最大举报数，防批量误操作；进 `ConfigKeys` 注册并补 12 语言配置编辑器 label/desc。

**安全**
- `bulk close` 需 `reportdesk.admin.delete`；`bulk export` 需 `reportdesk.admin`；均沿用管理操作限流。非法/缺失 id 计入 `missing`，已终态计入 `skipped`，均不产生副作用。

**i18n**
- 新增 5 个文案键（admin.bulk-closed / bulk-empty / bulk-capped / bulk-export-done / help-bulk）同步进入全部 12 个 `lang/*.yml`。

ReportDesk (unreleased 1.3.0, continued) adds admin bulk operations (ROADMAP P2#12): `/reports bulk close <verdict> <id...>` (verdict-first so the variable id tail is unambiguous; gated by `reportdesk.admin.delete`) and `/reports bulk export [status|overdue]` (async CSV reusing the existing exporter, bounded by the same cap). A bulk close reuses the per-report event/notification/punishment pipeline but writes a single consolidated `BULK_CLOSE` audit entry. The configurable cap `reports.bulk-max` (default 50) prevents mass accidents; a pure `BulkClosePlan` class buckets each id into closed/skipped/missing and truncates over-long batches (7 unit tests). Five new message keys ship in all 12 languages.

### 数据看板趋势（ROADMAP P2#9）

**新增**
- `/reports stats [days 1-90]` 支持可选时间窗口参数，输出最近 N 天的逐日「新建 | 结案」文本条形（`█` 按窗口内单日峰值缩放）与 TOP5 分类占比条（百分比 + `█` 条形）；缺省窗口由 `reports.stats-trend-days`（默认 7）配置。

**优化**
- 趋势聚合为纯内存单遍（`TrendStats.compute`，UTC 日桶，不落盘）；带 60 秒 TTL 缓存且按窗口分桶，重复调用不重复扫描（`ReportViewService#trendFor`，`TrendStatsTest` 7 项）。

**配置**
- 新增 `reports.stats-trend-days`（默认 7，范围 1-90），进 `ConfigKeys` 注册并补 12 语言配置编辑器 label/desc。

**i18n**
- 新增 5 个文案键（stats-trend-header / trend-line / trend-empty / category-header / share-line）同步进入全部 12 个 `lang/*.yml`。

### Spigot 核心支持（多核心：Spigot / Paper / Folia）

**新增**
- 同一份 jar 同时支持 **Spigot、Paper、Folia** 三大服务端核心（此前仅 Paper/Folia）。编译目标由 `paper-api` 切换为 `spigot-api`（1.20.x，最低公共 API 子集），`api-version` 仍锁定 `'1.20'`，Java 字节码仍为 17。
- 文案引擎改为在边界处统一输出 **legacy 字符串**（`§` 颜色码）：`Messages` 内部仍用随包 MiniMessage 渲染，但对 Bukkit 的调用面（聊天 `sendMessage`、物品名 `setDisplayName`、物品 lore `setLore`、背包标题）全部改用 Spigot/Paper 共有的 String 型 API，因此一份产物在三核心行为一致。
- 随包（relocated 到 `com.reportdesk.libs.*`）`adventure`（MiniMessage + legacy/plain 序列化器）与 `gson`：Spigot 不向插件提供这些库，Paper 自带副本，relocate 后互不冲突。
- 聊天监听由 Paper 专有 `AsyncChatEvent` 改为三核心共有的 `AsyncPlayerChatEvent`（Spigot 直接 `getMessage()` 取纯文本，Paper/Folia 上同一事件仍生效）。
- 主线程判定新增 `com.reportdesk.util.PrimaryThread`：反射探测 Paper/Folia 的 `Bukkit.isPrimaryThread()` 与 Spigot 的 `CraftScheduler.isPrimaryThread()`，两者都缺失（未知核心/无服务端单测）时保守返回 false、交回调度器，绝不就地执行。
- `plugin.yml` 补齐 `reportdesk.admin.assign` 权限声明，与 `registerPermissions` 的 12 个运行时权限节点对齐。

**优化**
- `EvidenceService` 物品名读取由 Paper 专有 `ItemMeta#displayName()`（Component）改为通用 `getDisplayName()`（String）+ `Messages.stripColors` 去色，证据快照在三核心一致。
- GUI 统计页加粗样式由 Adventure `TextDecoration.BOLD` 组件链改为 `ChatColor.BOLD + 字符串` 前缀，语义不变。

**配置**
- 无新增配置键；所有业务阈值仍由 `config.yml` 驱动，默认值不变。

**安全**
- 主线程探测失败时一律「交回调度器」的保守路径，不会把管理操作留在异步线程执行；输入校验、限流、审计与既有异步红线不受影响。

**文档**
- `README.md`「支持版本」更新为 Spigot / Paper / Folia 1.20+，说明双描述符（`plugin.yml`/`paper-plugin.yml`）随包、Adventure/Gson 随包 relocate、legacy 字符串边界的取舍与降级（渐变/点击/悬停标签在 Spigot 上降级为纯文本）。

**测试**
- `MessagesTest`/`TimeTextTest` 断言由 `Component` 改为 legacy 字符串 + `Messages.stripColors`；`PluginDescriptorTest` 继续校验双描述符 `api-version '1.20'`。`./gradlew test build` 全量 41 个测试类、300+ 用例通过。

ReportDesk (unreleased 1.3.0, continued) adds Spigot-core support so a single jar now runs on **Spigot, Paper and Folia** alike. The compile target moves from the Paper API to the Spigot API (1.20.x, the lowest common API subset) while `api-version` stays pinned to `'1.20'` and bytecode stays Java 17. The message engine now emits **legacy-format strings** (`&sect;` color codes) at the Bukkit boundary: MiniMessage still renders internally (bundled + relocated under `com.reportdesk.libs.*`, together with Gson), but every chat, item-name, item-lore and inventory-title call uses the String-based APIs shared by all three cores, so one artifact behaves identically everywhere. Chat capture switches from the Paper-only `AsyncChatEvent` to the cross-core `AsyncPlayerChatEvent`, and a new reflective `PrimaryThread` helper replaces the Paper-only `Bukkit.isPrimaryThread()` (conservatively deferring to the scheduler when no surface is present). `plugin.yml` gains the missing `reportdesk.admin.assign` declaration. No new config keys; thresholds remain fully config-driven. MiniMessage tags with no legacy equivalent (gradients, click/hover) degrade to plain text on Spigot.

ReportDesk (unreleased 1.3.0, continued) completes the statistics dashboard trend workstream (ROADMAP P2#9): `/reports stats [days 1-90]` now prints a per-day "created | closed" text bar chart for the last N days plus a top-5 category-share bar, with the default window driven by the new `reports.stats-trend-days` config (default 7). The aggregation is a single in-memory pass over the UTC-day buckets (`TrendStats`, no file IO) and is cached for 60 seconds per window size so repeated invocations do not re-scan. Five new message keys ship in all 12 bundled languages, with full unit-test coverage.

ReportDesk (unreleased 1.3.0, continued) rounds out the ecosystem-integration surface (ROADMAP P2#11): three dedicated lifecycle events join the existing pre-submit/submitted/status-changed set - ReportClaimedEvent (after a claim or assignment, carrying the claiming admin), ReportClosedEvent (after closure, carrying verdict and closing admin) and ReportEvidenceCapturedEvent (after an evidence snapshot). All fire synchronously on the main thread with listener exceptions isolated, so no third-party listener can break the core workflow. The README gains an "API events & ecosystem integration" chapter with a LuckPerms close-linked punishment listener skeleton and updated command/permission tables.

ReportDesk (unreleased 1.3.0, continued) adds the smart-priority retrospective from ROADMAP P1#6: `/reports smart review [days]` cross-tabs the recorded smart scores of closed reports against their final verdicts, reporting garbage-band precision, recall, the overall garbage flag rate and a 0-100 decile distribution (purely in-memory, single pass, read-only; with the smart layer off the command only prints a hint and computes nothing). A fourth queue sort option "by smart score" joins newest/priority/oldest in both admin and player-history GUIs and in `/reports list smart`, and the admin "other tools" data card gains a garbage-flag-rate line. Eleven new message keys and one lore line ship in all 12 bundled languages with full unit-test coverage.

ReportDesk (unreleased 1.3.0) adds multi-admin collaboration from ROADMAP P1#4: `/reports assign <id> <admin>` hands an unclaimed report to a specific online admin (idempotent when the target already holds the claim) and `/reports transfer <id> <admin>` moves a claim between admins while preserving the original claim timestamp so the SLA timeline is not reset. The assigned admin gets a dedicated ping (muted for admins without the staff permission, off via `notifications.assign-notify-enabled`), and the statistics panel gains a per-capita handling metric in both the `/reports stats` command and the admin GUI. A new `reportdesk.admin.assign` permission node, async audit entries and the existing admin cooldown gate the new actions. All 13 new message keys ship in all 12 bundled languages, with full unit-test coverage of the pure assignment rules.

---

## Release 1.2.0

**发布日期** 2026-11-14 · **标签** `v1.2.0` · **产物** `ReportDesk-1.2.0.jar` · **许可证** GNU General Public License v3.0 only

### 概述

ReportDesk 1.2.0 新增「按玩家客户端语言自动切换插件显示语言」能力：玩家进服时插件探测其客户端语言（基岩端经 Floodgate 始终可探，Java 端反射读取系统区域语言、失败安全回退），映射到内置 12 种语言之一；识别不到或不受支持则回退到服主在 `config.yml` 的 `language` 默认语言。玩家提交举报、聊天回执、基岩表单与举报人通知均按该玩家语言显示，控制台与其他玩家不受影响。默认语言与所有文案键沿用既有 `lang/*.yml`，功能由 `language-detection.per-player-enabled`（默认开）与 `language-detection.detect-java`（默认开）两个开关控制，关闭即完全回到此前行为。同时把 `server-name` 默认值改为原版默认的 `A Minecraft Server`。

ReportDesk 1.2.0 adds "automatic per-player client-language selection": on join, the plugin probes the player's client language (Bedrock via Floodgate, always; Java by reflectively reading the OS region, failing safely), maps it to one of the 12 bundled languages, and falls back to the server default set in `config.yml` when the client language is unknown or unsupported. Player-facing surfaces — report submission, chat replies, Bedrock forms and reporter notifications — render in that player's language, while the console and other players are unaffected. The default language and all message keys reuse the existing `lang/*.yml`; the feature is gated by `language-detection.per-player-enabled` (default on) and `language-detection.detect-java` (default on), and turning it off fully restores the previous behaviour. It also changes the `server-name` default to the vanilla default, `A Minecraft Server`.

### 1.2.0 更新一览（2026-11-14）

**新增**
- 玩家级智能语言（`language-detection` 增强层，默认开）：`PlayerLanguageResolver` 在 `PlayerJoinEvent` 反射探测客户端语言并缓存，`PlayerQuitEvent` 清理；`ReportDeskPlugin#messagesFor(sender)` 为该玩家服务对应语言文案（纯内存读缓存，主线程零 IO），12 语言启动时异步预热、重载/改默认语言时重建。
- 客户端语言 → 内置语言纯函数映射（BCP47/Java-locale 归一化）：`en_*`→en_US、`zh`/`zh_CN`/`zh_SG`→zh_CN、`zh_TW`/`zh_HK`/`zh_MO`→zh_TW、`de/fr/ru/pt/es/tr/pl/ja/ko`→各自；未命中返回空并回退默认语言（单测 `PlayerLanguageResolverTest`）。
- 接线玩家交互层：`ReportCommand`（15 处玩家回执）、`ChatInputService`、`BedrockFormService` 玩家路径、`NotificationService` 的举报人回执均改为按该玩家语言渲染；非玩家 sender 与 staff/广播路径仍用默认语言。

**配置**
- 新增 `language-detection.per-player-enabled`（默认 true）、`language-detection.detect-java`（默认 true），进 `ConfigKeys` 注册并补 12 语言配置编辑器 label/desc。
- `server-name` 默认值由 `ReportDesk Server` 改为 `A Minecraft Server`（服主自定义值不受影响）。

**优化**
- 语言缓存随 `/reports reload` 与默认语言变更重建；反射探测全部包裹 try/catch，读不到即静默回退默认语言，永不影响插件加载或炸服。

**安全**
- 玩家语言解析仅发生在低频 `PlayerJoinEvent`，纯内存缓存，无高频事件、无主线程 IO；不支持的语言安全回退。

---

## Release 1.1.0

**发布日期** 2026-11-14 · **标签** `v1.1.0` · **产物** `ReportDesk-1.1.0.jar` · **许可证** GNU General Public License v3.0 only

### 概述

ReportDesk 1.1.0 在 1.0.0 完整举报工作流之上，补齐 ROADMAP 的「可观测性」与「检测深度」两块半成品：新增 `/reports sla [days]` 处理时限（SLA）超期报表（按优先级、分类、管理员三个维度统计超期数量与平均超时，纯内存聚合、主线程零 IO）与可选 SLA 周报推送；审计日志支持关键字检索（`/reports audit search`）与 CSV 导出（`/reports audit export`），并新增按 `audit.max-size-mb` 大小上限的清理策略（与保留天数互补）；Webhook 增加第二通道 `notifications.webhook.secondary-url` 分流与 `sla_breach` 事件载荷；自动检测重构为可插拔的 `DetectPolicy` 策略框架，内置方块破坏与高频聊天刷屏两个策略（均默认关闭，增强层单次开关短路）。同时补齐 P0 缺陷复核的回归测试（证据快照文件缺失/损坏时 GUI 空态兜底无 NPE）。本版本所有新增业务阈值均入 `config.yml` 并提供默认值与非法值校验；新增文案键同步进入全部 12 个 `lang/*.yml`；审计、Webhook、检测策略默认关闭，关闭路径入口一次开关判断即短路，不分配资源、不落主线程。

ReportDesk 1.1.0 completes two ROADMAP workstreams on top of the 1.0.0 reporting workflow: observability and detection depth. It adds an `/reports sla [days]` SLA-overdue report (overdue counts and average overrun across priority, category and assigned-admin dimensions, computed purely in memory with zero main-thread IO) and an opt-in weekly SLA summary push; audit log keyword search (`/reports audit search`) and CSV export (`/reports audit export`) plus a size-cap cleanup strategy (`audit.max-size-mb`) that complements time-based retention; a second webhook channel (`notifications.webhook.secondary-url`) with traffic splitting and a `sla_breach` event payload; and a pluggable `DetectPolicy` framework for auto-detection with built-in block-break and high-frequency chat-spam policies (both off by default, enhancement layer, single switch short-circuit). It also adds regression tests for the P0 defect review (the evidence-snapshot missing/corrupt empty-state fallback must not throw an NPE). Every new business threshold lives in `config.yml` with defaults and invalid-value validation; new message keys are added to all 12 bundled `lang/*.yml` files; auditing, webhook and detection policies default to off and short-circuit on a single switch check when disabled, allocating nothing and performing no main-thread IO.

### 1.1.0 更新一览（2026-11-14）

**新增**
- `/reports sla [days]` 子命令：按优先级、分类、管理员维度统计超期数量与平均超时；`[days]` 可选限定最近 N 天窗口；纯内存聚合（`SlaStats.compute`），主线程零 IO（单测 `SlaStatsTest`）。
- SLA 周报推送（增强层，`notifications.sla.weekly-enabled` 默认关）：`MaintenanceService#pushSlaWeekly` 周期任务 + `WebhookService#slaBreach`，关闭时入口单次开关判断短路、零分配。
- 审计日志关键字检索 `/reports audit search <关键字...>`（大小写不敏感子串、最新优先、有界结果，`AuditStorage#search`）与 CSV 导出 `/reports audit export`（UTF-8 BOM、RFC 4180 引号，与举报导出同风格，`AuditStorage#exportCsv`）。
- 审计保留策略新增按大小上限清理 `audit.max-size-mb`（`AuditStorage#purgeOverSize`，0 禁用；从最旧文件删起，配合保留天数）。
- Webhook 第二通道 `notifications.webhook.secondary-url` 分流：SLA 超期摘要在配置后路由到第二通道，常规事件仍走主通道；两通道互不影响。
- Webhook `sla_breach` 事件载荷（`webhook.title-sla-breach` / `webhook.content-sla-breach`）。
- 自动检测策略化（`DetectPolicy` 接口 + `BlockBreakDetectPolicy` + `ChatSpamDetectPolicy`）；`AutoDetectService` 改为策略驱动。
- 高频聊天刷屏检测（增强层，`evidence.auto-detect.chat-spam-enabled` 默认关，`chat-spam-threshold` 默认 60）：`EvidenceService#recentChatStats` 在窗口内按玩家统计聊天消息数并短路。

**优化**
- `AutoDetectService` 调度条件从「必须方块破坏开」放宽为「证据层 + auto-detect 主开关开即注册，各策略在 `enabled()` 自行短路」，使聊天刷屏可独立启用且不改变方块破坏默认行为（单测 `DetectPolicyTest`）。

**修复**
- 补齐 P0 #3 缺陷复核回归测试：证据快照文件缺失/损坏时 `FileStorage#loadEvidence` 返回空 Optional 而非 NPE（`FileStorageTest#missingEvidenceSnapshotFileReturnsEmptyWithoutNpe` / `#corruptEvidenceSnapshotFileReturnsEmptyWithoutNpe`）。

**配置**
- 新增键：`notifications.webhook.secondary-url`、`notifications.webhook.sla-events-enabled`、`evidence.auto-detect.chat-spam-enabled`、`evidence.auto-detect.chat-spam-threshold`；既有 `notifications.sla.*`、`audit.max-size-mb` 由孤儿配置落地为实际功能。均提供默认值与非法值校验，进 `ConfigKeys` 注册并补 12 语言 `config-label`/`config-desc` 本地化。

**安全**
- 审计导出写文件与清理均在专用异步线程执行，主线程零文件 IO；检测策略关闭时零事件开销、零资源分配。

**文档**
- `ROADMAP.md` 顶部新增统一图例（✅ 已完成 · 🔧 进行中 · ⚠️ 不合理 · ⏸ 暂缓 · ⬜ 未开始），并逐条核实标注真实完成状态：#1/#2/#3/#5/#10/#16/#18 标 ✅，#7 标「部分 ✅ / 链式哈希 ⚠️ 砍」，#8/#13/#14 标 ⏸，#4/#6/#9/#11/#12/#15/#17 标 ⬜；「已删除/调整项」表新增「#7 审计链式哈希」条目并更正 `reports.sla-weekly-enabled` 为实际键名 `notifications.sla.weekly-enabled`。

---

## Release 1.0.0

**发布日期** 2026-11-01 · **标签** `v1.0.0` · **产物** `ReportDesk-1.0.0.jar` · **许可证** GNU General Public License v3.0 only

> 本条目为项目**首个版本**：所有条目均为首次引入的功能与基线设计，因此不设「优化」「修复」分类
>（无既有版本可作为对比基线）。

### 概述

ReportDesk 1.0.0 是项目首个正式发布版本，完整实现了「玩家举报 → 管理员受理 → 结案归档」工作流：玩家端举报 GUI 与 `/report` 命令、管理端 `/reports` 工作台式受理流程（20 余个子命令与 54 格管理 GUI）、四级优先级与 SLA 超时提醒、举报回复串、关注列表与离线举报人补发队列、Discord Webhook 推送、可整体开关的证据采集增强层（方块破坏采样、移动轨迹、聊天记录、自动检测）与联动处罚（均默认关闭），以及游戏内配置编辑器。所有业务阈值集中于 `config.yml`，代码中无任何硬编码魔法数；举报记录、证据、审计日志全部在专用异步线程上持久化，主线程零文件 IO、零数据库 IO；所有增强功能默认 `false`，关闭路径入口仅一次开关判断即短路返回。本版本兼容 Paper 1.20–1.21.x（`api-version` 锁定为 `'1.20'`，Java 17 字节码），并随附 27 个测试类覆盖配置加载与校验、限流、输入校验、举报状态机、存储 WAL 回放、审计日志、CSV 导出、Webhook 载荷与 i18n 键完整性。

1.0.0 同时确立了工程基线：`AGENTS.md` 十项开发硬约束（`api-version` 锁定、阈值配置驱动、高频事件限制、权限/限流/输入校验、异步存储、固定构建命令、Git 备份流程、更新日志强制记录）、GNU General Public License v3.0 only 许可证、README 与 ROADMAP 文档，以及官方图标资产。

### Summary

ReportDesk 1.0.0 is the first official release, delivering the complete "report → triage → closure" workflow: a player-facing report GUI and `/report` command, an admin `/reports` desk with 20+ subcommands and a 54-slot admin GUI, four-tier report priority with SLA overdue alerts, per-report reply threads, a staff watchlist with an offline reporter notice queue, Discord Webhook push, an opt-in evidence layer (block-break sampling, movement trails, chat capture, auto-detection) and opt-in linked punishments — all disabled by default — plus an in-game configuration editor. Every business threshold lives in `config.yml` with no hardcoded values in code; report, evidence and audit data are persisted on dedicated asynchronous threads, keeping the main thread free of file and database IO; every enhancement feature defaults to `false` and short-circuits on a single switch check when disabled. This release targets Paper 1.20–1.21.x (`api-version` pinned to `'1.20'`, Java 17 bytecode) and ships 27 test classes covering configuration loading and validation, rate limiting, input validation, the report state machine, storage WAL replay, audit logging, CSV export, Webhook payloads and i18n key parity.

The 1.0.0 release also establishes the project's engineering baseline: the ten hard constraints of `AGENTS.md` (pinned `api-version`, config-driven thresholds, high-frequency event restrictions, permission/rate-limit/input validation, asynchronous storage, a fixed build command, a mandatory git backup workflow and a mandatory changelog), the GNU General Public License v3.0 only, README/ROADMAP documentation, and the official icon assets.

### 亮点

- **完整闭环工作流**：玩家 GUI 提交（选人 → 选分类 → 聊天输入详情 → 确认提交）与 20 余个子命令的管理受理流程（认领 → 关闭/驳回/重复 → 重开 → 删除 → 归档清理）全部产品化。
- **主线程零存储 IO**：高频操作经 WAL 追加一行即返回（O(1) 持久化），落盘、压缩、审计与导出全部在专用线程执行。
- **阈值零硬编码**：全部业务参数由 `config.yml` 驱动，缺失或非法值自动回退默认值并输出控制台警告。
- **默认安全的增强层**：证据采集、自动检测、联动处罚、轨迹采样默认关闭；关闭状态下零监听器注册、零事件开销。
- **全程可审计**：11 个权限节点 + 玩家侧 8 重限流 + 管理侧节流，所有管理操作与自动维护动作写入按天分文件的异步审计日志。
- **工程约束固化**：`AGENTS.md` 十项硬约束 + 固定构建命令 `./gradlew test build` + 27 个测试类。

### 1.0.0 更新一览（2026-11-01）

#### 新增

*玩家侧*

- **举报入口**（`/report`，别名 `rdreport`/`jb`，权限 `reportdesk.report` 默认所有人）：
  - 无参数打开举报 GUI：选择被举报对象（在线玩家分页列表）→ 选择分类 → 聊天输入详情（默认 120 秒自动过期，`/report cancel` 随时取消）→ 确认页提交；GUI 由配置关闭（`gui.enabled`）时，`/report <玩家>` 直接按默认分类提交、跳过详情输入。
  - `/report <玩家>` 直接对指定玩家发起举报；`/report <玩家> <分类> [详情...]` 命令行提交，分类支持配置别名（如 `cheat`/`xray`/`wai_gua`）。
  - 玩家自助子命令：`status [页码]` 分页查看本人举报列表（每页条数由 `reports.text-page-size` 控制，默认 10）、`view`/`info <id>` 查看详情（同时标记未读回复为已读）、`reply <id> <内容>`、`replies`/`thread <id>`、`help`。
  - 聊天记录多选举报（`reports.chat-report`，默认关闭）：启用证据层聊天日志采集后，可在举报流程中勾选目标最近至多 5 条聊天消息作为证据随单提交，管理端 GUI 提供「聊天记录审阅」分页界面。
- **举报分类体系**：内置 7 个默认分类——`cheating`（high）、`grief`（high）、`chat`（normal）、`advertising`（normal）、`bug`（normal）、`inappropriate`（low）、`other`（low）——每个分类可独立配置显示名、图标（Bukkit Material）、命令别名、启用开关、展示优先级与默认严重度，并支持在 `config.yml` 中增删；语言文件可本地化覆盖分类名与描述（覆盖 `config.yml` 的 `display` 值）。

*管理侧*

- **`/reports` 管理命令**（别名 `reportdesk`/`rd`，权限 `reportdesk.admin`；无参数时直接打开管理 GUI）：
  - 受理子命令：`menu`/`gui`/`admin`、`list [页码]`、`search <关键字>`、`view`/`info <id>`、`claim <id>`、`release <id>`、`close <id> <裁决> [备注]`、`reopen <id>`、`tp <玩家>`、`evidence <id>`、`note <id> <内容>`、`reply <id> <内容>` / `replies <id>`、`delete <id>`、`purge <天数>`、`overdue`。
  - 运维子命令：`watch <玩家>` / `unwatch` / `watching`（关注列表）、`stats`（统计面板）、`export`（CSV 导出）、`audit [页码]`（审计日志分页）、`reload`（重载配置与语言）、`config list/get/set/reset`（游戏内配置编辑器）。
  - 裁决支持 5 种：`RESOLVED` / `REJECTED` / `DUPLICATE` / `INSUFFICIENT`（以 `REJECTED` 状态存储、独立裁决标签）/ `AUTO_CLOSED`，解析接受英文与中文别名（如 `成立`/`不成立`/`证据不足`/`重复`/`自动关闭`，及 `ACCEPT`/`FALSE`/`DUP` 等）。
  - 删除与清除类操作要求 `reportdesk.admin.delete` 权限；查看证据要求 `reportdesk.evidence`。
- **管理 GUI**（54 格工作台，`gui.admin.enabled` 默认开启）：
  - 首页（hub）：数据概览与入口——举报列表、下一条未处理举报快捷入口、玩家搜索、统计面板、关注列表、设置、审计日志等。
  - 举报列表页：按状态、分类、关键字、认领人、优先级、仅超时（`overdueOnly`）组合筛选，三种排序（`NEWEST` 默认 / `OLDEST` / `PRIORITY`），分页浏览。
  - 详情页：状态、优先级、SLA 截止与超时标记、认领/关闭时间线、备注、证据概要、回复串快捷入口，以及认领、关闭、重开、删除（二次确认）、备注、回复等操作按钮。
  - 玩家搜索页：在线/离线玩家检索与按目标聚合的未处理举报数；审计日志分页页；统计页（总量、状态/裁决分布、平均处理时长、分类分布、Top 目标 3 名、Top 管理员 5 名）；设置页（配置「区段 → 键 → 值」三级浏览，查看当前值与默认值）。
  - 底部统一导航栏（上页 / 返回 / 刷新 / 关闭 / 首页 / 下页）；破坏性操作默认二次确认（`gui.admin.confirm-destructive`）；点击/成功/错误音效可配置。

*工作流增强*

- **四级优先级与 SLA**（`reports.priority`，默认启用）：
  - 优先级 `urgent` / `high` / `normal` / `low`，处理时限默认 2 / 6 / 24 / 72 小时（`sla-hours`，0 表示不追踪）。
  - 分类默认严重度（`severity`）作为初始优先级；同一目标未处理举报达到 `repeat-offender-threshold`（默认 3）时自动提升至 `repeat-offender-level`（默认 `high`）。
  - 超时检查任务默认每 15 分钟（`overdue-check-minutes`，可配置）异步运行一次，超期举报对在线管理员每条仅提醒一次（`sla-alerted-at` 去重）。
- **举报回复串**（`reports.replies`，默认启用）：玩家与管理员在同一举报下交错回复；单条最长 300 字符、每条举报最多保留 50 条；新回复可通知对方（`notify`）；玩家侧独立开关（`allow-player-replies`）；玩家打开详情即标记已读（`reporter-read-at`）。
- **关注列表**（`WatchlistService`，`notifications.watchlist` 默认启用）：`/reports watch <玩家>` 关注目标，每管理员默认上限 20（`max-targets`）；被关注玩家收到新举报时立即站内提醒关注者（`notify-on-report`）；列表持久化为 `watchlist.json`，启动时异步加载、按目标名去重并按上限裁剪。
- **离线举报人通知队列**（`PendingNoticeService`）：举报人离线期间的状态变更（认领 / 关闭 / 重开 / 新回复）暂存为待办通知，每人最多 20 条（`max-queued`）、默认保留 30 天（`queue-retention-days`），超出丢弃最旧；上线时由 `PlayerSessionListener` 触发补发。

*通知与联动*

- **管理员与举报人通知**：新举报通知在线管理员（`reportdesk.notify` 权限 + 可选音符音效）；认领/关闭/重开/回复同步通知举报人（在线直发、离线入队）；可选全服广播（默认关闭）。
- **Discord Webhook 推送**（`notifications.webhook`，默认关闭）：
  - `created` / `claimed` / `closed` 事件独立开关；JDK `HttpClient` 异步 POST（连接 10 秒、请求 5 秒），失败仅记录日志、不阻塞任何流程。
  - 载荷为标准 Discord embed（`username` / `avatar_url` / `content` + `embeds[title, color, fields]`），各字段按 Discord 上限截断并追加省略号：用户名 80、正文 1900、标题 256、字段名 256、字段值 1024。
- **联动处罚**（`PunishmentService`，默认关闭）：管理员结案后按裁决执行预设命令列表——`RESOLVED` → `resolved-commands`，`REJECTED` / `INSUFFICIENT` → `rejected-commands`；占位符 `%player%` `%reason%` `%id%` `%staff%` `%verdict%` `%category%`（换行/制表符归一为空格，防命令拼接）；每条命令执行均写审计日志；关闭状态下入口仅一次布尔判断即返回。

*证据与取证*

- **证据采集增强层**（`EvidenceService`，总开关 `evidence.enabled` 默认 `false`）：
  - 提交举报时采集在线目标快照，存为 `data/evidence/evidence-<id>.json`（带 schema 版本号）：世界与坐标（含朝向 yaw/pitch）、游戏模式、生命/饥饿/经验、Ping、物品栏（最多 41 槽）与盔甲、最近聊天（20 条 × 256 字符）；各子项独立开关（`capture.on-report.*`）。
  - 方块破坏采样：`BlockBreakEvent`（仅 `block-break.enabled=true` 时注册），内存环形队列每玩家默认上限 100 条，事件内零 IO。
  - 移动轨迹采样：`PlayerMoveEvent`（仅 `movement.enabled=true` 时注册，默认关闭；监听器第一行判断开关、关闭立即返回），最小间隔 20 tick、每玩家默认最多 60 个样本，结案后可在 GUI 查看。
  - 自动检测（`auto-detect`，默认关闭）：异步任务每 5 秒检查一次，统计 10 秒窗口内方块破坏达 40 次即触发，同目标 300 秒冷却；可生成 `SYSTEM` 系统举报或仅通知管理员；只报告、不处罚。
  - 拥有 `reportdesk.bypass.evidence` 权限的玩家不被任何采样。

*审计、导出与配置*

- **异步审计日志**（`AuditStorage`）：全部管理操作（`CLAIM` / `RELEASE` / `CLOSE` / `REOPEN` / `DELETE` / `NOTE` / `REPLY` / `PLAYER_REPLY` / `REPORT_CREATE` / `SYSTEM_REPORT` / `PUNISH` / `AUTO_CLOSE` / `RETENTION_PURGE`）以追加方式写入按天分文件的 `audit/audit-YYYY-MM-DD.log`，独立 `ReportDesk-Audit` 单线程串行保证行序；默认保留 180 天并由维护任务自动清理；`/reports audit [页码]` 与 GUI 按最新优先分页（默认每页 10 条）。
- **CSV 导出**：`/reports export` 在存储线程生成 `data/export/reports-YYYYMMDD-HHmmss.csv`；列：`id, created_at, status, category, target, reporter, claimed_by, closed_by, verdict, detail, notes`（备注计数）；RFC 4180 引号转义；文件带 UTF-8 BOM，Excel 打开中文不乱码。
- **游戏内配置编辑器**（`ConfigEditService`，`config-editor` 默认启用）：
  - `/reports config list` 列出全部可编辑键、`get` 查看当前值、`set` 修改、`reset` 恢复默认；修改前复用 `ConfigLoader` 完整校验——会触发截断、替换或新警告的值直接拒绝、不落盘。
  - 写回时先自动备份 `config.yml`（默认最多 5 份），再在存储线程原子写入；失败自动回滚旧配置并提示；单值长度上限 256 字符。
  - `config-editor.enabled=false` 时 `set` / `reset` 被拒绝，`list` / `get` 仍可用；GUI 设置页可按「区段 → 键 → 值」三级浏览。

*本地化与数据模型*

- **双语 i18n**：随附 `lang/zh_CN.yml` 与 `lang/en_US.yml`（各约 940 个键，`MessagesTest` 保证两文件键完整性一致）；`language` 配置切换；主文件缺失键自动回退 `en_US`；合并顺序为内置默认 < 服务器覆盖文件 < 语言文件，自定义语言文件缺失的键自动回退内置文案，升级后全部文案保持可渲染。
- **举报数据模型**（`Report`，28 字段）：举报人/目标（UUID + 名称）、分类、详情、状态、创建/更新时间、认领人/时间、关闭人/时间、裁决、关闭备注、管理备注（每条举报最多 20 条）、证据元数据、系统生成标记、服务器名、优先级、SLA 截止/提醒时间、回复串（最多 50 条）、玩家已读时间、聊天勾选列表；状态机为 `OPEN` / `CLAIMED`（未处理）→ `RESOLVED` / `REJECTED` / `DUPLICATE` / `AUTO_CLOSED`（终态）。

#### 存储与性能（首次引入的设计）

- **主线程零存储 IO**：举报记录、证据、待办通知、关注列表、配置文本的读写全部运行在单线程执行器 `ReportDesk-Storage`；审计写入运行在独立的 `ReportDesk-Audit` 线程；主线程的 GUI 渲染与命令处理只读内存 `ReportRepository`，打开 GUI、提交举报与受理操作均不因存储 IO 阻塞。
- **WAL 写前日志 + 周期压缩**：单条举报的保存/删除只向 `reports.log` 追加一行紧凑 JSON（高频操作 O(1)），累计 50 条（`compact-after-entries`）或距上次压缩达 360 分钟（`compact-interval-minutes`）时自动合并进 `reports.json` 并清空日志；插件关闭时强制最终压缩（默认等待 5 秒），超时未完成的部分保留在日志中，下次启动与快照合并重放，崩溃后不丢失已确认的写入。
- **原子写入与备份轮转**：`reports.json`、证据文件与 `config.yml` 一律经临时文件 + 原子 move 写入（文件系统不支持时降级为普通 move）；`reports.json` 保存前按 60 分钟间隔备份至 `backups/`（默认最多保留 5 份）。
- **schema 版本号**：报告文件带版本号（v2），旧 v1 快照可直接读入；版本号为数据迁移预留扩展点。
- **低频维护任务**（默认每 30 分钟、异步）：自动关闭超过 14 天未处理的举报（裁决 `AUTO_CLOSED`，操作人 `SYSTEM`）、清除超过 90 天保留期的已结案举报及其证据文件、按保留期清理证据（30 天）与审计文件（180 天）；全部清理动作的数量写入审计日志。
- **高频事件隔离**：基础举报流程只注册 `PlayerJoin` / `PlayerQuit`、聊天输入与 GUI 点击；`BlockBreakEvent`、`PlayerMoveEvent` 仅属于证据增强层且默认不注册，监听器入口一次开关判断即返回，事件内只做轻量采样入队，无文件/数据库 IO 与大范围统计。
- **聊天输入隔离**（`ChatInputService`）：每玩家至多一个挂起输入（举报详情、搜索关键字、管理备注共用），超时任务只操作内存 map，不触碰存储。
- **限流器可测试化**（`RateLimiter`）：注入 `Clock` 与 `ZoneId`，冷却、每日计数、同目标间隔、重复窗口、未处理上限的规则判定全部确定性可单测，判定过程零 IO。
- **阈值全部配置驱动**：举报冷却、每日上限、同目标重复间隔、重复窗口、同目标未处理上限、账号注册时长、分页大小、自动关闭天数、记录保留、维护间隔、SLA 时限、通知开关、证据各子开关与保留时长、审计保留、输入长度与限流间隔等全部由 `config.yml` 读取，缺失或非法值自动回退默认值并在控制台输出警告，代码路径中不存在业务魔法数。

#### 配置

随附带中文注释的完整默认 `config.yml`（约 344 行），各命名空间默认值如下（均可修改，缺失或非法值自动回退并警告）：

- `storage`：数据目录 `data`；保存前备份开启（最多 5 份、间隔 60 分钟）；WAL 压缩条数 50、时间间隔 360 分钟；关机等待异步写入完成 5 秒；数据目录变更需重启服务器。
- `limits`：命令冷却 1000 毫秒；举报冷却 60 秒；每日上限 10 条；同目标重复间隔 300 秒；重复窗口 600 秒；同目标未处理上限 3 条；账号最低注册时长 0 分钟（关闭）；禁止举报自己；允许举报离线目标；未启用「强制目标在线」（`require-target-online`）；`reportdesk.bypass.limits` 可绕过全部限制。
- `reports`：文本页 10 条、GUI 页 28 条；自动关闭开启（14 天）；已结案保留 90 天；维护间隔 30 分钟；统计面板 Top 目标 3 名 / Top 管理员 5 名；默认分类 `other`。
- `reports.priority`：启用；重复违规阈值 3 条提升至 `high`；超时检查间隔 15 分钟、提醒开启；SLA 时限 `urgent=2` / `high=6` / `normal=24` / `low=72` 小时。
- `reports.replies`：启用；玩家可回复；单条 300 字符、每条举报 50 条；新回复通知开启。
- `reports.chat-report`：默认关闭；触发分类 `chat`；单次最多勾选 5 条。
- `reports.categories`：7 个默认分类（`cheating` / `grief` 为 `high`，`chat` / `advertising` / `bug` 为 `normal`，`inappropriate` / `other` 为 `low`），各含 `display` / `icon` / `aliases` / `enabled` / `priority` / `severity` / `description`。
- `gui`：GUI 与点击/成功/错误音效启用；空白槽填充；操作后不自动关闭；管理台启用且破坏性操作需二次确认。
- `notifications`：管理员新举报通知（`reportdesk.notify` 权限 + `block.note_block.pling` 音效）；举报人通知离线排队（每人最多 20 条、保留 30 天）；关注列表启用（每管理员 20 目标、新举报即时提醒）；全服广播与 Webhook 默认关闭。
- `evidence`：总开关默认关闭；`capture-on-report` 开启；证据保留 30 天；聊天 20 条 × 256 字符；采集子开关（位置 / 游戏模式 / 生命值 / 物品栏 41 槽 / 显示名 80 字符 / 聊天 / Ping）；方块破坏、移动轨迹、自动检测默认关闭（自动检测参数：检查 5 秒、窗口 10 秒、阈值 40 次、冷却 300 秒、生成系统举报并通知管理员）。
- `punishments`：默认关闭，`resolved-commands` / `rejected-commands` 为空列表。
- `audit`：启用；保留 180 天；每页 10 条。
- `config-editor`：启用；写前备份（最多 5 份）；单值长度上限 256。
- `security`：管理操作限流 300 毫秒；聊天输入等待 120 秒；详情 2–200 字符；备注上限 500 字符、每条举报最多 20 条备注；详情非必填；默认禁止 § 颜色码；玩家名正则 `^[A-Za-z0-9_]{3,16}$`；违禁词列表为空（可扩展）。

#### 安全

- **玩家侧限流**（`/report` 提交管线）：命令级防刷冷却 1000 毫秒（可配 0 关闭）；举报冷却 60 秒；每日 10 条上限；同目标 300 秒重复间隔；同举报人+目标 600 秒重复窗口；同目标未处理 3 条上限；账号注册时长阈值；禁止举报自己；全部限制可被 `reportdesk.bypass.limits` 权限绕过。
- **管理侧限流**：`/reports` 管理操作对每位操作者按 300 毫秒节流（`security.admin-cooldown-millis`），防止 GUI 连点与脚本式批量操作。
- **输入校验**：玩家名按可配正则校验（`security.player-name-pattern`）；举报详情、管理员备注、回复串执行空值与长度校验；控制字符与 § 颜色码默认拒绝（`security.allow-color-codes`）；`blocked-words` 违禁词表不区分大小写过滤；搜索关键字同样受限。
- **权限体系**：注册 11 个权限节点——`reportdesk.report`（默认所有人）、`reportdesk.admin` / `admin.close` / `admin.delete` / `notify` / `watch` / `evidence` / `reload` / `config`（默认 op）、`reportdesk.bypass.limits` / `bypass.evidence`（默认 false）；无对应权限的管理操作一律拒绝并提示。
- **审计覆盖**：全部管理操作与自动维护动作异步写审计日志，按天分文件、按保留期自动清理，不阻塞主线程。
- **默认安全姿态**：Webhook、全服广播、自动检测、联动处罚、方块破坏与移动轨迹采样默认全部关闭；自动检测只生成系统举报或通知、不执行任何处罚；处罚仅在管理员结案后按裁决执行预设命令。
- **渲染防注入**：所有玩家输入在 MiniMessage 渲染前以 `Placeholder.unparsed` 注入，无法携带标签、颜色码或可点击组件；处罚命令占位符归一化换行与制表符，防止通过举报详情拼接命令。

#### 架构

- **纯核心层**：`core` 包（举报状态机、提交管线、限流、校验、过滤排序、统计）不依赖任何 Bukkit API，`RateLimiter` 注入 `Clock` 实现确定性单测；Bukkit 侧服务、存储、GUI、命令与监听器分层组装。
- **固定构建与测试**：构建命令固定为 `./gradlew test build`；随附 27 个测试类（配置加载/校验/标签、YAML 文档改写、限流器、输入校验、举报状态机与提交管线、过滤/排序/分页、WAL 回放与原子写、审计日志、CSV 导出、Webhook 载荷、i18n 键完整性、GUI 点击、插件描述符等），全部通过。
- **开发硬约束**：`AGENTS.md` 固化十项红线（`api-version` 锁定、阈值配置驱动、高频事件限制、增强层默认关闭、权限/限流/校验/审计、异步存储、固定构建命令、Git 备份流程、更新日志强制记录），作为后续所有版本的验收标准。

#### 文档与工程

- 新增 `AGENTS.md`：十项开发硬约束与「变更日志强制记录」规则（本文件的格式与提交顺序即其产物）。
- 新增 `README.md`：功能总览、指令与权限速查表、安装说明与支持版本说明；新增 `ROADMAP.md`：v1.1.0 的 P0（数据迁移框架、`Report` 字段扩展、已知缺陷清单）、P1（指派/转派、SLA 报表、双 Webhook、数据看板、审计防篡改）、P2（更多入口、富文本、轨迹回放、策略插件化、生态互通、批量操作、语言热加载）规划及「明确不做」边界（不引入数据库、不做网页面板、不做跨服同步、不自动处罚、不兼容 1.20 以下）。
- 项目以 GNU General Public License v3.0 only 发布，随附 `LICENSE` 全文；新增官方图标资产（`icon/reportdesk-icon.png` / `.svg`）。

#### 兼容性

- **服务端**：Paper 1.20 – 1.21.x；`paper-plugin.yml` 为权威描述符（`api-version: '1.20'`），另保留遗留 `plugin.yml` 供仍从该文件解析命令的旧服务器使用，并有运行时 CommandMap 兜底，别名 `rdreport` / `jb` / `reportdesk` / `rd` 均有效。
- **运行时**：Java 17+（产物为 Java 17 字节码；1.20 的默认 JDK 17 与 1.21 的 JDK 21 服务端均可直接加载）。
- **构建**：Gradle 9.6.1 Wrapper，固定命令 `./gradlew test build`；编译目标 Java 17、验证基于 Paper 1.21.11 API。
- **数据文件**（均位于插件数据目录，拷目录即可迁移）：`data/reports.json`（schema v2 + `reports.log` WAL）、`data/pending-notices.json`、`data/watchlist.json`、`data/evidence/evidence-<id>.json`、`data/export/*.csv`、`audit/audit-YYYY-MM-DD.log`、`backups/` 备份轮转目录。

---
