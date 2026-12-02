/* WeBox 兼容适配器（movieshell V8 引擎用，1.5.9）。
 *
 * 让 WeBox 格式的 JS 源（WeBox.define 注册 filters/list/search/detail/play，
 * 宿主能力经 ctx.http/ctx.store/ctx.crypto/ctx.signal/ctx.fail/ctx.url/ctx.cache）
 * 在只认 drpy 规则的引擎里直接跑，不用逐个改写。
 *
 * 载入顺序（引擎负责）：host.js → shim.js → 本文件 → 规则源码。
 * 本文件依赖 shim.js 的 request()/CryptoJS/log；覆盖 shim.js 导出的
 * __drpyHome/__drpyCategory/__drpyFilters/__drpyDetail/__drpySearch/__drpyPlay。
 * drpy 规则不加载本文件，行为不受影响。
 *
 * 适配口径（见 1.5.9 设计简报）：
 * - home：filters() 的 category 选项作分类，list({category:'newest'}) 第一页作推荐。
 * - category(tid,pg)：list({cursor: pg>1 ? String(pg) : null, filters:{category:tid}})。
 * - detail：groups 拼 vod_play_from（组名 $$$）/vod_play_url（组内 名$集id 用 #，
 *   组间 $$$）；同时缓存 episodeId→{contentId, groupId} 供播放用。
 * - play(flag,id)：按缓存取 contentId/groupId（查不到时 groupId='main'、contentId=id），
 *   取 sources[0].url（源内已滤掉加密清单）。
 * - 异常统一包成 {"error": "..."}（引擎现有 error 口径）。
 * 已知边界：ctx.http 的 per-call timeoutMs 不透传，按宿主预算走（单请求 5 秒、
 * 整 call 25 秒）；settings 字段 UI 不做，按默认值跑；requires 除 crypto 外的能力不提供。
 */
(function () {
'use strict';

var __weboxDef = null;
/** episodeId → {contentId, groupId}：detail 阶段登记，play 阶段查（drpy 只给 flag+id）。 */
var __weboxEpisodeCache = {};
/** cache.generation：本版恒 0（settings 随规则加载固定，换规则即重建会话）。 */
var __weboxGeneration = 0;

function __weboxErrJson(e) {
    var msg = '';
    try { msg = String((e && e.message) || e || 'WeBox 执行失败'); } catch (ignored) { msg = 'WeBox 执行失败'; }
    try { return JSON.stringify({ error: msg }); } catch (ignored) { return '{"error":"WeBox 执行失败"}'; }
}

function __weboxNeedDef() {
    if (!__weboxDef) throw new Error('WeBox 源未注册：规则没有调用 WeBox.define');
    return __weboxDef;
}

function __weboxLog() {
    try {
        if (typeof globalThis.log === 'function') globalThis.log.apply(null, arguments);
    } catch (e) {}
}

/* ---------- ctx.crypto：CryptoJS 子集桥接 ----------
 * shim.js 的 CryptoJS 子集拒字符串 AES 密钥（会静默算错），key/iv 一律经
 * Utf8.parse 转 WordArray 再传。只支持 utf8 输入/base64 输出（加密）与
 * base64 输入/utf8 输出（解密）——WeBox 源的实际用法；其余编码直接 throw。 */
function __weboxCrypto() {
    return {
        md5: function (s) {
            return globalThis.CryptoJS.MD5(String(s == null ? '' : s)).toString();
        },
        aesEncrypt: function (s, k, iv, opts) {
            opts = opts || {};
            if (opts.inputEncoding && opts.inputEncoding !== 'utf8') {
                throw new Error('WeBox aesEncrypt 只支持 utf8 输入，收到 ' + opts.inputEncoding);
            }
            if (opts.outputEncoding && opts.outputEncoding !== 'base64') {
                throw new Error('WeBox aesEncrypt 只支持 base64 输出，收到 ' + opts.outputEncoding);
            }
            return globalThis.CryptoJS.AES.encrypt(
                globalThis.CryptoJS.enc.Utf8.parse(String(s == null ? '' : s)),
                globalThis.CryptoJS.enc.Utf8.parse(String(k)),
                {
                    iv: globalThis.CryptoJS.enc.Utf8.parse(String(iv)),
                    mode: globalThis.CryptoJS.mode.CBC,
                    padding: globalThis.CryptoJS.pad.Pkcs7
                }
            ).toString();
        },
        aesDecrypt: function (s, k, iv, opts) {
            opts = opts || {};
            if (opts.inputEncoding && opts.inputEncoding !== 'base64') {
                throw new Error('WeBox aesDecrypt 只支持 base64 输入，收到 ' + opts.inputEncoding);
            }
            if (opts.outputEncoding && opts.outputEncoding !== 'utf8') {
                throw new Error('WeBox aesDecrypt 只支持 utf8 输出，收到 ' + opts.outputEncoding);
            }
            return globalThis.CryptoJS.AES.decrypt(
                String(s == null ? '' : s),
                globalThis.CryptoJS.enc.Utf8.parse(String(k)),
                {
                    iv: globalThis.CryptoJS.enc.Utf8.parse(String(iv)),
                    mode: globalThis.CryptoJS.mode.CBC,
                    padding: globalThis.CryptoJS.pad.Pkcs7
                }
            ).toString(globalThis.CryptoJS.enc.Utf8);
        }
    };
}

/* ---------- ctx.http：走 shim.js 的 request()（宿主 http RPC） ----------
 * 返回 {data: 文本}（源里 postRaw 按 resp.data 取，缺失时回落 resp 本身）；
 * 失败时 request() 按 drpy 契约回 ""，源内按“响应无法解析”走下一 host/重试。
 * opts.timeoutMs 不透传：宿主单请求上限与整 call 预算为准绳。 */
function __weboxHttp() {
    function call(method, url, opts) {
        opts = opts || {};
        var headers = (opts.headers && typeof opts.headers === 'object') ? opts.headers : {};
        /* WorkBuddy P2-3：请求体字段兼容 text/body/data（ONE 用 text；规范字段名未定，先兼容）。 */
        var body = opts.text;
        if (body == null) body = opts.body;
        if (body == null) body = opts.data;
        return globalThis.request(String(url), {
            method: method,
            body: body == null ? '' : String(body),
            headers: headers
        }).then(function (text) {
            return { data: text == null ? '' : String(text) };
        });
    }
    return {
        post: function (url, opts) { return call('POST', url, opts); },
        get: function (url, opts) { return call('GET', url, opts); }
    };
}

/* ---------- ctx.store：走宿主 store RPC，按源 id 分桶持久化 ---------- */
function __weboxStore() {
    var ns = (__weboxDef && __weboxDef.id) ? String(__weboxDef.id) : 'unknown';
    return {
        get: function (key) {
            return globalThis.__hrpc({
                kind: 'store', op: 'get', ns: ns, key: String(key)
            }).then(function (v) { return v == null ? '' : String(v); });
        },
        set: function (key, value) {
            return globalThis.__hrpc({
                kind: 'store', op: 'set', ns: ns, key: String(key),
                value: value == null ? '' : String(value)
            }).then(function () { return ''; });
        }
    };
}

function __weboxMakeCtx() {
    var def = __weboxNeedDef();
    var settings = {};
    try {
        var fields = (def.settings && def.settings.fields) || [];
        fields.forEach(function (f) {
            if (f && f.key != null) settings[f.key] = (f.default !== undefined ? f.default : null);
        });
    } catch (e) {}
    return {
        settings: settings,
        cache: {
            generation: __weboxGeneration,
            seconds: function (n) { return n; }
        },
        crypto: __weboxCrypto(),
        http: __weboxHttp(),
        store: __weboxStore(),
        signal: { throwIfAborted: function () {} },
        fail: function (code, msg) {
            var err = new Error(msg || String(code));
            err.code = code;
            throw err;
        },
        url: {
            origin: function (u) {
                var m = String(u || '').match(/^(https?:\/\/[^\/]+)/i);
                return m ? m[1] : '';
            }
        }
    };
}

/* ---------- WeBox.define ---------- */
globalThis.WeBox = {
    define: function (def) {
        if (!def || typeof def !== 'object') throw new Error('WeBox.define: 定义无效');
        /* WorkBuddy P2-2：id 必填——缺 id 的源会共用 'unknown' store 桶，token 跨源串写。 */
        if (typeof def.id !== 'string' || !def.id) throw new Error('WeBox.define: 缺少 id');
        var missing = [];
        ['filters', 'list', 'search', 'detail', 'play'].forEach(function (k) {
            if (typeof def[k] !== 'function') missing.push(k);
        });
        if (missing.length) {
            throw new Error('WeBox.define: 缺少入口 ' + missing.join(','));
        }
        var reqs = def.requires || [];
        reqs.forEach(function (r) {
            if (r !== 'crypto') __weboxLog('WeBox 提示：requires[' + r + '] 本版不提供，按缺失处理');
        });
        __weboxDef = def;
    }
};

/* ---------- drpy 入口转接 ---------- */

function __weboxToVod(item) {
    item = item || {};
    return {
        vod_id: String(item.id == null ? '' : item.id),
        vod_name: String(item.title || ''),
        vod_pic: String(item.poster || ''),
        vod_remarks: String(item.subtitle || item.description || '')
    };
}

function __weboxToVodList(items) {
    return (items || []).map(__weboxToVod);
}

/** filters() 里 select 组默认值的汇总（home 推荐用）。 */
function __weboxDefaultFilters(filterDefs) {
    var out = {};
    (filterDefs || []).forEach(function (g) {
        if (!g || !g.key) return;
        var opts = g.options || [];
        if (opts.length) {
            var picked = null;
            if (g.default != null) {
                opts.forEach(function (o) { if (String(o.value) === String(g.default)) picked = o; });
            }
            out[g.key] = String((picked || opts[0]).value);
        }
    });
    return out;
}

globalThis.__drpyHome = async function () {
    try {
        var def = __weboxNeedDef();
        var ctx = __weboxMakeCtx();
        var filterDefs = await def.filters(ctx);
        var cls = [];
        (filterDefs || []).forEach(function (g) {
            if (g && g.key === 'category' && Array.isArray(g.options)) {
                g.options.forEach(function (o) {
                    cls.push({ type_id: String(o.value), type_name: String(o.label) });
                });
            }
        });
        var defaults = __weboxDefaultFilters(filterDefs);
        if (defaults.category == null) defaults.category = 'newest';
        var res = await def.list(ctx, { cursor: null, filters: defaults, refresh: false });
        return JSON.stringify({ 'class': cls, list: __weboxToVodList(res && res.items) });
    } catch (e) { return __weboxErrJson(e); }
};

globalThis.__drpyCategory = async function (tid, pg, filter) {
    try {
        var def = __weboxNeedDef();
        pg = pg || 1;
        var f = {};
        if (filter && typeof filter === 'object') {
            Object.keys(filter).forEach(function (k) { f[k] = filter[k]; });
        }
        if (f.category == null) f.category = tid;
        var res = await def.list(__weboxMakeCtx(), {
            cursor: pg > 1 ? String(pg) : null, filters: f, refresh: pg === 1
        });
        return JSON.stringify({ list: __weboxToVodList(res && res.items), page: pg });
    } catch (e) { return __weboxErrJson(e); }
};

globalThis.__drpyFilters = async function (tid) {
    try {
        var def = __weboxNeedDef();
        var filterDefs = await def.filters(__weboxMakeCtx());
        var groups = (filterDefs || []).map(function (g) {
            g = g || {};
            var opts = Array.isArray(g.options) ? g.options : [];
            return {
                key: String(g.key || ''),
                name: String(g.label || g.key || ''),
                value: opts.map(function (o) {
                    o = o || {};
                    return { n: String(o.label == null ? '' : o.label), v: String(o.value == null ? '' : o.value) };
                })
            };
        });
        return JSON.stringify({ filterable: groups.length ? 1 : 0, groups: groups });
    } catch (e) { return __weboxErrJson(e); }
};

globalThis.__drpyDetail = async function (id) {
    try {
        var def = __weboxNeedDef();
        var d = await def.detail(__weboxMakeCtx(), { id: String(id) });
        /* WorkBuddy P2-1：进详情即清空旧缓存，断点续播/历史直连不再错命中上一个内容。 */
        __weboxEpisodeCache = {};
        var groups = (d && d.groups) || [];
        var from = [];
        var urls = [];
        groups.forEach(function (g) {
            g = g || {};
            /* WorkBuddy P2-1：缓存键与 vod_play_from 同源（组名优先），多组同 eid 不撞键。 */
            var gname = String(g.name || g.id || '');
            from.push(gname);
            var eps = ((g.episodes || []).map(function (ep) {
                ep = ep || {};
                var eid = String(ep.id);
                __weboxEpisodeCache[gname + '|' + eid] = { contentId: String(d.id), groupId: String(g.id || g.name || '') };
                return String(ep.name || eid) + '$' + eid;
            }));
            urls.push(eps.join('#'));
        });
        return JSON.stringify({
            vod_id: String(d.id),
            vod_name: String(d.title || ''),
            vod_pic: String(d.poster || ''),
            vod_content: String(d.summary || ''),
            vod_play_from: from.join('$$$'),
            vod_play_url: urls.join('$$$')
        });
    } catch (e) { return __weboxErrJson(e); }
};

globalThis.__drpySearch = async function (wd, pg) {
    try {
        var def = __weboxNeedDef();
        var res = await def.search(__weboxMakeCtx(), {
            query: String(wd), cursor: (pg && pg > 1) ? String(pg) : null
        });
        return JSON.stringify({ list: __weboxToVodList(res && res.items) });
    } catch (e) { return __weboxErrJson(e); }
};

globalThis.__drpyPlay = async function (flag, id) {
    try {
        var def = __weboxNeedDef();
        /* v1.5.10（TA P3-1）：只按 组名|eid 查。1.5.9 留的裸 eid 回退是死代码——
           缓存键一律含 |，裸 eid 永远查不中；查不到时 groupId='main'/contentId=id 兜底。 */
        var ep = __weboxEpisodeCache[String(flag) + '|' + String(id)] || null;
        var contentId = ep ? ep.contentId : String(id);
        var groupId = ep ? ep.groupId : 'main';
        var r = await def.play(__weboxMakeCtx(), {
            groupId: groupId, contentId: contentId, episodeId: String(id)
        });
        var srcs = (r && r.sources) || [];
        if (!srcs.length) throw new Error('无可用播放线路');
        var first = srcs[0] || {};
        if (!first.url) throw new Error('无可用播放线路');
        return JSON.stringify({ url: String(first.url), parse: 0, jx: 0, header: {} });
    } catch (e) { return __weboxErrJson(e); }
};

})();
