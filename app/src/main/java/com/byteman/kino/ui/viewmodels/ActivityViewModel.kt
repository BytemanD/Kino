package com.byteman.kino.ui.viewmodels

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.byteman.kino.utils.findActivity

/**
 * 当前 Compose 所在 Activity 的 ViewModelStoreOwner。
 * 导航目的地默认把 ViewModel 作用域限定在各自的返回栈条目上，
 * 需要跨页面、跨 Activity 重建保留时用它。
 */
@Composable
fun rememberActivityViewModelStoreOwner(): ViewModelStoreOwner {
    val context = LocalContext.current
    return remember(context) {
        context.findActivity() as? ViewModelStoreOwner
            ?: error("当前上下文中找不到 Activity，无法获取应用级 ViewModel")
    }
}

/** Activity 级 ViewModel：切换页面、Activity 重建（转屏等）都保留 */
@Composable
inline fun <reified VM : ViewModel> activityViewModel(factory: ViewModelProvider.Factory? = null): VM =
    viewModel(viewModelStoreOwner = rememberActivityViewModelStoreOwner(), factory = factory)
