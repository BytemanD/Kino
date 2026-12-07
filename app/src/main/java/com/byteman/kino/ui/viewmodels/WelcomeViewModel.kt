package com.byteman.kino.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.byteman.kino.repository.ConfigRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class WelcomeViewModel(val rep: ConfigRepository) : ViewModel() {
    val completeOnboarding = rep.completeOnboarding.get().stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setComplete() {
        viewModelScope.launch { rep.completeOnboarding.set(true) }
    }

    companion object {
        fun factory(configRepository: ConfigRepository) =
            viewModelFactory {
                initializer { WelcomeViewModel(configRepository) }
            }
    }
}
