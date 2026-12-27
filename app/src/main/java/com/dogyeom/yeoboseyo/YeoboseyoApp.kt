package com.dogyeom.yeoboseyo

import android.app.Application
import com.dogyeom.yeoboseyo.data.AppRepository
import com.dogyeom.yeoboseyo.overlay.NotificationHelper

class YeoboseyoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppRepository.init(this)
        NotificationHelper.ensureChannel(this)
    }
}
