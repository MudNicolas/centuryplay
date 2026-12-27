package com.airplay.streamer

internal object MediaAppNames {
    private val players = Regex(
        """(?:^|[^a-z0-9])(?:music|podcasts?|radio|spotify|youtube|bilibili|douyin|tiktok|netflix|iqiyi|youku|kuaishou|audiobooks?|player|vlc|soundcloud|tidal|plex|kugou|qqmusic|cloudmusic)(?:$|[^a-z0-9])"""
    )
    private val labels = listOf(
        "音乐", "视频", "电台", "播客", "听书", "播放器", "影视", "哔哩哔哩", "抖音", "快手", "喜马拉雅",
        "爱奇艺", "优酷", "汽水音乐", "酷狗", "酷我", "芒果TV", "网易云音乐", "小宇宙"
    )
    private val finance = listOf("银行", "信用卡", "证券", "金融", "钱包", "理财", "bank", "finance", "wallet")

    fun matches(pkg: String, label: String, mediaCategory: Boolean = false): Boolean {
        val name = "$pkg $label".lowercase()
        if (finance.any { it in name }) return false
        return mediaCategory || players.containsMatchIn(name) || labels.any { it in label }
    }

    fun listed(hidden: Boolean, added: Boolean, detected: Boolean) = !hidden && (added || detected)
}
