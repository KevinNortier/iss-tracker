package io.github.kevinnortier.isstracker.ui.tonight

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.kevinnortier.isstracker.AppContainer
import io.github.kevinnortier.isstracker.IssTrackerApp
import io.github.kevinnortier.isstracker.astro.Tonight
import io.github.kevinnortier.isstracker.astro.TonightReport
import io.github.kevinnortier.isstracker.data.settings.resolveObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.Instant

data class TonightUiState(
    val loading: Boolean = true,
    /** Why there's nothing to show (no location), if so. */
    val problem: String? = null,
    val report: TonightReport? = null,
    /** South of the equator the Moon's lit side is seen flipped. */
    val southernHemisphere: Boolean = false,
    val now: Instant = Instant.EPOCH,
)

@OptIn(ExperimentalCoroutinesApi::class)
class TonightViewModel(
    container: AppContainer,
    private val clock: Clock = Clock.systemUTC(),
) : ViewModel() {

    /** Recalculates now and then, so the night and the positions stay current while the screen is open. */
    private val refresh = flow {
        while (true) {
            emit(Unit)
            delay(REFRESH_MILLIS)
        }
    }

    val uiState: StateFlow<TonightUiState> = combine(
        container.settingsRepository.settings.map { it.resolveObserver()?.location }.distinctUntilChanged(),
        refresh,
    ) { location, _ -> location }
        .mapLatest { location ->
            val now = clock.instant()
            if (location == null) {
                TonightUiState(loading = false, problem = "Choose a location first (Settings).", now = now)
            } else {
                TonightUiState(
                    loading = false,
                    report = Tonight.report(location, now),
                    southernHemisphere = location.latitudeDeg < 0.0,
                    now = now,
                )
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TonightUiState())

    companion object {
        private const val REFRESH_MILLIS = 5 * 60_000L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as IssTrackerApp
                TonightViewModel(app.container)
            }
        }
    }
}
