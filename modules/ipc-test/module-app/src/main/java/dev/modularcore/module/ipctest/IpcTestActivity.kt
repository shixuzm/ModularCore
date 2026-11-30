package dev.modularcore.module.ipctest

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

class IpcTestActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val message = TextView(this).apply {
            text = "ModularCore IPC 通信测试模块\n\n请返回宿主应用，在本模块卡片中点击“通信测试”。\n\n宿主将通过受保护的 Binder Service 执行身份握手和 Ping/Pong 测试。"
            textSize = 18f
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
        }
        setContentView(LinearLayout(this).apply {
            gravity = Gravity.CENTER
            addView(message)
        })
    }
}
