package com.cinewall.app.utils

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper

/** 从任意 Context（含 ContextWrapper）向上找到宿主 Activity。 */
tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
