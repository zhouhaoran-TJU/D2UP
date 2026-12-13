#!/usr/bin/env python3
"""校验 D2UP 学习内容 JSON。用法: validate_content.py <file.json> [...]，不带参数时校验全部。"""
import json
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
CONTENT_DIR = ROOT / "app/src/main/assets/content"
COLORS = {"accent", "blue", "green", "orange", "purple", "red", "gray"}
FNS = {
    "relu", "leaky_relu", "sigmoid", "tanh", "gelu", "silu", "softplus", "step", "exp", "log",
    "square", "abs", "sin", "cos", "gaussian", "linear", "cosine_lr", "warmup_cosine",
    "linear_decay", "alpha_bar_linear", "alpha_bar_cosine", "kl_curve", "huber", "mse_loss",
    "ce_loss", "focal_loss",
}
TIP_KINDS = {"interview", "insight", "warn"}
LEVELS = {"入门", "进阶", "高级"}
IV_LEVELS = {"基础", "进阶", "高频"}


MIN_KNOWLEDGE_CHARS = 1200


def knowledge_chars(blocks):
    """统计知识正文字数：text/heading/tip/formula/code 文本、列表项、表格单元格、图标题。"""
    n = 0
    for b in blocks:
        if not isinstance(b, dict):
            continue
        n += len(b.get("text", "") or "") + len(b.get("title", "") or "") + len(b.get("caption", "") or "")
        for key in ("items", "explain"):
            for x in b.get(key, []) or []:
                if isinstance(x, str):
                    n += len(x)
        for row in b.get("rows", []) or []:
            n += sum(len(c) for c in row if isinstance(c, str))
        for node in b.get("nodes", []) or []:
            n += len(node.get("label", "") or "")
    return n


class Checker:
    def __init__(self):
        self.errors = []
        self.warnings = []

    def err(self, where, msg):
        self.errors.append(f"{where}: {msg}")

    def warn(self, where, msg):
        self.warnings.append(f"{where}: {msg}")

    def need_str(self, obj, key, where, max_len=None):
        value = obj.get(key)
        if not isinstance(value, str) or not value.strip():
            self.err(where, f"缺少非空字符串字段 {key}")
            return ""
        if max_len and len(value) > max_len:
            self.warn(where, f"{key} 长度 {len(value)} > {max_len}")
        return value

    def need_list(self, obj, key, where, min_len=1):
        value = obj.get(key)
        if not isinstance(value, list) or len(value) < min_len:
            self.err(where, f"{key} 需要至少 {min_len} 项的列表")
            return []
        return value

    def block(self, b, where):
        t = b.get("type")
        if t in ("heading", "text"):
            self.need_str(b, "text", where, 200 if t == "text" else 30)
        elif t in ("bullets", "steps"):
            for i, item in enumerate(self.need_list(b, "items", where)):
                if not isinstance(item, str) or not item.strip():
                    self.err(where, f"items[{i}] 不是非空字符串")
        elif t == "formula":
            self.need_str(b, "text", where)
            ex = b.get("explain", [])
            if not isinstance(ex, list) or not all(isinstance(x, str) for x in ex):
                self.err(where, "explain 必须是字符串列表")
        elif t == "code":
            text = self.need_str(b, "text", where)
            if text.count("\n") > 24:
                self.warn(where, "代码超过 24 行")
        elif t == "tip":
            if b.get("kind") not in TIP_KINDS:
                self.err(where, f"tip.kind 必须是 {sorted(TIP_KINDS)}")
            self.need_str(b, "text", where, 200)
        elif t == "table":
            headers = self.need_list(b, "headers", where, 2)
            for i, row in enumerate(self.need_list(b, "rows", where)):
                if not isinstance(row, list) or len(row) != len(headers):
                    self.err(where, f"rows[{i}] 列数与 headers 不一致")
                elif not all(isinstance(c, str) for c in row):
                    self.err(where, f"rows[{i}] 单元格必须是字符串")
            if len(headers) > 4:
                self.err(where, "表格最多 4 列")
        elif t == "diagram":
            self.diagram(b, where)
        elif t == "plot":
            self.need_str(b, "title", where)
            curves = self.need_list(b, "curves", where)
            if len(curves) > 3:
                self.err(where, "曲线最多 3 条")
            for c in curves:
                if c.get("fn") not in FNS:
                    self.err(where, f"未知函数 {c.get('fn')}")
            for k in ("xmin", "xmax"):
                if not isinstance(b.get(k), (int, float)):
                    self.err(where, f"{k} 必须是数字")
            if isinstance(b.get("xmin"), (int, float)) and isinstance(b.get("xmax"), (int, float)):
                if b["xmin"] >= b["xmax"]:
                    self.err(where, "xmin 必须小于 xmax")
            for k in ("ymin", "ymax"):
                if k in b and not isinstance(b[k], (int, float)):
                    self.err(where, f"{k} 必须是数字")
        elif t == "bars":
            self.need_str(b, "title", where)
            for i, item in enumerate(self.need_list(b, "items", where, 2)):
                if not isinstance(item.get("label"), str) or not isinstance(item.get("value"), (int, float)):
                    self.err(where, f"items[{i}] 需要 label(str) 和 value(number)")
        else:
            self.err(where, f"未知 block 类型 {t}")

    def diagram(self, b, where):
        self.need_str(b, "title", where)
        nodes = self.need_list(b, "nodes", where, 2)
        ids = set()
        cells = {}
        for n in nodes:
            nid = n.get("id")
            if not isinstance(nid, str) or nid in ids:
                self.err(where, f"节点 id 缺失或重复: {nid}")
                continue
            ids.add(nid)
            label = n.get("label", "")
            if not isinstance(label, str) or not label:
                self.err(where, f"节点 {nid} 缺少 label")
            else:
                lines = label.split("\n")
                if len(lines) > 2:
                    self.err(where, f"节点 {nid} label 超过 2 行")
                if any(len(line) > 14 for line in lines):
                    self.warn(where, f"节点 {nid} label 单行超过 14 字符")
            row, col, span = n.get("row"), n.get("col"), n.get("span", 1)
            if not isinstance(row, int) or not 0 <= row <= 7:
                self.err(where, f"节点 {nid} row 必须是 0-7")
                continue
            if not isinstance(col, int) or not 0 <= col <= 3:
                self.err(where, f"节点 {nid} col 必须是 0-3")
                continue
            if not isinstance(span, int) or span < 1 or col + span > 4:
                self.err(where, f"节点 {nid} span 越界")
                continue
            for c in range(col, col + span):
                if (row, c) in cells:
                    self.err(where, f"节点 {nid} 与 {cells[(row, c)]} 位置重叠")
                cells[(row, c)] = nid
            if n.get("color", "accent") not in COLORS:
                self.err(where, f"节点 {nid} color 非法")
        for e in b.get("edges", []):
            if e.get("from") not in ids or e.get("to") not in ids:
                self.err(where, f"边引用了不存在的节点: {e}")
            if "label" in e and isinstance(e["label"], str) and len(e["label"]) > 10:
                self.warn(where, f"边 label 过长: {e['label']}")

    def lesson(self, lesson, where, all_ids):
        lid = self.need_str(lesson, "id", where)
        where = f"{where}/{lid}"
        if lid in all_ids:
            self.err(where, "lesson id 重复")
        all_ids.add(lid)
        self.need_str(lesson, "title", where, 24)
        self.need_str(lesson, "summary", where, 40)
        if not isinstance(lesson.get("minutes"), int):
            self.err(where, "minutes 必须是整数")
        if lesson.get("level") not in LEVELS:
            self.err(where, f"level 必须是 {sorted(LEVELS)}")
        blocks = self.need_list(lesson, "blocks", where, 4)
        figures = 0
        for i, b in enumerate(blocks):
            if not isinstance(b, dict):
                self.err(where, f"blocks[{i}] 不是对象")
                continue
            self.block(b, f"{where}/blocks[{i}]")
            if b.get("type") in ("diagram", "plot", "bars"):
                figures += 1
        if figures < 2:
            self.warn(where, f"只有 {figures} 个图")
        knowledge = knowledge_chars(blocks)
        if knowledge < MIN_KNOWLEDGE_CHARS:
            self.warn(where, f"知识正文只有 {knowledge} 字，少于 {MIN_KNOWLEDGE_CHARS}")
        kps = lesson.get("keypoints")
        if not isinstance(kps, list) or not 3 <= len(kps) <= 6 or not all(isinstance(k, str) and k.strip() for k in kps):
            self.err(where, "keypoints 需要 3-6 条非空字符串")
        quiz = self.need_list(lesson, "quiz", where, 3)
        answers = []
        for i, q in enumerate(quiz):
            w = f"{where}/quiz[{i}]"
            self.need_str(q, "q", w)
            opts = q.get("options")
            if not isinstance(opts, list) or not 2 <= len(opts) <= 4 or not all(isinstance(o, str) and o for o in opts):
                self.err(w, "options 需要 2-4 个非空字符串")
                continue
            a = q.get("answer")
            if not isinstance(a, int) or not 0 <= a < len(opts):
                self.err(w, "answer 下标越界")
            else:
                answers.append(a)
            self.need_str(q, "explain", w, 120)
        if len(answers) >= 4 and len(set(answers)) == 1:
            self.warn(where, "所有题的正确答案位置相同")
        for i, iv in enumerate(self.need_list(lesson, "interview", where, 2)):
            w = f"{where}/interview[{i}]"
            self.need_str(iv, "q", w)
            self.need_str(iv, "a", w, 400)
            if iv.get("level") not in IV_LEVELS:
                self.err(w, f"level 必须是 {sorted(IV_LEVELS)}")

    def track(self, data, where, all_ids):
        tid = self.need_str(data, "id", where)
        self.need_str(data, "title", where)
        self.need_str(data, "subtitle", where, 20)
        self.need_str(data, "intro", where)
        color = data.get("color", "")
        if not (isinstance(color, str) and len(color) == 7 and color.startswith("#")):
            self.err(where, "color 必须是 #RRGGBB")
        for j in self.need_list(data, "jd", where):
            self.need_str(j, "role", where)
            self.need_list(j, "points", where, 3)
        count = 0
        for ch in self.need_list(data, "chapters", where):
            cw = f"{where}/{ch.get('id')}"
            cid = self.need_str(ch, "id", cw)
            if cid in all_ids:
                self.err(cw, "chapter id 重复")
            all_ids.add(cid)
            self.need_str(ch, "title", cw)
            for lesson in self.need_list(ch, "lessons", cw):
                count += 1
                self.lesson(lesson, cw, all_ids)
                if isinstance(lesson.get("id"), str) and not lesson["id"].startswith(tid + "_"):
                    self.warn(cw, f"lesson id {lesson['id']} 未以 {tid}_ 开头")
        return count


def main(argv):
    files = [pathlib.Path(p) for p in argv] or sorted(CONTENT_DIR.glob("*.json"))
    checker = Checker()
    all_ids = set()
    total = 0
    for f in files:
        try:
            data = json.loads(f.read_text(encoding="utf-8"))
        except Exception as exc:  # noqa: BLE001
            checker.err(str(f), f"JSON 解析失败: {exc}")
            continue
        n = checker.track(data, f.name, all_ids)
        print(f"{f.name}: {n} 课")
        total += n
    for w in checker.warnings:
        print("WARN", w)
    for e in checker.errors:
        print("ERROR", e)
    print(f"共 {total} 课，{len(checker.errors)} 错误，{len(checker.warnings)} 警告")
    return 1 if checker.errors else 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
