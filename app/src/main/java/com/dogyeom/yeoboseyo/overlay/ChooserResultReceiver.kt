package com.dogyeom.yeoboseyo.overlay

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import com.dogyeom.yeoboseyo.core.AppTarget
import com.dogyeom.yeoboseyo.data.AppRepository

/**
 * 시스템 공유 시트(기타)에서 사용자가 고른 앱을 받는다.
 * Intent.createChooser(shareIntent, title, pendingIntent.intentSender) 로 넘긴 PendingIntent 가
 * EXTRA_CHOSEN_COMPONENT 를 채워 이 리시버로 전달한다.
 */
class ChooserResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val component: ComponentName? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_CHOSEN_COMPONENT, ComponentName::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_CHOSEN_COMPONENT)
        }
        if (component != null) {
            AppRepository.init(context)
            AppRepository.touchRecent(context, AppTarget(component.packageName, component.className))
        }
    }
}
