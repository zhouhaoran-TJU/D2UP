package com.zhouhaoran.d2up;

import static org.junit.Assert.assertEquals;

import org.json.JSONObject;
import org.junit.Test;

public class SyncMergeTest {
    private static JSONObject j(String s) throws Exception {
        return new JSONObject(s);
    }

    @Test
    public void unionsAndMaxes() throws Exception {
        JSONObject a = j("{done:['a','b'],checkins:['2026-12-01'],best:{a:60,b:90},answered:10,correct:7,"
                + "daily:{'2026-12-01':{lessons:1,answers:5,reviews:0}}}");
        JSONObject b = j("{done:['c'],checkins:['2026-12-02'],best:{a:80},answered:12,correct:6,"
                + "daily:{'2026-12-01':{lessons:0,answers:8,reviews:1}}}");
        JSONObject m = SyncMerge.merge(a, b);
        assertEquals(3, m.getJSONArray("done").length());
        assertEquals(2, m.getJSONArray("checkins").length());
        assertEquals(80, m.getJSONObject("best").getInt("a"));
        assertEquals(90, m.getJSONObject("best").getInt("b"));
        assertEquals(12, m.getLong("answered"));
        assertEquals(7, m.getLong("correct"));
        JSONObject d = m.getJSONObject("daily").getJSONObject("2026-12-01");
        assertEquals(1, d.getInt("lessons"));
        assertEquals(8, d.getInt("answers"));
        assertEquals(1, d.getInt("reviews"));
    }

    @Test
    public void flagsNewerWins() throws Exception {
        JSONObject a = j("{flags:{'w:x#0':[1,100],'m:y#1':[0,300]}}");
        JSONObject b = j("{flags:{'w:x#0':[0,200],'m:y#1':[1,250]}}");
        JSONObject f = SyncMerge.merge(a, b).getJSONObject("flags");
        assertEquals(0, f.getJSONArray("w:x#0").getInt(0));
        assertEquals(0, f.getJSONArray("m:y#1").getInt(0));
    }

    @Test
    public void asksUnionByIdAndHonorDeletes() throws Exception {
        JSONObject a = j("{asks:{L:[{id:'1',q:'q1',a:'a1',t:1},{id:'3',q:'q3',a:'a3',t:3}]},askDel:[]}");
        JSONObject b = j("{asks:{L:[{id:'1',q:'q1',a:'a1',t:1},{t:2,q:'old',a:'x'}]},askDel:['3']}");
        JSONObject m = SyncMerge.merge(a, b);
        assertEquals(2, m.getJSONObject("asks").getJSONArray("L").length());
        assertEquals("old", m.getJSONObject("asks").getJSONArray("L").getJSONObject(1).getString("q"));
        // 合并是幂等的
        assertEquals(m.toString(), SyncMerge.merge(m, m).toString());
    }
}
