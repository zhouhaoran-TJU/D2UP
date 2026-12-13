# D2UP 学习内容格式

每个方向一个 JSON 文件：`app/src/main/assets/content/<trackId>.json`，UTF-8，2 空格缩进。
写完必须运行 `python3 scripts/validate_content.py app/src/main/assets/content/<trackId>.json`，0 错误才算完成。

## 顶层（Track）

```json
{
  "id": "llm",
  "title": "大模型",
  "subtitle": "一句话，≤16 字",
  "color": "#6C5CE7",
  "intro": "2-3 句，说明这个方向学什么、对应什么岗位",
  "jd": [
    {"role": "大模型算法工程师", "points": ["熟悉 Transformer 结构与训练细节", "..."]}
  ],
  "chapters": [
    {"id": "llm_c1", "title": "章节名", "lessons": [ Lesson, ... ]}
  ]
}
```

- `jd`：2-3 个典型岗位，每个 4-6 条要求，参考真实招聘 JD 的写法概括（不要抄具体公司原文）。

## Lesson

```json
{
  "id": "llm_rope",
  "title": "RoPE 旋转位置编码",
  "summary": "一句话说清这一课讲什么，≤30 字",
  "minutes": 8,
  "level": "入门 | 进阶 | 高级",
  "tags": ["面试高频", "手推公式"],
  "keypoints": ["RoPE 用旋转把位置编进 Q/K", "..."],
  "blocks": [ Block, ... ],
  "quiz": [ Quiz, ... ],
  "interview": [ Interview, ... ]
}
```

- `id` 全局唯一，用方向 id 做前缀（如 `llm_`、`e2e_`）。
- `keypoints`：3-6 条「本课要点」，每条 ≤40 字，学完和考试结果页展示，用于记忆。
- **知识正文是主体，问答是辅助。** 每课 14-24 个 block，知识正文 ≥1200 字（校验脚本统计 text/列表/公式解释/表格/图），**至少 2 个图（diagram / plot / bars）**；`quiz` 5-8 题；`interview` 3-4 题。
- 每课按系统讲解的顺序组织，建议小节（heading）：
  1. **为什么**：要解决什么问题、之前的方法哪里不行
  2. **核心原理**：直觉 + 机制，配框图
  3. **公式 / 推导**：关键公式逐个解释符号，必要时给推导步骤（steps）
  4. **变体与对比**：同类方法对比表，各自优缺点
  5. **工程实践**：超参、坑、复杂度、显存/算力估算、实际系统里怎么用
  6. **小结与联系**：和前后课程、其他方向的联系
- 写法：短句、要点化，先直觉再公式。手机屏幕阅读，单个 text 不超过 200 字，长内容拆成多个 block。
- quiz 题目必须能在本课正文里找到依据（学完即考）。

## Block 类型

| type | 字段 | 说明 |
|---|---|---|
| `heading` | `text` | 小节标题 |
| `text` | `text` | 段落，支持 `**加粗**` 和 `` `代码` `` |
| `bullets` | `items: [str]` | 要点列表，3-6 条 |
| `steps` | `items: [str]` | 有序步骤 |
| `formula` | `text`, `explain: [str]` | 公式用 Unicode 写（如 `softmax(QKᵀ/√dₖ)V`），不要 LaTeX；`explain` 每条 “符号：含义” |
| `code` | `text`, `lang` | 短代码（≤20 行，PyTorch/Python 风格），用于手写题 |
| `tip` | `kind`, `text` | `kind` 取 `interview`(面试提示) / `insight`(直觉) / `warn`(易错点) |
| `table` | `headers: [str]`, `rows: [[str]]` | 对比表，列数 2-4，单元格 ≤14 字 |
| `diagram` | `title`, `nodes`, `edges`, `caption?` | 框图，见下 |
| `plot` | `title`, `curves`, `xmin`, `xmax`, `ymin?`, `ymax?`, `caption?` | 函数曲线，见下 |
| `bars` | `title`, `items: [{label, value}]`, `unit?`, `caption?` | 横向条形图，value 为数字 |

### diagram

网格布局框图。节点按 `row`（从 0 开始，自上而下）、`col`（从 0 开始，自左而右）放置。

```json
{
  "type": "diagram",
  "title": "Transformer Block",
  "nodes": [
    {"id": "x", "label": "输入 x", "row": 0, "col": 0, "color": "gray"},
    {"id": "attn", "label": "Multi-Head\nAttention", "row": 1, "col": 0, "color": "accent"},
    {"id": "ffn", "label": "FFN", "row": 2, "col": 0, "color": "blue"}
  ],
  "edges": [
    {"from": "x", "to": "attn"},
    {"from": "attn", "to": "ffn", "label": "残差+LN", "dashed": false}
  ],
  "caption": "可选，一句说明"
}
```

- `col` 取 0-3（最多 4 列），`row` 取 0-7；同一格只能一个节点。
- 可选 `span`（1-4）让节点横跨多列，从 `col` 开始向右，不能越界，也不能和其他节点重叠。
- `label` ≤ 14 个字符，可用 `\n` 换行（最多 2 行）。
- `color`：`accent`（方向主色）/ `blue` / `green` / `orange` / `purple` / `red` / `gray`。
- 边自动从源节点边缘画到目标节点边缘；`label` ≤ 8 字，`dashed` 可选。

### plot

只能使用下列内置函数（`fn`），App 端直接绘制：

`relu, leaky_relu, sigmoid, tanh, gelu, silu, softplus, step, exp, log, square, abs, sin, cos, gaussian, linear, cosine_lr, warmup_cosine, linear_decay, alpha_bar_linear, alpha_bar_cosine, kl_curve, huber, mse_loss, ce_loss, focal_loss`

- `cosine_lr / warmup_cosine / linear_decay`：x∈[0,1] 表示训练进度，y 为学习率比例。
- `alpha_bar_linear / alpha_bar_cosine`：x∈[0,1] 表示 t/T，y 为 ᾱₜ。
- `ce_loss`：-log(x)，x∈(0,1] 为正确类概率；`focal_loss`：-(1-x)²log(x)。
- `huber / mse_loss`：x 为误差。`kl_curve`：x·log(x) 形状。`gaussian`：标准正态密度。`linear`：y=x。

```json
{"type": "plot", "title": "激活函数", "xmin": -4, "xmax": 4, "ymin": -1.5, "ymax": 4,
 "curves": [{"fn": "relu", "label": "ReLU"}, {"fn": "gelu", "label": "GELU"}]}
```

曲线最多 3 条。

## Quiz（选择题）

```json
{"q": "题干", "options": ["A", "B", "C", "D"], "answer": 1, "explain": "为什么选这个，≤80 字"}
```

- 2-4 个选项，`answer` 为正确选项下标（0 起），正确答案位置要分散，不要总是 0。
- 题目参考真实面试和岗位要求：概念辨析、公式细节、复杂度计算、工程取舍。

## Interview（面试问答）

```json
{"q": "面试官会怎么问", "a": "参考答案，要点式，用 \n 分行，≤300 字", "level": "基础 | 进阶 | 高频"}
```
