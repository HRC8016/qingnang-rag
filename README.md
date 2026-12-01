# 青囊智答（Qingnang RAG）—— 本地 RAG 中医慢病问答

对课程演示系统的 1:1 复刻：问答前端 + 后台管理，全栈本地部署，知识库底座为 AnythingLLM + Ollama（向量库 LanceDB），台账落在 MySQL。

**技术栈**：Spring Boot 3.4 / JDK 17+ / MySQL 8.0 / AnythingLLM / Ollama（`qwen2.5:7b` + `qllama/bge-small-zh-v1.5`）/ Vue3 + Vite + Element Plus / ECharts

## 界面预览

| 智能问答（含 Live2D 鲸鱼娘） | 后台知识库管理（127 篇文档） |
| --- | --- |
| ![问答页](docs/preview/chat.png) | ![后台知识库](docs/preview/admin-kb.png) |

![中医药知识图谱大屏](docs/preview/graph.png)

## 其他人如何运行本项目

### 一、环境要求

| 组件 | 版本 | 用途 |
| --- | --- | --- |
| JDK | 17 及以上 | 运行 Spring Boot 后端 |
| MySQL | 8.0 | 业务台账（库名 `hlk_kb`） |
| Ollama | 最新版 | 本地大模型推理 |
| AnythingLLM | 桌面版 | 知识库管理与向量检索（LanceDB） |
| Node.js | 18+（可选） | 仅修改前端源码时需要 |
| Python | 3.9+（可选） | 问答页静态服务与语音播报；不装则由后端托管 |

Ollama 需要拉取以下模型（首次下载较慢）：

```powershell
ollama pull qwen2.5:7b                  # 对话模型，约 4.7 GB
ollama pull qllama/bge-small-zh-v1.5    # 中文向量模型，512 维
ollama pull qwen2.5vl:3b                # 图片理解，可选，仅图片问答需要
```

### 二、运行步骤

1. **获取代码**

   ```powershell
   git clone https://gitee.com/HUANGRONGCHANG/qingnang-rag.git
   cd qingnang-rag
   ```

   不装 Git 也可以在仓库页面点 `Code` → `Download ZIP`，解压即可。

2. **填配置**：把 `config/local.env.example` 复制为 `config/local.env`，填入**自己的** MySQL 密码和 AnythingLLM API Key。

   > 不用手动复制：直接双击 hlk-server/start-server.bat，脚本发现缺少 config/local.env 会自动按默认值（root / 123456）生成，并提示你改密码。

   - API Key 在 AnythingLLM 的 `Settings → API Keys` 里生成；
   - 密码含特殊字符时建议用引号包起来。

3. **建数据库（只需执行一次）**：执行 `hlk-server/sql/schema.sql`，会自动创建 `hlk_kb` 库、13 张表和默认账号。

   ```powershell
   mysql -uroot -p < hlk-server\sql\schema.sql
   ```

   也可以用 Navicat 等工具直接运行这个 sql 文件。

   > 该脚本是 **DROP 重建**，本机已有同名库 `hlk_kb` 会被清空，执行前请确认。
   > 默认账号 `admin`，密码 `123456`（doctor01 / nurse01 密码相同）。

4. **建知识库（关键）**：

   - 先启动 AnythingLLM 桌面版；
   - 打开后台 `http://localhost:8080/hlk/dashboard`，用 `admin / 123456` 登录；
   - 进「知识源管理」，**删掉 4 条示例知识源，点「新增知识源」重新创建**（我的工作区 / 高血压 / 糖尿病 / 冠心病）。新增时会在**你自己的** AnythingLLM 里真实创建工作区，并把工作区 ID 写回台账；
   - 再进「知识库管理」上传 `知识库源文档/` 下的 txt 文件。

   > 示例数据里的工作区 ID 属于开发机，不重建就直接同步或问答会提示「工作区不存在」。
   > 跳过整步，问答页能打开但答不出内容。

5. **启动**：双击 `start-all.bat`。后端 jar 已随仓库提供，**不需要装 Maven 或 Node**。

   - 问答页 http://localhost:3000/index.html
   - 后台 http://localhost:8080/hlk/dashboard（由后端直接托管，无需 Node）
   - 后端接口 http://localhost:8080/api/kb
   - 如果本机装了前端依赖，后台也支持 http://localhost:5100/hlk/dashboard

6. **停止**：双击 `stop-all.bat`，释放 8080 / 5100 / 3000 / 3002 端口。

### 三、常见问题

- **端口被占用**：8080、5100、3000、3002 任一被占都会起不来，先关掉冲突程序，或改 `config/local.env` 里的端口。
- **后台打不开、问答页正常**：`hlk-admin/dist` 已随仓库提供，直接访问 http://localhost:8080/hlk/dashboard 即可，不需要 Node；要改前端源码才需要 `cd hlk-admin && npm install && npm run dev`。
- **提示「未找到 Java」**：安装 JDK 17+ 并设置 `JAVA_HOME`，或把 `java` 加入 PATH。启动脚本会自动查找，不用改任何文件。
- **不需要 Maven**：`hlk-server/target/hlk-server-1.0.0.jar` 已随仓库提供，克隆下来直接能启动；只有改后端源码才需要 `mvn -DskipTests package` 重新打包。
- **问答提示「工作区不存在」或同步失败**：台账里的工作区 ID 不是你本机的。按第 4 步在「知识源管理」重新创建知识源即可。
- **问答提示知识库连接失败**：检查 AnythingLLM 是否已启动、API Key 是否正确。
- **没装 Python**：问答页会自动改由后端托管，访问 http://localhost:8080/chat/index.html；语音播报需要 Python + `edge-tts`，属可选功能。
- **图片问答提示模型未安装**：执行 `ollama pull qwen2.5vl:3b`。
- **首次回答很慢**：模型首次加载需要几十秒，属正常现象。

> 不想手动配环境，可以使用单独打包的「一键部署包」：解压后双击 `一键部署.bat`，脚本自动检测并引导安装依赖。

## 一、目录结构

```
RAG项目/
├─ 00_先看这里.md             目录导览：每个文件夹放什么、怎么启动
├─ README.md                  项目技术说明（本文件）
├─ index.html                 问答前端（单文件，统一走 /api/kb/rag）
├─ whale-pet.js               右侧 Live2D 鲸鱼娘：动作 / 视线 / 眨眼 / 口型 / 语音播报
├─ assets/whale-avatar.png    回答消息的鲸鱼娘正面头像（30px 圆形显示）
├─ tts-server.py              本地在线语音服务（Edge 神经音色，默认小伊，127.0.0.1:3002）
├─ live2d/                    Live2D 模型与 PIXI / Cubism 运行库（约 4.8 MB）
├─ start-all.bat              一键启动（后端 + 后台 + 问答页 + 语音，四个窗口）
├─ stop-all.bat               一键停止（关掉 8080 / 5100 / 3000 / 3002）
├─ backup-mysql.bat            MySQL 全库备份（默认保留 14 天）
├─ restore-mysql.bat          MySQL 恢复（恢复前自动再备份一次）
├─ setup-daily-backup.bat     注册每天 02:00 自动备份计划任务
├─ remove-daily-backup.bat    删除每日备份计划任务
├─ backup-anythingllm.bat     AnythingLLM 工作区 + LanceDB 向量库备份（保留 14 天）
├─ restore-anythingllm.bat    AnythingLLM 一键恢复（自动停进程、暂存旧数据、失败回滚）
├─ setup-rag-backup.bat       注册每天 02:05 的 RAG 数据备份任务
├─ remove-rag-backup.bat      删除 RAG 数据备份任务
├─ config/local.env           本机数据库密码 / AnythingLLM Key（不要外传）
├─ config/local.env.example   配置模板（提交/换机时复制为 local.env）
├─ run-rag-regression.bat     RAG 检索回归测试入口
├─ 启动与停止/                静默启动、只启动问答页、停止脚本本体
├─ 知识库源文档/              127 篇生成稿（高血压/糖尿病/冠心病/通用）+ 原始文档 + 生成/校验/上传脚本
├─ 文档资料/
│  ├─ 验收截图/               8 类过程截图（问答/历史会话/后台/知识库/导出/修复/旧版/环境）
│  ├─ 临时测试/               上传测试文件与旧导出，可清理
│  ├─ 运行日志/               问答页静态服务日志
│  └─ 整理清单_20261121.tsv   本次整理的原路径 → 新路径记录
├─ exports/                   导出 Excel 存放目录（历史导出在 历史导出/）
├─ backups/mysql/              MySQL 备份文件与 backup.log / restore.log
├─ backups/rag/                AnythingLLM 元数据库、documents、LanceDB、vector-cache 备份
├─ tests/                     RAG 回归用例、测试脚本与最近一次报告
├─ hlk-server/                Spring Boot 3.4.12 + JDK17 编译（本机用 JDK25 运行）
│  ├─ sql/schema.sql          初始建库脚本（DROP 重建，慎用）
│  ├─ sql/patch_v2.sql        增量补表（kb_user / kb_setting，幂等）
│  ├─ sql/patch_v4_auth.sql   登录迁移（password_hash + admin 初始密码）
│  ├─ sql/patch_v5_feedback.sql 问答反馈表（kb_feedback）
│  ├─ sql/patch_v6_chat_image.sql 图片问答缩略图字段（image_data / image_name）
│  └─ src/main/java/com/hlk/admin/…
└─ hlk-admin/                 Vite + Vue3 + Element Plus 后台
   └─ start-admin-preview.bat 生产包预览（127.0.0.1:5190，自带 /api 代理）
```

## 二、端口与依赖

| 组件 | 地址 | 说明 |
| --- | --- | --- |
| AnythingLLM | http://localhost:3001 | API Base `/api/v1`，Key 放在 `config/local.env`，由后端读取 |
| Ollama | http://localhost:11434 | chat: qwen2.5:7b；embed: qllama/bge-small-zh-v1.5（512 维，中文向）；vision: qwen2.5vl:3b（图片理解） |
| Spring Boot | http://localhost:8080/api/kb | 业务接口 |
| Vue 后台 | http://localhost:8080/hlk/dashboard | 生产模式由后端托管 dist；装了前端依赖时也可用 5100 的 Vite dev server |
| 问答页 | http://localhost:8080/chat/index.html | 也支持 Python 静态服务 http://localhost:3000/index.html |
| 鲸鱼娘语音 | http://localhost:3002/health | 本地 TTS 代理，默认 Edge 小伊音色（需 Python + edge-tts） |

MySQL：`hlk_kb` 库，13 张表（kb_source / kb_document / kb_sync_log / kb_tag / kb_device_model / kb_user / kb_setting / kb_chat_session / kb_chat_message / kb_feedback / kb_graph_node / kb_graph_edge / kb_graph_meta）。

## 三、启动与停止

1. 先打开 AnythingLLM 桌面版（3001）；Ollama（11434）未启动时，`start-all.bat` 会尝试自动拉起，失败后再手动运行 `ollama serve`。
2. 双击 `start-all.bat`，等 15–30 秒左右，四个窗口分别输出青囊 Server / VITE / Serving HTTP / TTS 就绪。
3. 浏览器打开 http://localhost:8080/chat/index.html 问答（装了 Python 也可用 3000），后台 http://localhost:8080/hlk/dashboard。
4. 结束时双击 `stop-all.bat`（或运行 `启动与停止\stop-all.ps1`），会一并停止 3002 语音服务。

> 图片问答首次使用前，需要安装本地视觉模型：`ollama pull qwen2.5vl:3b`（8GB 显存推荐）或 `ollama pull qwen2.5vl:7b`（更准但更吃显存）。后端默认优先 `qwen2.5vl:7b`，找不到时自动使用 `qwen2.5vl:3b`；可用环境变量 `HLK_VISION_MODEL` / `HLK_VISION_FALLBACK_MODEL` 调整。8GB 显存务必设置 `OLLAMA_MAX_LOADED_MODELS=1`，否则视觉模型和文字模型同时驻留会把显存挤爆，导致视觉模型输出一串 `@` 的退化结果。

> 不想看到四个黑窗口时用 `启动与停止\start-all-silent.bat`：后台隐藏启动，日志写在 `hlk-server\server.log`、`hlk-admin\admin.log`、`文档资料\运行日志\chat.log`、`文档资料\运行日志\tts.log`，端口已占用会自动跳过。

> 生产包预览：先 `cd hlk-admin && npm run build`，再双击 `hlk-admin\start-admin-preview.bat`，访问 http://127.0.0.1:5190/login。预览的是 `dist` 构建产物，`/api` 由 Vite preview 代理到 8080，和 5100 的 dev server 是两套入口。

> 注意：批处理必须是 **GBK(936) 编码 + CRLF 换行**，用记事本另存为 ANSI 或直接运行现成脚本，不要用 UTF-8 覆盖，否则 cmd 会解析错乱。

## 三·一、后台登录

- 地址：http://localhost:8080/hlk/dashboard（会跳到 `/login`）
- 默认账号（统一密码 `123456`，仅本地演示用）：
  - `admin` / `123456`：超级管理员，可管理账号、参数、同步日志和全部知识库功能
  - `doctor01` / `123456`：知识库管理员，可管理知识库，不能进入系统管理
  - `nurse01` / `123456`：只读用户，只能查看列表、统计、报表和检索测试
  - `guest` / `123456`：已停用，不能登录
- 登录后可在右上角头像菜单使用「修改密码」；改密成功会让该账号已有令牌失效并回到登录页。
- 登录成功后令牌存于浏览器 `localStorage` 的 `qn_admin_token`，过期或后端重启后需重新登录；右上角头像菜单可「修改密码」或「退出登录」。
- 角色权限在 `AdminRolePolicy` 中统一判断：超级管理员可进系统管理；知识库管理员可管理知识库但不能进系统管理；只读用户只能查看列表/统计/报表和检索测试，新增、上传、同步、删除都会被后端拒绝（403）。
- 问答页需要的只读接口保持公开：`GET /api/kb/sources`、`GET /api/kb/device-models`、`/api/kb/chat/**`、`/api/kb/rag/**`；其余 `/api/**` 必须带 `X-Admin-Token`。
- 登录实现：`AuthService`（PBKDF2-SHA256 + 内存令牌）+ `AuthController` + `AdminAuthFilter`；`kb_user.password_hash` 只用于登录校验，账号列表接口不会返回该字段。
- 修改密码接口：`POST /api/auth/password`，body `{oldPassword,newPassword}`；成功后该账号所有令牌失效，需重新登录。

### 敏感配置与安全边界

- `application.yml` 不再写数据库密码和 AnythingLLM Key，改为读取 `HLK_DB_USERNAME`、`HLK_DB_PASSWORD`、`HLK_ANYTHINGLLM_API_KEY` 等环境变量。
- 本机值放在 `config\local.env`，`hlk-server\start-server.bat` 启动前会自动读取；这个文件不要提交到代码仓库、不要发给别人。
- 直接 `java -jar` 启动时，需要先自行设置上述环境变量，否则连不上数据库或调不了 AnythingLLM。
- 问答页 `index.html` 已移除硬编码 Key 和 AnythingLLM 直连回退，只访问自家后端。
- 后端默认只监听 `127.0.0.1:8080`（`HLK_SERVER_ADDRESS` 可覆盖）；如果要平板/局域网访问，启动前显式设 `HLK_SERVER_ADDRESS=0.0.0.0`，并只放行可信网段。
- 当前定位是**本机演示**：8080 / 5100 没有暴露到公网，后台已有登录与角色控制；如果要在局域网演示，至少先确认 Windows 防火墙只放行可信网段，答辩结束关闭端口映射。

## 三·二、MySQL 备份与恢复

```bat
:: 全库备份，输出到 backups\mysql\hlk_kb_时间戳.sql
backup-mysql.bat

:: 恢复最新备份（会先自动做一次安全备份，并要求输入 YES 确认）
restore-mysql.bat

:: 恢复指定备份
restore-mysql.bat backups\mysql\hlk_kb_20261122_132230_290.sql
```

- 默认连接：`127.0.0.1:3306` / `hlk_kb` / `root`，密码优先读 `config\local.env` 的 `HLK_DB_PASSWORD`；也可用环境变量 `DB_HOST`、`DB_PORT`、`DB_NAME`、`DB_USER`、`DB_PASSWORD` 覆盖。
- 备份使用 `mysqldump --single-transaction`，包含表结构与数据、例程、触发器；保留最近 14 天，日志在 `backups\mysql\backup.log`。
- 恢复前强制做一次安全备份；恢复日志在 `backups\mysql\restore.log`。生产环境不要把密码写在脚本里，建议改用 MySQL 专用只读/备份账号。

### 每日自动备份

- 已注册 Windows 计划任务：`Qingnang-Daily-MySQL-Backup`，每天 `02:00` 运行 `backup-mysql.bat`，保留 14 天。
- 重新注册/修复任务：双击 `setup-daily-backup.bat`（或运行 `setup-daily-backup.ps1`）。
- 删除任务：双击 `remove-daily-backup.bat`。
- 查看任务：

```bat
schtasks /Query /TN "Qingnang-Daily-MySQL-Backup" /FO LIST /V
```

- 手动触发一次并核对结果：

```bat
schtasks /Run /TN "Qingnang-Daily-MySQL-Backup"
```

- 当前任务以当前 Windows 用户运行，登录模式为 `Interactive only`，即电脑开机且该用户已登录时才会执行；如果要在注销后也执行，需要在管理员权限下把任务主体改成 `SYSTEM`，并确保 `SYSTEM` 对项目目录有读写权限。任务失败时查看 `backups\mysql\backup.log` 和任务计划程序的“上次结果”。

## 三·三、AnythingLLM 工作区与 LanceDB 备份

```bat
:: 手动备份一次
backup-anythingllm.bat

:: 注册每天 02:05 自动备份；删除用 remove-rag-backup.bat
setup-rag-backup.bat
```

- 备份范围：`anythingllm.db`（SQLite 元数据库，使用 Python SQLite 在线备份 API，运行中也能得到一致快照）、`documents/`（工作区文档）、`lancedb/`（当前向量库）、`vector-cache/`、`comkey/`、`.env`。
- 不备份 `engines/`（约 383 MB 的嵌入运行时）；如果换机恢复后缺少嵌入引擎，AnythingLLM 会重新下载/安装。
- 输出到 `backups\rag\anythingllm_时间戳\`，每次约 6–7 MB、640 个文件，附 `manifest.json`；默认保留 14 天，日志在 `backups\rag\backup.log`。
- 已注册计划任务 `Qingnang-Daily-RAG-Backup`，每天 `02:05` 运行；当前同样是 `Interactive only`，电脑开机并登录该用户时才会执行。
- 一键恢复（推荐）：先完全退出 AnythingLLM，双击 `restore-anythingllm.bat`，按提示输入 `RESTORE`；脚本会自动结束残留进程、暂存旧数据、覆盖恢复并校验 `anythingllm.db` 和 `lancedb`。
- 只校验最新备份：`powershell -ExecutionPolicy Bypass -File restore-anythingllm.ps1 -CheckOnly`。
- 恢复指定目录：`restore-anythingllm.bat backups\rag\anythingllm_20261122_151224`；恢复失败会自动回滚，旧数据留在 `backups\rag\before_restore_时间戳\`。
- 手动恢复兜底：将备份目录里的 `anythingllm.db`、`documents`、`lancedb`、`vector-cache`、`comkey`、`.env` 覆盖回 `C:\Users\HRC\AppData\Roaming\anythingllm-desktop\storage`，保留现有 `engines/`、`models/` 运行时，再重启 AnythingLLM 并提一个问题验证引用召回。

## 四、RAG 检索回归测试

```bat
run-rag-regression.bat
run-rag-regression.bat --verbose
```

- 用例在 `tests/rag_cases.json`，覆盖高血压/糖尿病/冠心病辨证、食疗、穴位、急症识别、药物相互作用、糖尿病足/肾病、跨库合并、三库共同管理、知识源过滤、症状型与带噪声查询，共 24 条。
- 默认调用 `http://127.0.0.1:8080/api/kb/rag/retrieve`；每条用例检查召回数量、Top 标题关键词、知识源范围、正文关键词和耗时，任一失败退出码为 1。
- 最近一次报告写入 `tests/rag_regression_report.json`；改知识库或改检索参数后可把它当回归基线。

## 五、已实现的功能

**问答侧（index.html）**
- 欢迎卡片、4 个功能标签、多知识库 chip（从 `/api/kb/sources` 读启用中的知识源；后端不可用时直接提示启动服务，不再在前端直连 AnythingLLM）
- **豆包式历史会话侧栏**：左侧会话列表（今天/昨天/更早分组、时间、消息条数、搜索、重命名、删除、清空全部），会话与消息全部存 MySQL（`kb_chat_session` / `kb_chat_message`），刷新或换设备都能恢复；切换会话即恢复完整聊天记录与引用来源
- **多轮上下文追问**：按当前会话读取历史，取最近 3 轮问答（每轮回答截 600 字）拼成生成提示词；最近两轮用户问题另拼成检索 query，追问无需重复主语也能命中；顶栏显示「上下文 N 轮」
- SSE 流式回答、引用溯源（「查看引用·N 条/M 篇」）、设备型号输入联想（`/device-models` → datalist）
- **引用原文定位**：引用面板每条资料可点「查看原文并定位」，后端只读 `知识库源文档`，前端自动定位到引用片段并黄色高亮
- **问答反馈闭环**：新回答和历史回答底部都有「有帮助 / 未解决」，历史会话切换回来也能补反馈；未解决可填原因，反馈落 MySQL `kb_feedback`，后台「反馈管理」可筛选、展开查看问答原文并标记已处理
- **统一检索 + 单答案**：一次请求检索所有选中的知识源，后端合并候选、去重、轻量重排后只调用一次模型生成一份答案；新文档完成 embedding 后自动进入下一次检索，不再固定“主库”导致新内容只入库不参与回答；Markdown 标题、列表、粗体正常渲染，底部保留「查看引用」和「复制回答」
- **图片问答**：输入框纸夹按钮或 Ctrl+V 粘贴图片；前端压缩到 1400px 用于识别、320px 缩略图存历史。后端先由本地视觉模型 `qwen2.5vl` 输出 OCR / 客观描述 / 检索短句，视觉服务采用“主 JSON → 短 JSON → 纯文本描述”三级兜底，普通风景、人物、宠物、物品、聊天截图会返回 1–3 句完整中文描述，并明确说明“不是医学图片、未检索知识库”；医学图片必须提取到舌质、舌苔、检查项目、药名等具体特征才检索知识库，检索为空直接说“知识库未找到匹配资料”，不调用常识补答；命中资料后先生成完整回答并做安全校验，一旦出现证型判断、诊断、剂量或方药推荐，就整段替换为知识库原文摘录，避免单张图片被推成“某某证”。
- 输入框自动聚焦，进入页面直接打字提问
- **右侧 Live2D 鲸鱼娘助手**：固定在问答区右侧中部，桌面端自动为人物留出空间；呼吸 / 眨眼 / 视线跟随鼠标，点击人物随机做吹泡泡、喷水、开盒等动作；提问时停止动作，回答完成后自动进入「语音播报中」并做口型同步，喇叭按钮可随时停止或重播
- **角色语音**：浏览器机械音已替换为本地 3002 服务代理的 Edge 神经音色，默认 `zh-CN-XiaoyiNeural`（小伊 · Cartoon/Lively，活泼萌系但不软塌），备选 `zh-CN-XiaoxiaoNeural`（晓晓 · 温柔自然）；在线合成失败会自动回退浏览器语音
- 顶栏「管理后台」跳 5100，后台顶栏「知识库问答」跳 3000

**后台（10 个页面 + 登录）**
0. 登录：`/login` 账号密码登录，PBKDF2 校验，令牌 12 小时；未登录访问后台接口返回 401，顶栏可退出
1. 概览分析：4 指标卡、知识源分布环形、近 7 天同步折线、最近文档
2. 知识库管理：筛选、分页、上传（AnythingLLM 两段式上传 + 台账）、初始化同步（异步对账 + 轮询）、单条/批量同步、批量删除、编辑台账别名、导出 Excel
3. 知识源管理：列表 + 详情（台账数 / 向量数）、新增 / 改名 / 启停 / 删除（同步删 AnythingLLM 工作区）
4. 知识标识管理：CRUD、重名校验、6 色胶囊
5. 设备型号管理：CRUD、重名校验、编码唯一
6. 系统管理：4 指标 + 账号 CRUD（admin 禁删）+ 6 项检索参数 + 32 条同步日志
7. 基础设施：后端 / AnythingLLM / Ollama / MySQL / LanceDB 五组件探测 + 资源覆盖统计
8. 报表管理：月度入库、类型分布、知识源表、导出明细
9. 测试功能管理：向量检索调试（多库并行、得分排序、展开全文）
10. 反馈管理：反馈统计、类型/状态筛选、展开问答原文、标记已处理；知识库管理员可见，只读用户不可见

**知识库内容（127 篇，四库差异化）**
- 总量：MySQL `kb_document` 127 条，AnythingLLM 四个工作区合计 127 篇、147 个向量块；标题去重后仍为 127，跨库零重名、正文哈希零重复。
- 分布：我的工作区 11 篇（九种体质、药食同源、慢病用药安全与随访）、高血压 43 篇、糖尿病 39 篇、冠心病 34 篇。
- 主题：每库按“证型病机 → 方剂与中成药 → 穴位外治 → 食疗药茶 → 监测与合并症 → 急症与用药安全”拆成独立短文档，每篇 360–530 字，带参考依据与免责声明。
- 检索参数：统一 RAG 每个知识源 `topN=10`、阈值 `0.18`（无结果回退 `0.12`）；查询侧对“症状/表现、调理/日常、饮食、监测、治疗”做轻量同义词扩展（中医资料常把“症状”写成“表现/证型”，不扩容易漏证型文档）；合并后按「向量分 0.8 + 查询词法覆盖 0.2 + 标题命中 0.04」重排，同一文档最多 2 个片段，最终最多 12 个片段 / 8000 字符。
- 生成参数：Ollama `qwen2.5:7b`，`temperature=0.1`、`num_predict=2048`、`num_ctx=32768`；提示词要求只依据检索资料、资料不足说“资料未提及”、按资料覆盖的信息量决定详略、急症先提示 120，结尾固定免责声明。
- 增量更新：文档上传后由 `attachToWorkspace` 触发 `/workspace/{slug}/update-embeddings`，完成 embedding 即进入该知识源索引；统一检索每次实时向所有选中知识源召回，因此新文档不需要重新配置“主库”。

## 六、接口一览（前缀 `/api/kb`）

- 登录：`POST /api/auth/login`（公开）、`GET /api/auth/me`、`POST /api/auth/logout`
- 知识源：`GET /sources`、`GET /sources/detail`、`POST/PUT/DELETE /sources/{id}`
- 文档：`GET /documents`、`POST /documents/upload`、`POST /documents/{id}/sync`、`POST /documents/batch-sync`、`DELETE /documents/{id}`、`POST /documents/batch-delete`、`PUT /documents/{id}`
- 统一 RAG：`POST /rag/stream`（多源召回 → 合并重排 → 一次生成，SSE）、`POST /rag/retrieve`（只检索调试，返回 `hits/count`）、`POST /rag/image-stream`（图片识别 → 具体特征过滤 → 知识库命中判断 → 安全校验/原文摘录，SSE，事件含 `imageAnalysis`）、`GET /rag/document?title=&workspace=`（读取引用原文，公开只读、限制根目录与 2MB）
- 问答反馈：`POST /feedback`（问答页公开提交）、`GET /feedback`、`GET /feedback/stats`、`PUT /feedback/{id}/handle`（后台需登录）
- 同步：`POST /documents/init-sync`、`GET /documents/init-sync/status`
- 导出：`GET /documents/export`（浏览器流）、`GET /documents/export-local`（后端直接写盘到 exports/）、`POST /documents/reveal`（资源管理器定位）
- 统计：`GET /stats/overview|source-distribution|status-distribution|trend|recent-documents`
- 系统：`GET /system/overview|users|settings|logs`、`POST/PUT/DELETE /system/users`
- 其他：`GET /infra/status`、`GET /report/summary`、`POST /test/retrieve`、`/tags`、`/device-models`
- 历史会话：`GET/POST /chat/sessions`、`PUT/DELETE /chat/sessions/{id}`、`DELETE /chat/sessions`、`GET/POST /chat/sessions/{id}/messages`（列表按 `updated_at` 倒序，用户首条消息自动截 40 字作标题，`msg_count` 自增）

## 七、几个踩过的坑（写进答辩可加分）

- **固定“主知识库”会让新文档只入库、不参与回答**：旧链路虽然并行查四个库，但页面只选一个主答案，其他库只补引用；新文档即使 embedding 成功，也可能永远不出现在正文里。现已改成“多源召回 → 合并去重重排 → 一次生成”，新文档只要进了索引就会参与候选。
- **短文档的固定免责声明会占用检索名额**：125 篇正文平均约 453 字，124 篇末尾带约 76 字免责声明；免责声明常被切成独立片段，旧 `topN=8` 里有时 2 段都是它。统一检索会清洗免责声明、过滤过短片段，并限制同一文档最多 2 段。
- AnythingLLM 的 `update-embeddings` 接口**不幂等**：重复调用会把文档重复挂载，初始化同步因此改成「只补缺失、绝不重复 adds」。
- 中文文件名上传会被 sanitize 成 `.txt-uuid.json`，`documents[].title` 仍保留中文，台账取 title。
- `GET /workspace/{slug}` 返回的 `workspace` 可能是单元素数组；`DELETE /workspace/{slug}` 返回 `text/plain` 的 `OK`，必须用 String 接收。
- 导出 Excel 在原工具条位置会被不可见层挡住点击，已改为后端直接写盘 + 弹窗告知路径，彻底绕开浏览器下载限制。
- Maven 打包必须 `JAVA_HOME` 指向 JDK25（全局 JDK8 会让 `instanceof` 模式匹配编译失败）。
- MySQL `queryForList` 返回的 `Timestamp` 直接序列化会带 ISO 的 `T`，前端 `new Date()` 解析不稳，`ChatRepository` 统一格式化为 `yyyy-MM-dd HH:mm:ss`。
- 历史会话切换时不能沿用上一轮的 `currentSources`，否则「查看引用」会指向别的会话；打开会话时要从最后一条 assistant 消息回填。
- **换嵌入模型必须同时清 LanceDB 与 `storage/vector-cache`**：缓存里存的是旧模型的 768 维向量，只改 `.env` + `update-embeddings` 会复用缓存，查询时报 `No vector column found ... dimension: 512`；正确做法是停服 → 备份并移走 `lancedb` 与 `vector-cache` → 重启 → 重新 adds 全部文档。
- **旧 AnythingLLM 直连链路必须 `chatMode=query`**：`automatic` 会让模型绕过资料、用自身常识作答；检索明明命中《糖尿病足的中医护理与泡脚禁忌》（37℃以下、5–10 分钟），回答仍是“40℃、手腕试温、20 分钟”。统一 RAG 已经改为“先检索、再按资料生成”，不再依赖工作区 chatMode；四个工作区仍保留 `query` 作为兜底。
- **`kb_source.doc_count` 是增量维护的**：直接 SQL 删 `kb_document` 后它不会自动减，后台左侧计数会虚高；执行 `UPDATE kb_source s SET doc_count=(SELECT COUNT(*) FROM kb_document d WHERE d.source_id=s.id)` 重算即可。
- **后台不要用 `npm run dev` 启动**：npm 会经过 `node_modules\.bin\vite.cmd` 再调用 PATH 里的 `node`，若 PATH 中存在旧 Node，Vite 6 会报 `SyntaxError: Unexpected token '||='`，看起来像“5100 打不开”。`start-admin.bat` 已改成直接用 `node_dir.txt` 里的 Node v22 运行 `node_modules\vite\bin\vite.js`，彻底绕开 PATH。
- **`update-embeddings` 的 `adds` 对已挂载文档会重复插入 `workspace_documents`**：`remoteCount` 会翻倍（如 11 变 22），但 LanceDB 向量数不变；需按 `(workspaceId, docpath)` 去重后重启。

## 八、Live2D 鲸鱼娘说明

- 文件位置：`whale-pet.js`（逻辑）、`live2d/vendor/`（PIXI + Cubism 运行库）、`live2d/model/`（模型与贴图）。
- 模型来源：GitHub 开源项目 [`Andersen216/dsh-whale-girl-live2d`](https://github.com/Andersen216/dsh-whale-girl-live2d)，同角色「DS 鲸鱼娘」。
- 模型授权：素材为 **CC BY-NC-SA 4.0**，仅用于非商业课程演示；作者署名为「上善无形 / ZipZipPipe / 氵六青」，页面右下角已保留 `Live2D · DS鲸鱼娘（非商业）` 署名。
- 已启用动作：随机待机用 `bubble`、`splash`、`openLid`，4.6 秒后自动回到待机；点击互动额外使用 `aidale`、`selfieQuick` 以及程序化的 `jump` / `run` / `spin` / `stand` / `pose` 位移与缩放动作。
- 点击互动：点击模型会随机说一条短句并合成语音，最近 6 条不重复；同时根据台词触发起跳、绕场小跑、转圈或起身的大动作。该模型本身没有独立腿部骨骼，跑步/起身是容器级位移、缩放和旋转，不是新增骨骼动画。
- 回答与引用：多知识源统一召回后只生成一份答案，答案完整返回即锁定并开始朗读；引用面板展示本次合并后的命中片段，不再出现“主库答案 + 其他库补引用”的两段式流程。
- 语音播报：优先本地 3002 的 Edge 神经语音（默认小伊），失败才回退浏览器 TTS；回答完成后自动播报完整内容（不再固定截断 560 字，TTS 服务单次上限 3600 字），点底部喇叭或右侧状态条可暂停/继续。
- 适配：宽屏（≥1180px）显示并给内容留 300–390px 右侧空间；窄屏隐藏人物，避免遮挡输入区。模型文件必须通过 HTTP 访问（`http://localhost:3000/index.html`），直接双击 `file://` 打开会被浏览器拦截加载。
