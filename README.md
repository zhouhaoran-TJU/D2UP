# D2UP

学习打卡 App，面向大模型、端到端自动驾驶、具身智能算法岗。

## 功能

- 五个方向：基础知识、核心算法（Transformer / 强化学习 / Diffusion）、大模型、端到端自动驾驶、具身智能
- 首次进入选择主攻方向，首页可随时切换；每个方向附典型岗位 JD 要求
- 系统化图文课程：每课按「为什么 → 原理 → 公式 → 对比 → 工程 → 小结」讲解，附本课要点；含公式符号解释、对比表、代码、框图 / 函数曲线 / 条形图（Canvas 绘制）
- 今日推荐：每天为当前方向推荐一课，学完即做课后考试，考完才算完成本课
- 复习考试：从已学课程中抽 10 / 20 题，错题（最多 40%）和久未复习的题优先
- 考试页另有自由练习、全方向混合、错题本、面试问答卡、高频面试题
- 每日打卡：完成课后考试或复习考试（或答 5 题）解锁，首页显示「学习+考试 → 复习 → 打卡」三步，记录连续天数、月历和学习统计
- 应用内检查更新（读取 `dist/version.json`）

## 网页版

`web/` 是纯静态网页，直接读取 `app/src/main/assets/content/` 里同一份内容，进度存在浏览器 localStorage。

- 线上地址：https://zhouhaoran-tju.github.io/D2UP/web/（需在仓库 Settings → Pages 选 `main` 分支、`/ (root)`）
- 本地预览：`python3 -m http.server 8765 --bind 127.0.0.1`，打开 http://127.0.0.1:8765/web/

## 内容

内容在 `app/src/main/assets/content/<方向>.json`，格式见 `docs/CONTENT_SCHEMA.md`。改完运行：

```bash
python3 scripts/validate_content.py
```

## 构建

```bash
./build_debug_apk.sh   # dist/D2UP-debug.apk
./build_beta_apk.sh    # dist/D2UP-beta.apk
```

构建环境复用 `/home/mi/WorkSpace/Projects/VibeCoding/.build-env`，Gradle 缓存在 `.gradle-home`，可离线构建。
发布时更新 `app/build.gradle` 的 `versionCode`，再更新 `dist/version.json` 的大小和 sha256。
