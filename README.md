# D2UP

学习打卡 App，面向大模型、端到端自动驾驶、具身智能算法岗。

## 功能

- 五个方向：基础知识、核心算法（Transformer / 强化学习 / Diffusion）、大模型、端到端自动驾驶、具身智能
- 首次进入选择主攻方向，首页可随时切换；每个方向附典型岗位 JD 要求
- 图文课程：要点、公式与符号解释、对比表、代码、框图 / 函数曲线 / 条形图（Canvas 绘制）
- 每课附选择题测验和面试问答卡；刷题页支持随机抽题、全方向混合、错题本、高频面试题
- 每日打卡：学完 1 课或答 5 题解锁，记录连续天数、月历和学习统计
- 应用内检查更新（读取 `dist/version.json`）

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
