package com.movieshell.ui.components

/**
 * v0.109.0 B7：站源图标三级 fallback（可复用）。
 *
 * 背景：用户追问"DsPlayer 为什么会有 LOGO"——实测订阅 https://9280.kstore.vip/newwex.json
 * 得出：99 个站源条目只有 api/ext/filterable/indexs/key/name/quickSearch/searchable/type
 * 字段，无专用 logo 字段；但部分站源的 ext 本身就是图片 URL
 * （如 Douban 的 https://cdn.waimaimingtang.com/file/images/bwc/2026041418124）。
 * DsPlayer 的 logo 大概率是内置图标包按 key/name 匹配。
 *
 * 策略：
 * ① ext 若为图片 URL → 直接当 logo 用；
 * ② 内置常见站源图标映射表（BUILTIN_ICONS，按 key/name 匹配；这版表可为空，
 *    图标资源后续攒，框架先行）；
 * ③ 兜底：返回 null，调用方画首字色块 + 主题渐变。
 *
 * ext 误判防范（读 SubSiteStore.expandSite 得出的 ext 用途）：
 * - KIND_DRPY：ext 可能是 .js 规则文件 URL（api 是 drpy2.min.js 引擎时）；
 * - KIND_SPIDER：ext 下载后会被替换成文件内容（JSON 文本）；
 * - KIND_CMS/PY/TYPE4：ext 多为配置串/参数/JSON。
 * 所以 ext 认图片必须同时满足：http(s) 开头、无 JSON 特征、无空白、
 * 路径后缀是图片后缀，或后缀不明但路径含图片目录特征（images/img/logo/avatar）。
 * content-type 的 HEAD 校验默认不做（99 个源全量 HEAD 成本太高），只做纯字符串判断。
 * 注意：Coil 默认解不了 SVG，ext 是 .svg 时也会走到这里，调用方用 AsyncImage
 * 加载失败时回退首字色块即可，不崩。
 */
private val IMAGE_SUFFIXES = setOf("jpg", "jpeg", "png", "webp", "gif", "svg")

/** 无后缀图片 URL 的路径特征（启发式：命中才认，见文件头注释）。 */
private val IMAGE_PATH_HINTS = listOf("images", "img/", "logo", "avatar", "icon")

/**
 * 内置常见站源图标映射表：key 或 name（小写）→ 图标 URL。
 * v0.109.0：表可为空，图标资源后续攒，匹配框架先行。
 * 后续攒到图标时往这里加一行即可，key/name 优先用订阅里的 key。
 * v1.5.13：19 张彩色版图标打进包里 app/src/main/assets/icons/，不走网络
 * （WorkBuddy P1：raw.githubusercontent 国内不稳，且链接里是临时分支名）。
 * 注意：这里只加映射，绝不改源的 ext 字段。
 */
private val ICON_BASE = "file:///android_asset/icons/"
private val BUILTIN_ICONS: Map<String, String> = mapOf(
    "51吃瓜" to "${ICON_BASE}51chigua-real.webp",
    "红果短剧" to "${ICON_BASE}hongguo-real.webp",
    "哔哩哔哩" to "${ICON_BASE}bilibili-real.webp",
    "帝果" to "${ICON_BASE}media-generation-diguo-color-0-617ab507-1ee7-49ad-9217-c0d78d7782ad.webp",
    "黑料不打烊" to "${ICON_BASE}heiliao-real.webp",
    "好色tv" to "${ICON_BASE}haose-real.webp",
    "黄豆" to "${ICON_BASE}media-generation-huangdou-color-0-b2da19bb-d30a-4c38-994e-67ced8b3024a.webp",
    "黄果短剧" to "${ICON_BASE}huangguo-real.webp",
    "三级片资源" to "${ICON_BASE}media-generation-sanji-color-0-6211e046-adf5-4904-8004-6a5f23e38caa.webp",
    "野果" to "${ICON_BASE}yeguo-real.webp",
    "肉视频" to "${ICON_BASE}media-generation-roushipin-color-0-42278d76-9995-41fc-8456-8af9024f2107.webp",
    "蜜桃影视" to "${ICON_BASE}media-generation-mitao-color-0-f3d92f35-7c54-481f-a615-c44d19157172.webp",
    "missav" to "${ICON_BASE}missav-real.webp",
    "jable" to "${ICON_BASE}jable-real.webp",
    "lissav" to "${ICON_BASE}media-generation-lissav-color-0-fa34a7a8-ba02-4548-b782-667352b7308d.webp",
    "hanime1" to "${ICON_BASE}hanime1-real.webp",
    "lissav国际版" to "${ICON_BASE}media-generation-lissav-intl-color-0-c1711cda-b82d-43b5-86c9-5b14f5f339a0.webp",
    "missav第二版" to "${ICON_BASE}missav-real.webp",
    "剧末" to "${ICON_BASE}media-generation-jumo-color-0-be4a2784-c558-456a-a206-d97dd9717d76.webp",
    // v1.5.13 第 1 批：本地 PY 源 19 张（按文件基名小写建 key）。
    "1山楂影视" to "${ICON_BASE}shanzhayingshi-real.webp",
    "4k 片单" to "${ICON_BASE}media-generation-4kpiandan-color-0-e9cedfe7-5f54-4f23-95c1-f02711b0405c.webp",
    "4kvm" to "${ICON_BASE}media-generation-4kvm-color-0-f0fda903-20f9-40c7-b4cb-5dfaa64ae698.webp",
    "4k动漫" to "${ICON_BASE}media-generation-4kdongman-color-0-ad911693-7496-4d63-934f-547de9a380fb.webp",
    "4k日本动漫" to "${ICON_BASE}4kribendongman-real.webp",
    "4k影视" to "${ICON_BASE}media-generation-4kyingshi-color-0-6228a4d4-6e1e-47a7-8373-36366297e62d.webp",
    "6v" to "${ICON_BASE}media-generation-6v-color-0-2eae7593-78ff-41fb-8667-6019042710c7.webp",
    "8j" to "${ICON_BASE}media-generation-8j-color-0-07fda071-282b-4e06-bd21-4548ad0ef924.webp",
    "8j_2" to "${ICON_BASE}media-generation-8j2-color-0-df7d1e56-d122-417b-ab06-dc504bb92cce.webp",
    "10源" to "${ICON_BASE}media-generation-10yuan-color-0-f67694b8-70a6-4923-a153-cb168854edad.webp",
    "51大赛" to "${ICON_BASE}51dasai-real.webp",
    "51视频" to "${ICON_BASE}51shipin-real.webp",
    "51吸瓜动态版" to "${ICON_BASE}51dasai-real.webp",
    "74p福利图" to "${ICON_BASE}media-generation-74pfulitu-color-0-5448f7cc-f9ad-405e-9e9a-c32b71996d8f.webp",
    "91动漫" to "${ICON_BASE}media-generation-91dongman-color-0-76c179dc-b255-4ad6-9646-9ff0bbb39ce1.webp",
    "275听书" to "${ICON_BASE}media-generation-275tingshu-color-0-bbb29c74-5fb2-463d-a8ae-e80c1b6f1312.webp",
    "[成人]蝙蝠视频" to "${ICON_BASE}media-generation-bianfushipin-color-0-0df1e610-e4f0-456b-898b-8028e1be0695.webp",
    "[伦理]x影视" to "${ICON_BASE}media-generation-xyingshi-color-0-3da463ec-aafd-4e6f-a3fc-9d81ef156a92.webp",
    "[书]喜马拉雅" to "${ICON_BASE}ximalaya-real.webp",
    // 同品牌变体复用已有图，不重画。
    "51吃瓜（1)" to "${ICON_BASE}51chigua-real.webp",
    "51吃瓜(1)" to "${ICON_BASE}51chigua-real.webp",
    "红果短剧new" to "${ICON_BASE}hongguo-real.webp",
    "红果短剧（微凉修复版-弹幕+显季）11.7(1)" to "${ICON_BASE}hongguo-real.webp",
    "黄果_v18" to "${ICON_BASE}huangguo-real.webp",
    "黄果_v18 修改版" to "${ICON_BASE}huangguo-real.webp",
    "apiv161351吸瓜动态版" to "${ICON_BASE}51dasai-real.webp",
    // v1.5.13 第 2 批：本地 PY 源 19 张。
    "[影]芒果tv" to "${ICON_BASE}manggotv-real.webp",
    "_bridge" to "${ICON_BASE}media-generation-bridge-color-0-5fb88a92-55fd-4433-a55f-d31d3498431f.webp",
    "abts" to "${ICON_BASE}abts-real.webp",
    "apiv323推特app" to "${ICON_BASE}apiv323tuiteapp-real.webp",
    "appfei" to "${ICON_BASE}media-generation-appfei-color-0-77d0b5c0-2839-4ffe-8ac4-8cd262f966ec.webp",
    "appfox" to "${ICON_BASE}media-generation-appfox-color-0-4ee4a87c-3c64-4232-84fd-15137bfd9ed0.webp",
    "btsow_spider" to "${ICON_BASE}btsow-real.webp",
    "btsow_spider_poster" to "${ICON_BASE}btsow-real.webp",
    "dj舞曲" to "${ICON_BASE}media-generation-djwuqu-color-0-2e78e72e-4f75-4af0-a226-8a2e43b1516b.webp",
    "gdtv" to "${ICON_BASE}gdtv-real.webp",
    "gogogo" to "${ICON_BASE}media-generation-gogogo-color-0-f97ed4b5-2a5d-46b4-a425-497de4150eb4.webp",
    "guojian" to "${ICON_BASE}guojian-real.webp",
    "juok" to "${ICON_BASE}juok-real.webp",
    "jz" to "${ICON_BASE}jz-real.webp",
    "nfzr" to "${ICON_BASE}nfzr-real.webp",
    "oppabiz" to "${ICON_BASE}media-generation-oppabiz-color-0-c8e9cfbc-da09-49b6-85f1-12b659745933.webp",
    "pandalive" to "${ICON_BASE}pandalive-real.webp",
    "py_javguru" to "${ICON_BASE}media-generation-py-javguru-color-0-be9c2082-9052-45c7-9078-afec42f6841c.webp",
    "qkw" to "${ICON_BASE}media-generation-qkw-color-0-6effb459-456d-47d6-9685-e40d17bb8c65.webp",
    // v1.5.13 第 3 批：本地 PY 源 19 张。
    "rrmj" to "${ICON_BASE}media-generation-rrmj-color-0-551f7002-bcab-442b-a31d-bdf34dce4f80.webp",
    "subjav" to "${ICON_BASE}media-generation-subjav-color-0-9d033575-70ee-462a-8b5d-8c9f78ddc9ea.webp",
    "uaa有声" to "${ICON_BASE}media-generation-uaayousheng-color-0-4b07218a-90e1-4caf-9232-d2725ad05e58.webp",
    "xgroovy" to "${ICON_BASE}media-generation-xgroovy-color-0-6e6e1f11-0641-4487-978a-fa4cbbf0275f.webp",
    "xl01" to "${ICON_BASE}media-generation-xl01-color-0-c89f471d-34eb-4f59-b255-2b0400ebaa6e.webp",
    "youtube" to "${ICON_BASE}media-generation-youtube-color-0-976b5699-2b7d-4e48-be10-4ada17e00f39.webp",
    "暗黑蜜桃" to "${ICON_BASE}media-generation-anheimitao-color-0-4b85c996-1f0b-4d5e-8b1a-07d4281335b6.webp",
    "八零八" to "${ICON_BASE}media-generation-balingba-color-0-6f8f4371-998f-47e5-8c7a-8a0dc64b987c.webp",
    "哔哩直播" to "${ICON_BASE}bilizhibo-real.webp",
    "采集聚合" to "${ICON_BASE}media-generation-caijijuhe-color-0-226f8578-1021-4c0c-802e-a5a66462a41d.webp",
    "达达兔" to "${ICON_BASE}media-generation-dadatu-color-0-a8d5e28f-8aab-44e3-9fc6-c56ea67d34bd.webp",
    "大马猴" to "${ICON_BASE}media-generation-damahou-color-0-4e093b02-a90e-4497-8a89-46cc202c3999.webp",
    "袋鼠影视" to "${ICON_BASE}media-generation-daishuyingshi-color-0-72607da1-a36c-4a49-9ef4-9527c3d6e35d.webp",
    "电影人生" to "${ICON_BASE}media-generation-dianyingrensheng-color-0-88e759e3-a197-4c7f-a063-4b39c082d6f4.webp",
    "懂片帝ai" to "${ICON_BASE}media-generation-dongpiandi-color-0-4ab8ff61-599b-4011-8868-973e061c5887.webp",
    "抖音" to "${ICON_BASE}douyin-real.webp",
    "豆比ai" to "${ICON_BASE}media-generation-doubi-color-0-d7e0aef9-a5db-4997-8f45-b567cfbc870c.webp",
    "毒蛇" to "${ICON_BASE}media-generation-dushe-color-0-b536d47f-c328-482a-abc4-eadb6420a169.webp",
    "独播库" to "${ICON_BASE}media-generation-duboku-color-0-b9972396-759a-4230-b46e-0120ee0347d1.webp",
    // v1.5.13 第 4 批：本地 PY 源 19 张。
    "枫叶4k" to "${ICON_BASE}media-generation-fengye4k-color-0-878a095b-2943-41bb-94b1-763519d9319b.webp",
    "枫叶影院" to "${ICON_BASE}media-generation-fengyeyingyuan-color-0-90bed4b9-33c8-43eb-9aef-95d58321c454.webp",
    "枫叶影院1" to "${ICON_BASE}media-generation-fengyeyingyuan1-color-0-4c7f867f-6d00-44a9-b62a-5740ee66dee7.webp",
    "枫叶影院3" to "${ICON_BASE}media-generation-fengyeyingyuan3-color-0-d6cac11e-6970-4e0c-a335-ac809a1a7001.webp",
    "福利天堂" to "${ICON_BASE}media-generation-fulitiantang-color-0-e224df06-0c4c-4609-b744-ce932d49f293.webp",
    "高端视频" to "${ICON_BASE}media-generation-gaoduanshipin-color-0-04d92612-2fdb-48c7-bba0-642c5b101ab2.webp",
    "共青春" to "${ICON_BASE}media-generation-gongqingchun-color-0-1f52d221-cc75-41ed-a197-42d6e7859529.webp",
    "咕噜咕噜4k" to "${ICON_BASE}gulugulu4k-real.webp",
    "瓜娃子" to "${ICON_BASE}media-generation-guawazi-color-0-fd4e2f12-24a0-4585-aa69-31b2ca7e1b8a.webp",
    "瓜子" to "${ICON_BASE}media-generation-guazi-color-0-6e20e116-c2fa-4f7e-b641-46745253b6dd.webp",
    "果鉴" to "${ICON_BASE}guojian-real.webp",
    "韩国色情电影" to "${ICON_BASE}media-generation-hanguoseqingdianying-color-0-1a1fbe9c-f47f-4584-a368-c3771c321527.webp",
    "华数" to "${ICON_BASE}huashu-real.webp",
    "即看" to "${ICON_BASE}jikan-real.webp",
    "今日看料" to "${ICON_BASE}media-generation-jinrikanliao-color-0-1b4bac68-d3a9-4849-b829-b2b57495ea04.webp",
    "金牌影视" to "${ICON_BASE}media-generation-jinpaiyingshi-color-0-cbf15f3c-985e-4d36-aaa4-039345f2ad82.webp",
    "九个区" to "${ICON_BASE}media-generation-jiugequ-color-0-00db64d1-a592-4f29-8f13-6193aaa64d18.webp",
    "橘汁4k" to "${ICON_BASE}juzhi-real.webp",
    "橘汁视频" to "${ICON_BASE}juzhi-real.webp",
    // v1.5.13 第 5 批：本地 PY 源 19 张。
    "剧爸爸" to "${ICON_BASE}media-generation-jubaba-color-0-77bf3ec8-ece1-4c37-af47-bc7d13f06079.webp",
    "剧迷" to "${ICON_BASE}jumi-real.webp",
    "剧下饭" to "${ICON_BASE}juxiafan-real.webp",
    "剧下饭4k" to "${ICON_BASE}juxiafan-real.webp",
    "聚合短剧" to "${ICON_BASE}media-generation-juheduanju-color-0-9ff9019d-e8a6-4aed-b0b3-ff042446a1c1.webp",
    "聚合短剧(2)" to "${ICON_BASE}media-generation-juheduanju2-color-0-41b0ce46-5804-44c3-97b3-1371494b2939.webp",
    "聚合直播" to "${ICON_BASE}media-generation-juhezhibo-color-0-c036e906-2443-412c-bd6a-630e1c03abc2.webp",
    "咖啡直播" to "${ICON_BASE}media-generation-kafeizhibo-color-0-b522f7ca-1f49-4e1d-ac7a-425996c05dda.webp",
    "可可" to "${ICON_BASE}keke-real.webp",
    "酷我" to "${ICON_BASE}kuwo-real.webp",
    "榴莲视频" to "${ICON_BASE}media-generation-liulianshipin-color-0-40d00a21-c80a-4c0f-ba5f-e0b6fd964311.webp",
    "猫咪av" to "${ICON_BASE}media-generation-maomiav-color-0-4f2dda5f-6205-4dd8-aace-04f30c315599.webp",
    "美剧天堂" to "${ICON_BASE}meijutiantang-real.webp",
    "奈飞" to "${ICON_BASE}naifei-real.webp",
    "农民影视" to "${ICON_BASE}media-generation-nongminyingshi-color-0-e0ee0c90-a47e-4aa8-b453-0527f846e970.webp",
    "皮狗dj站" to "${ICON_BASE}pigoudjzhan-real.webp",
    "七色番" to "${ICON_BASE}media-generation-qisefan-color-0-53bf6844-2bd6-4dba-b496-bde542664d7a.webp",
    "七味[集]" to "${ICON_BASE}qiweiji-real.webp",
    "企鹅" to "${ICON_BASE}media-generation-qie-color-0-3333abdd-3c36-4b48-8e2e-22659cae125f.webp",
    // v1.5.13 第 6 批：本地 PY 源 19 张。
    "热播" to "${ICON_BASE}media-generation-rebo-color-0-5d49512d-3d0d-4695-8359-58498087dad7.webp",
    "日日撸" to "${ICON_BASE}media-generation-ririlu-color-0-46886f87-4a36-4396-91a1-28f5d521c8af.webp",
    "丧尸片[恐]" to "${ICON_BASE}media-generation-sangshipian-color-0-56040d45-aa39-46d8-8092-39b7fdb96971.webp",
    "山楂影视" to "${ICON_BASE}shanzhayingshi-real.webp",
    "搜狐" to "${ICON_BASE}souhu-real.webp",
    "糖豆" to "${ICON_BASE}tangdou-real.webp",
    "歪比巴卜" to "${ICON_BASE}media-generation-waibibabu-color-0-0c984fc0-ddb1-4907-bc63-02c356b92c4e.webp",
    "悟空影院" to "${ICON_BASE}media-generation-wukongyingyuan-color-0-3ae48c38-26c2-425e-85fd-5a95f53b6734.webp",
    "西瓜影视" to "${ICON_BASE}media-generation-xiguayingshi-color-0-2332f0c8-a83f-4784-a1c8-face5d46a549.webp",
    "稀饭动漫" to "${ICON_BASE}xifandongman-real.webp",
    "香蕉" to "${ICON_BASE}media-generation-xiangjiao-color-0-d2f621d2-8f7a-456a-a582-808a8db73761.webp",
    "小皮影院" to "${ICON_BASE}media-generation-xiaopiyingyuan-color-0-118b56f2-1419-4015-a821-0afc70dc5a55.webp",
    "新人专属" to "${ICON_BASE}media-generation-xinrenzhuanshu-color-0-3edfd560-4931-478c-a7c5-fb716dc4c280.webp",
    "熊猫秒播" to "${ICON_BASE}media-generation-xiongmaomiaobo-color-0-42b5b8c6-9b8a-46bd-91fd-34514851a734.webp",
    "央视频" to "${ICON_BASE}yangshipin-real.webp",
    "央视网" to "${ICON_BASE}yangshiwang-real.webp",
    "夜色" to "${ICON_BASE}media-generation-yese-color-0-77018a11-a022-44c6-a929-24f0f9213a21.webp",
    "影库" to "${ICON_BASE}media-generation-yingku-color-0-fdb008ec-a937-41d5-ad41-9bb34f7b904c.webp",
    "影探4k" to "${ICON_BASE}media-generation-yingtan4k-color-0-15c24738-9fdf-4b81-a17f-c2513950062d.webp",
    // v1.5.13 第 7 批（最后一批）：PY 源 8 张＋JS 源 10 张。
    "油管新闻直播" to "${ICON_BASE}youguanxinwenzhibo-real.webp",
    "源没有图标央视网" to "${ICON_BASE}yangshiwang-real.webp",
    "悦听" to "${ICON_BASE}media-generation-yueting-color-0-c695d1b6-43db-4707-a89d-093fa3fbe5ba.webp",
    "粤漫" to "${ICON_BASE}yueman-real.webp",
    "中文x直播" to "${ICON_BASE}media-generation-zhongwenxzhibo-color-0-207544b9-3495-43d3-984c-7f67d72f2acf.webp",
    "周六影库" to "${ICON_BASE}media-generation-zhouliuyingku-color-0-ccb8ad9b-5d36-477b-9ac6-0b007da065ec.webp",
    "猪猪网" to "${ICON_BASE}zhuzhuwang-real.webp",
    "资源管理" to "${ICON_BASE}media-generation-ziyuanguanli-color-0-f3698917-a121-43b0-816d-3820cc6a6d57.webp",
    "hdmoli" to "${ICON_BASE}media-generation-hdmoli-color-0-74c86810-52bf-4b00-945a-a7b7ef0d7c58.webp",
    "javbuzz[密]" to "${ICON_BASE}javbuzz-real.webp",
    "one一个.webox" to "${ICON_BASE}one-real.webp",
    "sp002" to "${ICON_BASE}sp002-real.webp",
    "百忙无果[官]" to "${ICON_BASE}baimangwuguo-real.webp",
    "短剧聚合[短]" to "${ICON_BASE}media-generation-duanjujuhe-color-0-1730adfc-0860-46a0-9e8a-fead7b88c34a.webp",
    "两个bt影视源第二版" to "${ICON_BASE}media-generation-lianggebtyingshiyuandierban-color-0-22a0023f-79e0-4df2-9e5a-6f9e07e28309.webp",
    "密][vpn]pornhub" to "${ICON_BASE}pornhub-real.webp",
    "腾讯视频" to "${ICON_BASE}tengxunshipin-real.webp",
    "央视频cat" to "${ICON_BASE}yangshipin-real.webp",
)

/** 按 key/name（不区分大小写）查内置图标表。 */
fun builtinSiteIconUrl(key: String, name: String): String? {
    BUILTIN_ICONS[key.trim().lowercase()]?.let { return it }
    val n = name.trim().lowercase()
    if (n.isNotBlank()) BUILTIN_ICONS[n]?.let { return it }
    return null
}

/** ext 是否看起来像图片 URL（纯字符串判断，不做网络请求）。 */
fun extLooksLikeImageUrl(ext: String): Boolean {
    val e = ext.trim()
    if (e.isEmpty()) return false
    val lower = e.lowercase()
    // 必须是 http(s) URL；排除 data URI、本地路径、纯配置串
    if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
    // JSON/配置串特征一律排除（spider 下载后的 ext 就是文件内容）
    if (e.contains("{") || e.contains("}") || e.contains(" ")) return false
    // 去掉 query/fragment，按 path 判断
    val path = lower.substringBefore("?").substringBefore("#")
    if (path.isBlank()) return false
    val lastSeg = path.substringAfterLast("/")
    val suffix = lastSeg.substringAfterLast(".", "")
    // ① 后缀明确是图片 → 认
    if (suffix in IMAGE_SUFFIXES && suffix != lastSeg) return true
    // ② 后缀不明（如 Douban 的 /file/images/bwc/2026041418124）：
    //     只有路径含图片目录特征才认，避免 CMS 配置串误判
    if (suffix == lastSeg || suffix.isBlank()) {
        return IMAGE_PATH_HINTS.any { hint -> path.contains(hint) }
    }
    // ③ 有后缀但不是图片（.js/.py/.json/.txt/.m3u8…）→ 不认
    return false
}

/**
 * 从 http(s) URL 里取 host（去端口、去路径/参数），非 URL 返回 null。
 * 供订阅站源（api 是接口 URL）与本地规则（文件头里的 host/首个 URL）取站点域用。
 * v0.218.0（S32）：注释早说去端口，实现却没剥——现在补上；IPv6
 * 地址形如 [::1]:8080，括号内冒号不是端口分隔符，按括号处理。
 */
fun hostFromUrl(url: String): String? {
    val u = url.trim()
    if (!u.startsWith("http://") && !u.startsWith("https://")) return null
    val authority = u.substringAfter("://").substringBefore("/").substringBefore("?").substringBefore("#")
    val host = if (authority.startsWith("[")) {
        authority.substringBefore("]")
            .let { if (it.length > 1) "$it]" else it }
    } else {
        authority.substringBefore(":")
    }
    return host.ifBlank { null }
}

/**
 * v0.140.0：站点 favicon（图标第四级）。
 * 直接取站点根目录的 favicon.ico，不走第三方图标服务（避免无图标站点被
 * 通用占位图盖住首字）。Coil 解不了真 ICO 格式时加载失败，调用方
 * 的首字底层自然露出，不崩。
 */
fun faviconUrlForHost(host: String): String? {
    val h = host.trim().lowercase().substringBefore(":").substringBefore("/").substringBefore(" ")
    if (h.isEmpty()) return null
    return "https://$h/favicon.ico"
}

/**
 * v0.183.0：站点图标高清候选链（只走站点自己，不走第三方图标服务）。
 * 根因：favicon.ico 通常只有 16x16 / 32x32，放大到 44dp 卡片上必然模糊；
 * 很多站点根目录同时有 180x180 的 apple-touch-icon 和 192 的 favicon，
 * 先试高清的，加载失败再逐级降，最后才落到 favicon.ico，实在没有才回首字。
 * 顺序只留 5 个：试太多会给 130 个源的弹窗刷一堆 404 请求。
 */
fun hdIconCandidatesForHost(host: String): List<String> {
    val h = host.trim().lowercase().substringBefore(":").substringBefore("/").substringBefore(" ")
    if (h.isEmpty()) return emptyList()
    // v0.188.0：只补最常见的两档，不无节制加候选。
    return listOf(
        "https://$h/apple-touch-icon.png",
        "https://$h/apple-touch-icon-precomposed.png",
        "https://$h/android-chrome-192x192.png",
        "https://$h/favicon-192.png",
        "https://$h/favicon.ico",
    )
}

/**
 * 站源 logo 三级 fallback：
 * ① ext 是图片 URL → 直接用；
 * ② 内置图标表按 key/name 匹配；
 * ③ 返回 null，调用方兜底画首字色块 + 主题渐变。
 * v0.140.0 补充④（调用方做，不进本函数）：站点 host 的 favicon.ico。
 */
fun siteLogoUrl(key: String, name: String, ext: String?): String? {
    if (!ext.isNullOrBlank() && extLooksLikeImageUrl(ext)) return ext.trim()
    builtinSiteIconUrl(key, name)?.let { return it }
    return null
}
