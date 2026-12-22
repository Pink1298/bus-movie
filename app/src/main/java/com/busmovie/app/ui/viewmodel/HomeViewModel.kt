package com.busmovie.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.busmovie.app.core.data.repository.MovieRepository
import com.busmovie.app.core.model.ActiveSourceInfo
import com.busmovie.app.core.model.CatalogListKind
import com.busmovie.app.core.model.FavoriteMovie
import com.busmovie.app.core.model.MovieSummary
import com.busmovie.app.core.model.WatchProgress
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope

data class HomeUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val newUpdates: List<MovieSummary> = emptyList(),
    val singleMovies: List<MovieSummary> = emptyList(),
    val seriesMovies: List<MovieSummary> = emptyList(),
    val animationMovies: List<MovieSummary> = emptyList(),
    val actionMovies: List<MovieSummary> = emptyList(),
    val koreanMovies: List<MovieSummary> = emptyList(),
    val chineseMovies: List<MovieSummary> = emptyList(),
    val westernMovies: List<MovieSummary> = emptyList(),
    val horrorMovies: List<MovieSummary> = emptyList(),
    val comedyMovies: List<MovieSummary> = emptyList()
)

class HomeViewModel(
    private val repository: MovieRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var refreshJob: Job? = null

    val continueWatching: StateFlow<List<WatchProgress>> =
        repository.observeContinueWatching(20)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favorites: StateFlow<List<FavoriteMovie>> =
        repository.observeFavorites()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeSource: StateFlow<ActiveSourceInfo> = repository.activeSource

    init {
        refresh()
        viewModelScope.launch {
            repository.sourceMode.drop(1).collect {
                refresh()
            }
        }
    }

    fun refresh() {
        repository.resetFailoverState()
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            supervisorScope {
                val newDef = async { repository.getHomeCatalog(CatalogListKind.NEW_UPDATES, page = 1) }
                val singleDef = async { repository.getHomeCatalog(CatalogListKind.SINGLE_MOVIES, page = 1) }
                val seriesDef = async { repository.getHomeCatalog(CatalogListKind.SERIES_MOVIES, page = 1) }

                val newRes = newDef.await()
                val singleRes = singleDef.await()
                val seriesRes = seriesDef.await()

                val allCoreFailed = newRes.isFailure && singleRes.isFailure && seriesRes.isFailure
                val firstError = listOf(newRes, singleRes, seriesRes)
                    .firstOrNull { it.isFailure }
                    ?.exceptionOrNull()
                    ?.localizedMessage

                _uiState.update { cur ->
                    cur.copy(
                        isLoading = false,
                        errorMessage = if (allCoreFailed) {
                            firstError ?: "Không thể tải dữ liệu phim từ máy chủ. Vui lòng thử lại hoặc đổi nguồn phim trong Cài đặt."
                        } else null,
                        newUpdates = newRes.getOrNull()?.items?.takeIf { it.isNotEmpty() } ?: cur.newUpdates,
                        singleMovies = singleRes.getOrNull()?.items?.takeIf { it.isNotEmpty() } ?: cur.singleMovies,
                        seriesMovies = seriesRes.getOrNull()?.items?.takeIf { it.isNotEmpty() } ?: cur.seriesMovies
                    )
                }

                // Progressive load of curated genre & country sections so startup stays responsive.
                val animDef = async { repository.getCategoryFeed("hoat-hinh", limit = 16) }
                val actionDef = async { repository.getCategoryFeed("hanh-dong", limit = 16) }
                val koreaDef = async { repository.getCountryFeed("han-quoc", limit = 16) }
                val chinaDef = async { repository.getCountryFeed("trung-quoc", limit = 16) }
                val westernDef = async { repository.getCountryFeed("au-my", limit = 16) }
                val horrorDef = async { repository.getCategoryFeed("kinh-di", limit = 16) }
                val comedyDef = async { repository.getCategoryFeed("hai", limit = 16) }

                _uiState.update { cur ->
                    cur.copy(
                        animationMovies = animDef.await().getOrNull()?.items ?: cur.animationMovies,
                        actionMovies = actionDef.await().getOrNull()?.items ?: cur.actionMovies,
                        koreanMovies = koreaDef.await().getOrNull()?.items ?: cur.koreanMovies,
                        chineseMovies = chinaDef.await().getOrNull()?.items ?: cur.chineseMovies,
                        westernMovies = westernDef.await().getOrNull()?.items ?: cur.westernMovies,
                        horrorMovies = horrorDef.await().getOrNull()?.items ?: cur.horrorMovies,
                        comedyMovies = comedyDef.await().getOrNull()?.items ?: cur.comedyMovies
                    )
                }
            }
        }
    }

    fun removeProgress(movieSlug: String) {
        viewModelScope.launch { repository.removeWatchProgress(movieSlug) }
    }

    fun removeFavorite(movieSlug: String) {
        viewModelScope.launch { repository.removeFavorite(movieSlug) }
    }

    class Factory(private val repository: MovieRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            HomeViewModel(repository) as T
    }
}
