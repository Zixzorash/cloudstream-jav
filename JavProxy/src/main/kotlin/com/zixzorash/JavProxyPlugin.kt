package com.zixzorash

import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin
import android.content.Context

@CloudstreamPlugin
class JavProxyPlugin : Plugin() {
    override fun load(context: Context) {
        registerMainAPI(JavProxyProvider())
    }
}
