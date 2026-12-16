# D2UP 账号同步

后端是 Supabase：用户名 + 密码登录（GoTrue；用户名映射成内部邮箱 `<用户名>@users.d2up.app`，需在 Supabase 关闭「Confirm email」），数据存在 `public.user_data`，每个账号一行，行级权限只允许本人读写。建表 SQL 见 `docs/supabase.sql`。

## 同步文档（v1）

```json
{
  "v": 1,
  "done": ["lessonId"],
  "checkins": ["2026-12-16"],
  "best": {"lessonId": 80},
  "seen": {"lessonId#0": 20438},
  "daily": {"2026-12-16": {"lessons": 1, "answers": 7, "reviews": 1}},
  "answered": 120, "correct": 96,
  "flags": {"w:lessonId#0": [1, 1765880000000], "m:lessonId#2": [0, 1765880000000]},
  "asks": {"lessonId": [{"id": "1765880000000", "q": "...", "a": "...", "t": 1765880000000, "quote": "...", "block": 3}]},
  "askDel": ["1765880000000"]
}
```

## 合并规则（App 的 `SyncMerge.java` 与网页的 `mergeSync` 必须一致）

| 字段 | 规则 |
|---|---|
| done / checkins / askDel | 并集 |
| best / seen | 取较大值 |
| daily | 每天每个计数取较大值 |
| answered / correct | 取较大值 |
| flags（w=错题，m=已掌握） | 时间戳新的赢 |
| asks | 按 id 并集，去掉 askDel 里的，按时间排序 |

同步流程：拉取远端 → 与本地合并 → 写回本地 → 合并结果有变化时上传。不登录时只存本地。API Key、主攻方向等设备设置不同步。
