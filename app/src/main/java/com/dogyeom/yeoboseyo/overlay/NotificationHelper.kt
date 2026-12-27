package com.dogyeom.yeoboseyo.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.dogyeom.yeoboseyo.MainActivity
import com.dogyeom.yeoboseyo.R

/**
 * 플로팅 버블이 켜져 있는 동안의 상시 알림.
 * v1.5.0: **혼자 산책 모드 빠른 토글** — 알림 액션 `산책 켜기` / `산책 끄기`(ACTION_TOGGLE_ROAM) 1개 추가.
 */
object NotificationHelper {

    const val CHANNEL_ID = "yeoboseyo_floating"
    const val NOTIF_ID = 1001

    /** v1.5.0 알림 액션 문구 — 산책 OFF 면 "산책 켜기", ON 이면 "산책 끄기". */
    const val ACTION_ROAM_ON = "산책 켜기"
    const val ACTION_ROAM_OFF = "산책 끄기"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    /** 산책 버튼 라벨 — 상태에 따라 `산책 켜기` / `산책 끄기`. */
    fun roamActionLabel(roamEnabled: Boolean): String = if (roamEnabled) ACTION_ROAM_OFF else ACTION_ROAM_ON

    fun build(context: Context, roamEnabled: Boolean = false): Notification {
        ensureChannel(context)
        val open = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val openPi = PendingIntent.getActivity(
            context, 1, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        // v1.5.0: 혼자 산책 모드 빠른 토글 — 즉시 spiderIdleRoamEnabled 를 뒤집는다
        val toggleRoam = Intent(context, FloatingBubbleService::class.java)
            .setAction(FloatingBubbleService.ACTION_TOGGLE_ROAM)
        val toggleRoamPi = PendingIntent.getService(
            context, 3, toggleRoam,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = Intent(context, FloatingBubbleService::class.java).setAction(FloatingBubbleService.ACTION_STOP)
        val stopPi = PendingIntent.getService(
            context, 2, stop,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = if (roamEnabled) {
            "타란툴라가 거미줄 위를 혼자 산책 중이에요 · 알림에서 '산책 끄기'로 멈춰요"
        } else {
            context.getString(R.string.notif_text)
        }
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentTitle(context.getString(R.string.notif_title))
            .setContentText(text)
            .setContentIntent(openPi)
            .setOngoing(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, roamActionLabel(roamEnabled), toggleRoamPi)
            .addAction(0, "끄기", stopPi)
            .build()
    }
}
