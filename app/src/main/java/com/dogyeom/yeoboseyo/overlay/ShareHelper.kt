package com.dogyeom.yeoboseyo.overlay

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.dogyeom.yeoboseyo.core.AppTarget
import com.dogyeom.yeoboseyo.core.ClipboardAction
import com.dogyeom.yeoboseyo.core.ClipboardSink
import com.dogyeom.yeoboseyo.core.ShareOutcome
import com.dogyeom.yeoboseyo.core.SharePlanner
import com.dogyeom.yeoboseyo.core.ShareText
import com.dogyeom.yeoboseyo.data.AppRepository

/** 텍스트 공유: 최근 앱에 바로 보내기 + 시스템 공유 시트(기타). */
object ShareHelper {

    private const val REQ_CHOOSER = 4001

    fun sendIntent(text: String): Intent =
        Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, ShareText.normalize(text))
            .putExtra(Intent.EXTRA_SUBJECT, ShareText.subjectFor(text))

    private fun chooserResultPendingIntent(context: Context): PendingIntent {
        val base = Intent(context, ChooserResultReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            REQ_CHOOSER,
            base,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
    }

    /** 최근 공유한 앱 하나로 1탭 전송. 실패하면 클립보드에 복사해 두고 앱 실행 또는 클립보드 안내로 폴백. */
    fun shareToTarget(context: Context, target: AppTarget, text: String): ShareOutcome {
        val payload = ShareText.normalize(text)
        if (payload.isEmpty()) return ShareOutcome.CLIPBOARD_ONLY
        val intent = sendIntent(payload).apply {
            if (!target.className.isNullOrEmpty()) {
                component = ComponentName(target.packageName, target.className)
            } else {
                setPackage(target.packageName)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            AppRepository.init(context)
            AppRepository.touchRecent(context, target)
            ShareOutcome.SENT
        } catch (e: ActivityNotFoundException) {
            fallback(context, target, payload)
        } catch (e: SecurityException) {
            fallback(context, target, payload)
        }
    }

    private fun fallback(context: Context, target: AppTarget, text: String): ShareOutcome {
        // 인식 완료 시 자동 복사는 없으므로, 직접 전송이 실패하면 여기서 클립보드에 넣어 둔다.
        copyToClipboard(context, text)
        val launch = context.packageManager.getLaunchIntentForPackage(target.packageName)
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(launch) }
            AppRepository.init(context)
            AppRepository.touchRecent(context, target)
        }
        val outcome = SharePlanner.onDirectFailure(canLaunchPackage = launch != null)
        SharePlanner.toastFor(outcome)?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
        }
        return outcome
    }

    /** 클립보드에 복사(히스토리 카드의 1탭 복사 등). */
    fun copyToClipboard(context: Context, text: String): Boolean {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return false
        val sink = object : ClipboardSink {
            override fun copy(label: String, text: String): Boolean {
                cm.setPrimaryClip(ClipData.newPlainText(label, text))
                return true
            }
        }
        return ClipboardAction.copy(sink, text)
    }

    /** '기타': 시스템 공유 시트를 열고, 고른 앱을 ChooserResultReceiver 로 받아 최근 목록에 기억한다. */
    fun shareViaSheet(context: Context, text: String) {
        val payload = ShareText.normalize(text)
        if (payload.isEmpty()) return
        val chooser = Intent.createChooser(
            sendIntent(payload),
            "공유할 앱",
            chooserResultPendingIntent(context).intentSender
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { context.startActivity(chooser) }
    }
}
