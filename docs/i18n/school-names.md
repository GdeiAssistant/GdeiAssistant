# 学校名称

`src/main/resources/i18n/school_names.tsv` 由 Wikidata 数据生成，采用 CC0 许可。四列依次为简体中文、英文、日文、韩文，查表时将全角括号转为半角。

`GET /api/schools` 按 `Accept-Language` 返回校名。英语和日语使用表中译名，韩语缺译时使用英文，查不到学校时保留原名。香港和台湾繁体中文一律由 OpenCC 转换原名。简体中文、未指定或不支持的语言均保留原名。
