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
    "51吃瓜" to "${ICON_BASE}media-generation-51chigua-color-0-77ab59a9-1753-46fc-b815-e0ccae76231b.webp",
    "红果短剧" to "${ICON_BASE}media-generation-hongguo-color-0-e6ea92ad-b166-4ca5-a913-d10507cc1027.webp",
    "哔哩哔哩" to "${ICON_BASE}media-generation-bilibili-color-0-7dd4a56f-b0cf-4c6d-87f8-831f9a824223.webp",
    "帝果" to "${ICON_BASE}media-generation-diguo-color-0-617ab507-1ee7-49ad-9217-c0d78d7782ad.webp",
    "黑料不打烊" to "${ICON_BASE}media-generation-heiliao-color-0-c259e229-7748-49ce-a386-d1bfe9de9d46.webp",
    "好色tv" to "${ICON_BASE}media-generation-haose-color-0-9781c673-8405-4118-b331-d93f42976784.webp",
    "黄豆" to "${ICON_BASE}media-generation-huangdou-color-0-b2da19bb-d30a-4c38-994e-67ced8b3024a.webp",
    "黄果短剧" to "${ICON_BASE}media-generation-huangguo-color-0-2f281c46-685c-457d-a1f9-16ab2d627a65.webp",
    "三级片资源" to "${ICON_BASE}media-generation-sanji-color-0-6211e046-adf5-4904-8004-6a5f23e38caa.webp",
    "野果" to "${ICON_BASE}media-generation-yeguo-color-0-d7136358-39e0-4f07-b8cf-3cb53f12e394.webp",
    "肉视频" to "${ICON_BASE}media-generation-roushipin-color-0-42278d76-9995-41fc-8456-8af9024f2107.webp",
    "蜜桃影视" to "${ICON_BASE}media-generation-mitao-color-0-f3d92f35-7c54-481f-a615-c44d19157172.webp",
    "missav" to "${ICON_BASE}media-generation-missav-color-0-df8ea431-c2ed-48a9-be5c-d21cb7607774.webp",
    "jable" to "${ICON_BASE}media-generation-jable-color-0-941524bd-e444-4aa2-83a5-a57965e0c983.webp",
    "lissav" to "${ICON_BASE}media-generation-lissav-color-0-fa34a7a8-ba02-4548-b782-667352b7308d.webp",
    "hanime1" to "${ICON_BASE}media-generation-hanime1-color-0-ba23f6f2-2819-4035-9c5b-991636eb99d7.webp",
    "lissav国际版" to "${ICON_BASE}media-generation-lissav-intl-color-0-c1711cda-b82d-43b5-86c9-5b14f5f339a0.webp",
    "missav第二版" to "${ICON_BASE}media-generation-missav2-color-0-f3497cea-a45a-4fcd-a9b0-06e3903f83a6.webp",
    "剧末" to "${ICON_BASE}media-generation-jumo-color-0-be4a2784-c558-456a-a206-d97dd9717d76.webp",
    // v1.5.13 第 1 批：本地 PY 源 19 张（按文件基名小写建 key）。
    "1山楂影视" to "${ICON_BASE}media-generation-1shanzha-color-0-b890d091-ca01-4592-abcf-2228887508ea.webp",
    "4k 片单" to "${ICON_BASE}media-generation-4kpiandan-color-0-e9cedfe7-5f54-4f23-95c1-f02711b0405c.webp",
    "4kvm" to "${ICON_BASE}media-generation-4kvm-color-0-f0fda903-20f9-40c7-b4cb-5dfaa64ae698.webp",
    "4k动漫" to "${ICON_BASE}media-generation-4kdongman-color-0-ad911693-7496-4d63-934f-547de9a380fb.webp",
    "4k日本动漫" to "${ICON_BASE}media-generation-4kribendongman-color-0-1cc39d2e-c877-4b9e-8883-dfd0a70ae7ed.webp",
    "4k影视" to "${ICON_BASE}media-generation-4kyingshi-color-0-6228a4d4-6e1e-47a7-8373-36366297e62d.webp",
    "6v" to "${ICON_BASE}media-generation-6v-color-0-2eae7593-78ff-41fb-8667-6019042710c7.webp",
    "8j" to "${ICON_BASE}media-generation-8j-color-0-07fda071-282b-4e06-bd21-4548ad0ef924.webp",
    "8j_2" to "${ICON_BASE}media-generation-8j2-color-0-df7d1e56-d122-417b-ab06-dc504bb92cce.webp",
    "10源" to "${ICON_BASE}media-generation-10yuan-color-0-f67694b8-70a6-4923-a153-cb168854edad.webp",
    "51大赛" to "${ICON_BASE}media-generation-51dasai-color-0-e8be0c3b-013f-429e-ab6e-532bdf339862.webp",
    "51视频" to "${ICON_BASE}media-generation-51shipin-color-0-a906026d-955c-4242-a04d-0e51af241ef5.webp",
    "51吸瓜动态版" to "${ICON_BASE}media-generation-51xiguadongtaiban-color-0-13dbd710-fcd3-402a-8afb-44e28fc7e4a1.webp",
    "74p福利图" to "${ICON_BASE}media-generation-74pfulitu-color-0-5448f7cc-f9ad-405e-9e9a-c32b71996d8f.webp",
    "91动漫" to "${ICON_BASE}media-generation-91dongman-color-0-76c179dc-b255-4ad6-9646-9ff0bbb39ce1.webp",
    "275听书" to "${ICON_BASE}media-generation-275tingshu-color-0-bbb29c74-5fb2-463d-a8ae-e80c1b6f1312.webp",
    "[成人]蝙蝠视频" to "${ICON_BASE}media-generation-bianfushipin-color-0-0df1e610-e4f0-456b-898b-8028e1be0695.webp",
    "[伦理]x影视" to "${ICON_BASE}media-generation-xyingshi-color-0-3da463ec-aafd-4e6f-a3fc-9d81ef156a92.webp",
    "[书]喜马拉雅" to "${ICON_BASE}media-generation-ximalaya-color-0-34c62a5e-a893-4d4f-9d88-2b3d6c61389b.webp",
    // 同品牌变体复用已有图，不重画。
    "51吃瓜（1)" to "${ICON_BASE}media-generation-51chigua-color-0-77ab59a9-1753-46fc-b815-e0ccae76231b.webp",
    "51吃瓜(1)" to "${ICON_BASE}media-generation-51chigua-color-0-77ab59a9-1753-46fc-b815-e0ccae76231b.webp",
    "红果短剧new" to "${ICON_BASE}media-generation-hongguo-color-0-e6ea92ad-b166-4ca5-a913-d10507cc1027.webp",
    "红果短剧（微凉修复版-弹幕+显季）11.7(1)" to "${ICON_BASE}media-generation-hongguo-color-0-e6ea92ad-b166-4ca5-a913-d10507cc1027.webp",
    "黄果_v18" to "${ICON_BASE}media-generation-huangguo-color-0-2f281c46-685c-457d-a1f9-16ab2d627a65.webp",
    "黄果_v18 修改版" to "${ICON_BASE}media-generation-huangguo-color-0-2f281c46-685c-457d-a1f9-16ab2d627a65.webp",
    "apiv161351吸瓜动态版" to "${ICON_BASE}media-generation-51xiguadongtaiban-color-0-13dbd710-fcd3-402a-8afb-44e28fc7e4a1.webp",
    // v1.5.13 第 2 批：本地 PY 源 19 张。
    "[影]芒果tv" to "${ICON_BASE}media-generation-manggotv-color-0-3a79f7e5-286d-48a3-b1e1-c9e17b113c2c.webp",
    "_bridge" to "${ICON_BASE}media-generation-bridge-color-0-5fb88a92-55fd-4433-a55f-d31d3498431f.webp",
    "abts" to "${ICON_BASE}media-generation-abts-color-0-8d4f6509-4bad-431d-83ea-25bbbe46153a.webp",
    "apiv323推特app" to "${ICON_BASE}media-generation-apiv323tuiteapp-color-0-48181810-7d71-470c-b385-f810e89eb095.webp",
    "appfei" to "${ICON_BASE}media-generation-appfei-color-0-77d0b5c0-2839-4ffe-8ac4-8cd262f966ec.webp",
    "appfox" to "${ICON_BASE}media-generation-appfox-color-0-4ee4a87c-3c64-4232-84fd-15137bfd9ed0.webp",
    "btsow_spider" to "${ICON_BASE}media-generation-btsow-spider-color-0-c2515f97-ea88-4550-a72d-35c823f11e7c.webp",
    "btsow_spider_poster" to "${ICON_BASE}media-generation-btsow-spider-poster-color-0-754766fe-ec42-45b0-a585-07d4a8e3cfa3.webp",
    "dj舞曲" to "${ICON_BASE}media-generation-djwuqu-color-0-2e78e72e-4f75-4af0-a226-8a2e43b1516b.webp",
    "gdtv" to "${ICON_BASE}media-generation-gdtv-color-0-d5c40d0f-3104-42eb-be28-bb942b777ecc.webp",
    "gogogo" to "${ICON_BASE}media-generation-gogogo-color-0-f97ed4b5-2a5d-46b4-a425-497de4150eb4.webp",
    "guojian" to "${ICON_BASE}media-generation-guojian-color-0-01674c8e-6179-4a7d-adeb-0b14f200efd3.webp",
    "juok" to "${ICON_BASE}media-generation-juok-color-0-64e5e378-0bd1-4ff5-9a9a-18a875a7d623.webp",
    "jz" to "${ICON_BASE}media-generation-jz-color-0-86b3e94d-85a5-4fcb-8e94-ab5e7d2d5e28.webp",
    "nfzr" to "${ICON_BASE}media-generation-nfzr-color-0-5db67f97-0c17-4085-a034-47b38b6cb325.webp",
    "oppabiz" to "${ICON_BASE}media-generation-oppabiz-color-0-c8e9cfbc-da09-49b6-85f1-12b659745933.webp",
    "pandalive" to "${ICON_BASE}media-generation-pandalive-color-0-f34fff1f-1413-4f52-b772-a4bfd2078732.webp",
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
    "哔哩直播" to "${ICON_BASE}media-generation-bilizhibo-color-0-7b8450bf-29c3-49e4-9961-3b6b9448796d.webp",
    "采集聚合" to "${ICON_BASE}media-generation-caijijuhe-color-0-226f8578-1021-4c0c-802e-a5a66462a41d.webp",
    "达达兔" to "${ICON_BASE}media-generation-dadatu-color-0-a8d5e28f-8aab-44e3-9fc6-c56ea67d34bd.webp",
    "大马猴" to "${ICON_BASE}media-generation-damahou-color-0-4e093b02-a90e-4497-8a89-46cc202c3999.webp",
    "袋鼠影视" to "${ICON_BASE}media-generation-daishuyingshi-color-0-72607da1-a36c-4a49-9ef4-9527c3d6e35d.webp",
    "电影人生" to "${ICON_BASE}media-generation-dianyingrensheng-color-0-88e759e3-a197-4c7f-a063-4b39c082d6f4.webp",
    "懂片帝ai" to "${ICON_BASE}media-generation-dongpiandi-color-0-4ab8ff61-599b-4011-8868-973e061c5887.webp",
    "抖音" to "${ICON_BASE}media-generation-douyin-color-0-7b926b3b-9ed8-4990-a582-7c9fe6129c05.webp",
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
    "咕噜咕噜4k" to "${ICON_BASE}media-generation-gulugulu4k-color-0-de2ff8fb-3f2f-453b-84db-448b79aafd60.webp",
    "瓜娃子" to "${ICON_BASE}media-generation-guawazi-color-0-fd4e2f12-24a0-4585-aa69-31b2ca7e1b8a.webp",
    "瓜子" to "${ICON_BASE}media-generation-guazi-color-0-6e20e116-c2fa-4f7e-b641-46745253b6dd.webp",
    "果鉴" to "${ICON_BASE}media-generation-guojian-color-0-e347cb97-16e5-423d-9fa2-edf90651b15b.webp",
    "韩国色情电影" to "${ICON_BASE}media-generation-hanguoseqingdianying-color-0-1a1fbe9c-f47f-4584-a368-c3771c321527.webp",
    "华数" to "${ICON_BASE}media-generation-huashu-color-0-60b2c66e-86b9-4b7d-9c54-3db889ba0eea.webp",
    "即看" to "${ICON_BASE}media-generation-jikan-color-0-8883581d-11fb-48a8-8c6f-1cc8458f10ab.webp",
    "今日看料" to "${ICON_BASE}media-generation-jinrikanliao-color-0-1b4bac68-d3a9-4849-b829-b2b57495ea04.webp",
    "金牌影视" to "${ICON_BASE}media-generation-jinpaiyingshi-color-0-cbf15f3c-985e-4d36-aaa4-039345f2ad82.webp",
    "九个区" to "${ICON_BASE}media-generation-jiugequ-color-0-00db64d1-a592-4f29-8f13-6193aaa64d18.webp",
    "橘汁4k" to "${ICON_BASE}media-generation-juzhi4k-color-0-d662077b-7f5f-4a09-b927-fb3fec855e40.webp",
    "橘汁视频" to "${ICON_BASE}media-generation-jujishipin-color-0-057adf07-ba20-45d1-809f-7acae8dbce04.webp",
    // v1.5.13 第 5 批：本地 PY 源 19 张。
    "剧爸爸" to "${ICON_BASE}media-generation-jubaba-color-0-77bf3ec8-ece1-4c37-af47-bc7d13f06079.webp",
    "剧迷" to "${ICON_BASE}media-generation-jumi-color-0-c81f7d18-1dbf-44c4-9c12-7b351800fe98.webp",
    "剧下饭" to "${ICON_BASE}media-generation-juxiafan-color-0-01ea9fc3-8bd9-43d1-8e48-8cc6759d3d0a.webp",
    "剧下饭4k" to "${ICON_BASE}media-generation-juxiafan4k-color-0-7454fcca-3791-455f-860d-dc39ce3efb2d.webp",
    "聚合短剧" to "${ICON_BASE}media-generation-juheduanju-color-0-9ff9019d-e8a6-4aed-b0b3-ff042446a1c1.webp",
    "聚合短剧(2)" to "${ICON_BASE}media-generation-juheduanju2-color-0-41b0ce46-5804-44c3-97b3-1371494b2939.webp",
    "聚合直播" to "${ICON_BASE}media-generation-juhezhibo-color-0-c036e906-2443-412c-bd6a-630e1c03abc2.webp",
    "咖啡直播" to "${ICON_BASE}media-generation-kafeizhibo-color-0-b522f7ca-1f49-4e1d-ac7a-425996c05dda.webp",
    "可可" to "${ICON_BASE}media-generation-keke-color-0-a57afddd-7016-481e-b2b6-bd770e549ce2.webp",
    "酷我" to "${ICON_BASE}media-generation-kuwo-color-0-de50d520-240b-4c67-a7d3-f9db454f06cc.webp",
    "榴莲视频" to "${ICON_BASE}media-generation-liulianshipin-color-0-40d00a21-c80a-4c0f-ba5f-e0b6fd964311.webp",
    "猫咪av" to "${ICON_BASE}media-generation-maomiav-color-0-4f2dda5f-6205-4dd8-aace-04f30c315599.webp",
    "美剧天堂" to "${ICON_BASE}media-generation-meijutiantang-color-0-217acce4-a5e3-4f4f-8d4b-6dc86e54312d.webp",
    "奈飞" to "${ICON_BASE}media-generation-naifei-color-0-f1332eeb-438d-41c3-8788-aeb155f2517f.webp",
    "农民影视" to "${ICON_BASE}media-generation-nongminyingshi-color-0-e0ee0c90-a47e-4aa8-b453-0527f846e970.webp",
    "皮狗dj站" to "${ICON_BASE}media-generation-pigoudjzhan-color-0-b1535399-9099-4a03-b0d1-31eff52b8622.webp",
    "七色番" to "${ICON_BASE}media-generation-qisefan-color-0-53bf6844-2bd6-4dba-b496-bde542664d7a.webp",
    "七味[集]" to "${ICON_BASE}media-generation-qiweiji-color-0-4a050f3e-904a-406e-81e7-4eead3c7e388.webp",
    "企鹅" to "${ICON_BASE}media-generation-qie-color-0-3333abdd-3c36-4b48-8e2e-22659cae125f.webp",
    // v1.5.13 第 6 批：本地 PY 源 19 张。
    "热播" to "${ICON_BASE}media-generation-rebo-color-0-5d49512d-3d0d-4695-8359-58498087dad7.webp",
    "日日撸" to "${ICON_BASE}media-generation-ririlu-color-0-46886f87-4a36-4396-91a1-28f5d521c8af.webp",
    "丧尸片[恐]" to "${ICON_BASE}media-generation-sangshipian-color-0-56040d45-aa39-46d8-8092-39b7fdb96971.webp",
    "山楂影视" to "${ICON_BASE}media-generation-shanzhayingshi-color-0-8d78d816-90cb-4763-9c47-ecd2c1cfc442.webp",
    "搜狐" to "${ICON_BASE}media-generation-souhu-color-0-b60edb22-2840-4d5a-847d-60a8399321ac.webp",
    "糖豆" to "${ICON_BASE}media-generation-tangdou-color-0-8aa18ef8-94b1-4082-a864-59c1171283f3.webp",
    "歪比巴卜" to "${ICON_BASE}media-generation-waibibabu-color-0-0c984fc0-ddb1-4907-bc63-02c356b92c4e.webp",
    "悟空影院" to "${ICON_BASE}media-generation-wukongyingyuan-color-0-3ae48c38-26c2-425e-85fd-5a95f53b6734.webp",
    "西瓜影视" to "${ICON_BASE}media-generation-xiguayingshi-color-0-2332f0c8-a83f-4784-a1c8-face5d46a549.webp",
    "稀饭动漫" to "${ICON_BASE}media-generation-xifandongman-color-0-c855e1ed-51c1-4ec3-94e3-6d21fcf0c157.webp",
    "香蕉" to "${ICON_BASE}media-generation-xiangjiao-color-0-d2f621d2-8f7a-456a-a582-808a8db73761.webp",
    "小皮影院" to "${ICON_BASE}media-generation-xiaopiyingyuan-color-0-118b56f2-1419-4015-a821-0afc70dc5a55.webp",
    "新人专属" to "${ICON_BASE}media-generation-xinrenzhuanshu-color-0-3edfd560-4931-478c-a7c5-fb716dc4c280.webp",
    "熊猫秒播" to "${ICON_BASE}media-generation-xiongmaomiaobo-color-0-42b5b8c6-9b8a-46bd-91fd-34514851a734.webp",
    "央视频" to "${ICON_BASE}media-generation-yangshipin-color-0-09a642ef-549c-4ea3-9422-5e031d53d3dc.webp",
    "央视网" to "${ICON_BASE}media-generation-yangshiwang-color-0-0abbef28-0548-4639-9382-f0973956edea.webp",
    "夜色" to "${ICON_BASE}media-generation-yese-color-0-77018a11-a022-44c6-a929-24f0f9213a21.webp",
    "影库" to "${ICON_BASE}media-generation-yingku-color-0-fdb008ec-a937-41d5-ad41-9bb34f7b904c.webp",
    "影探4k" to "${ICON_BASE}media-generation-yingtan4k-color-0-15c24738-9fdf-4b81-a17f-c2513950062d.webp",
    // v1.5.13 第 7 批（最后一批）：PY 源 8 张＋JS 源 10 张。
    "油管新闻直播" to "${ICON_BASE}media-generation-youguanxinwenzhibo-color-0-6080cf17-b079-45e6-95a1-3ed1ecb46ba7.webp",
    "源没有图标央视网" to "${ICON_BASE}media-generation-yuanmeiyoutubiaoyangshiwang-color-0-4bea7364-96f8-4ea2-bbef-e7925eb7fc39.webp",
    "悦听" to "${ICON_BASE}media-generation-yueting-color-0-c695d1b6-43db-4707-a89d-093fa3fbe5ba.webp",
    "粤漫" to "${ICON_BASE}media-generation-yueman-color-0-5a3b0be0-09d3-4855-bb67-718238b0bf86.webp",
    "中文x直播" to "${ICON_BASE}media-generation-zhongwenxzhibo-color-0-207544b9-3495-43d3-984c-7f67d72f2acf.webp",
    "周六影库" to "${ICON_BASE}media-generation-zhouliuyingku-color-0-ccb8ad9b-5d36-477b-9ac6-0b007da065ec.webp",
    "猪猪网" to "${ICON_BASE}media-generation-zhuzhuwang-color-0-1b45cf97-5ce0-4048-baed-a283d7646e4f.webp",
    "资源管理" to "${ICON_BASE}media-generation-ziyuanguanli-color-0-f3698917-a121-43b0-816d-3820cc6a6d57.webp",
    "hdmoli" to "${ICON_BASE}media-generation-hdmoli-color-0-74c86810-52bf-4b00-945a-a7b7ef0d7c58.webp",
    "javbuzz[密]" to "${ICON_BASE}media-generation-javbuzz-color-0-dd3d546b-0132-494a-9a9d-083a8bcbff54.webp",
    "one一个.webox" to "${ICON_BASE}media-generation-oneyigewebox-color-0-7a795892-7ca0-4446-9f34-2ff6d931f246.webp",
    "sp002" to "${ICON_BASE}media-generation-sp002-color-0-1bc698cf-8b39-4deb-81be-fa73140b32ec.webp",
    "百忙无果[官]" to "${ICON_BASE}media-generation-baimangwuguo-color-0-7398f1bf-9bac-4453-b829-e3dd73eb7964.webp",
    "短剧聚合[短]" to "${ICON_BASE}media-generation-duanjujuhe-color-0-1730adfc-0860-46a0-9e8a-fead7b88c34a.webp",
    "两个bt影视源第二版" to "${ICON_BASE}media-generation-lianggebtyingshiyuandierban-color-0-22a0023f-79e0-4df2-9e5a-6f9e07e28309.webp",
    "密][vpn]pornhub" to "${ICON_BASE}media-generation-mipornhub-color-0-29758a89-aedc-4d4d-b6e8-3e3c105aba16.webp",
    "腾讯视频" to "${ICON_BASE}media-generation-tengxunshipin-color-0-06b8ed74-e66a-430c-ab1e-55295d77ab66.webp",
    "央视频cat" to "${ICON_BASE}media-generation-yangshipincat-color-0-79fd1c67-595c-4e5b-8b78-135083914909.webp",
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
