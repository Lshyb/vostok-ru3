# Codex (Plus) + Antigravity (Pro) 协同作战指南

你现在拥有一个**统一的 Git 项目仓库**：`C:\Users\Jinbao\.gemini\antigravity\scratch\vostok-ru3`。  
两个 Agent 不需要直接对话，它们通过**同一份本地目录 + `AGENTS.md` + `docs/SCHEMA.md` + `docs/STATUS.md` + Git** 完美接力。

---

## 一、 为什么这样分工最省额度、正确率最高？

| 能力维度 | Antigravity (Pro) 负责 | Codex (Plus) 负责 |
| :--- | :--- | :--- |
| **扫描版 PDF 识别** | ✅ 你的教材是**纯图片扫描版（600 DPI，无文字层）**，Antigravity 多模态读图极其稳定，直接把每课图片转成干净结构化 `data/raw/unit_XX.json`。 | — |
| **俄语词形自动生成** | — | ✅ 编写 `pymorphy3` + 词典脚本，批量生成准确的名词 6 格、形容词/副词比较级最高级、动词变位/形动词/副动词，绝不靠大模型死记硬背瞎编。 |
| **音频批量生成** | — | ✅ 编写 `edge-tts` 并发脚本，自动给单词、短语、对话（男女分角色）配音并生成 `vostok_ru3.db`。 |
| **Android 端开发** | ✅ `ui/` 目录：百词斩卡片 UI、重音字母染色、变格变位折叠表、播放动效与设备/模拟器界面调试。 | ✅ `core/` 与 `test/` 目录：FSRS 记忆调度算法、Room 双库读写、变格/变位填空出题逻辑、JVM 单元测试。 |

---

## 二、 日常协作 4 条铁律（防止两个 Agent 冲突覆盖）

1. **按目录分权，不改对方领地**
   - 两个 Agent 各自有明确“领地”（已在根目录 `AGENTS.md` 写死，Codex 启动时会自动读取 `AGENTS.md`）。
2. **不要同一秒让两个 Agent 改同一个工作区**
   - **最稳方式（轮流接力）**：让 A 做完一个小阶段 → A 更新 `docs/STATUS.md` 并 `git commit` → 再让 B 开始下一步。
   - **并行加速方式（Git 分支隔离）**：如果你想同时开两个窗口干活：
     - 让 Codex 在 `feat/pipeline-core` 分支（或单独 `git worktree`）只动 `pipeline/scripts/` 和 `android/.../core/`；
     - 让 Antigravity 在 `feat/ocr-ui` 分支只动 `data/raw/` 和 `android/.../ui/`；
     - 各自完成后分别合入 `main`。
3. **先跑通“第 1 课 MVP”，再批量第 2–12 课**
   - 先只做 `УРОК 1`（22 页），把全流程从 PDF 图片 → JSON → 音频 → SQLite → Android 手机真机刷词打通。确认重音、排版、词形表都满意后，再批量提取第 2–12 课。
4. **每次切换 Agent，只发一句标准接力指令**（见下方模板）。

---

## 三、 可直接复制的指令模板

### 第一步：给 Codex (Plus) 的第一条指令（建 Python 词形/音频/数据库管道）
在 Codex 中打开项目目录 `C:\Users\Jinbao\.gemini\antigravity\scratch\vostok-ru3`，发送：

> 请先阅读根目录的 `AGENTS.md`、`docs/SCHEMA.md`、`schema/unit_vocab.schema.json` 和 `docs/STATUS.md`。  
> 你的负责范围是 `pipeline/scripts/`。请先帮我创建 `pipeline/.venv` 并安装 `pipeline/requirements.txt`，然后编写并测试以下 4 个脚本（附带 1 份包含动词/名词/形容词/副词的小型测试 JSON fixture 和 pytest/unittest 测试）：  
> 1. `pipeline/scripts/enrich_morphology.py`：读取 `data/raw/unit_XX.json`，调用 `pymorphy3` 补全名词单复数6格、形容词变格与短尾/比较级/最高级、副词比较级/最高级、动词变位/过去式/命令式/4种形动词/2种副动词，输出到 `data/processed/unit_XX.json`。  
> 2. `pipeline/scripts/validate_unit.py`：用 `schema/unit_vocab.schema.json` 校验数据，并检查 `U+0301` 重音规范和 `word_id` 唯一性。  
> 3. `pipeline/scripts/generate_audio.py`：用 `edge-tts` 生成单词、短语和对话分角色音频（`ru-RU-SvetlanaNeural` / `ru-RU-DmitryNeural`），输出到 `data/audio/` 并同步到 `android/app/src/main/assets/audio/`。  
> 4. `pipeline/scripts/build_sqlite.py`：把 `data/processed/unit_*.json` 编译成 `android/app/src/main/assets/vostok_ru3.db`（完全符合 `docs/SCHEMA.md`）。  
> 完成后请运行测试验证，更新 `docs/STATUS.md` 并 `git commit`。

---

### 第二步：给 Antigravity (Pro) 的指令（提取第 1 课内容）
（可与上面第一步用不同分支并行，或等 Codex 完成后在 `main` 上执行）发送给 Antigravity：

> 请先渲染第 1 课（PDF 第 10–31 页）和总生词表相关页面，严格按照 `schema/unit_vocab.schema.json` 和 `docs/SCHEMA.md` 的 `U+0301` 重音规范，提取第 1 课的对话、主课文、生词表（含词性、接格、体配对）和课后题例句，生成 `data/raw/unit_01.json`。完成后更新 `docs/STATUS.md` 并 commit。

---

### 第三步：给 Codex (Plus) 的第二条指令（写 Android 核心层）
等你的电脑装好 JDK 17 和 Android SDK 后，发给 Codex：

> 请先阅读 `AGENTS.md`、`docs/SCHEMA.md` 和 `docs/STATUS.md`。  
> 你的负责范围是 `android/app/src/main/java/com/vostok/ru3/core/` 和 `android/app/src/test/`。请实现：  
> 1. Room 双库接入：只读预置库 `vostok_ru3.db` 读取 DAO + 可写用户进度库 `user_progress.db`（FSRS 卡片与复习日志 DAO）。  
> 2. FSRS 复习调度引擎（支持 Again / Hard / Good / Easy）。  
> 3. 测验出题引擎（单词听音选义 + 俄语变格/变位/形动词填空测验）。  
> 4. Media3 ExoPlayer 离线音频播放封装（播放 `assets/audio/...`）。  
> 请确保所有纯 Kotlin 核心类都有充足的 JUnit 单元测试并通过 `./gradlew test`，最后更新 `docs/STATUS.md` 并 commit。

---

### 第四步：给 Antigravity (Pro) 的指令（做百词斩风格 Android UI & 真机预览）
发给 Antigravity：

> 请阅读 `AGENTS.md` 和 `docs/STATUS.md`，基于 `core/` 层暴露的 Repository 与 StateFlow，在 `android/app/src/main/java/com/vostok/ru3/ui/` 实现：  
> 1. **今日学习页（类百词斩卡片）**：大号俄语词（重音元音高亮染色）+ 发音按钮 + 4 选 1 词义/听音测验 + 课本原句例句朗读；  
> 2. **词形详情抽屉/弹窗**：名词单复数 6 格表、形容词/副词比较级最高级、动词未完成/完成体+接格+变位+过去式+4种形动词+2种副动词折叠卡片；  
> 3. **单元词库页 & 语法专项测验页 & 进度统计页**；  
> 完成后用 Android 模拟器/真机编译运行并截图调优界面。
