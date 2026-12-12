package dev.jyotiraditya.dmt.presentation.capsule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jyotiraditya.dmt.core.common.UiText
import dev.jyotiraditya.dmt.data.repository.PlayHistoryRepository
import dev.jyotiraditya.dmt.domain.model.CapsulePeriod
import dev.jyotiraditya.dmt.domain.model.ListeningCapsule
import dev.jyotiraditya.dmt.domain.model.buildListeningCapsule
import dev.jyotiraditya.dmt.presentation.main.Notices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class CapsuleUiState(
    val period: CapsulePeriod = CapsulePeriod.MONTH,
    val capsule: ListeningCapsule =
        buildListeningCapsule(emptyList(), CapsulePeriod.MONTH, System.currentTimeMillis()),
)

/** Builds the user's 100% local listening capsule across selectable time periods. */
@HiltViewModel
class CapsuleViewModel
@Inject
constructor(
    playHistoryRepository: PlayHistoryRepository,
    private val notices: Notices,
) : ViewModel() {

    private val period = MutableStateFlow(CapsulePeriod.MONTH)

    val state: StateFlow<CapsuleUiState> =
        combine(playHistoryRepository.allHistory, period) { history, selected ->
            CapsuleUiState(
                period = selected,
                capsule =
                    buildListeningCapsule(
                        allHistory = history,
                        period = selected,
                        nowMs = System.currentTimeMillis(),
                    ),
            )
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CapsuleUiState())

    fun selectPeriod(target: CapsulePeriod) {
        period.value = target
    }

    fun notify(message: UiText) = notices.notify(message)
}
