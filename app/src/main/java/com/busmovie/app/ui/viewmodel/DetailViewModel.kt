package com.busmovie.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.busmovie.app.core.data.repository.MovieRepository
import com.busmovie.app.core.model.MovieDetail
import com.busmovie.app.core.model.WatchProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DetailUiState(
    val isLoading: Boolean = true,
    val movie: MovieDetail? = null,
    val selectedServerIndex: Int = 0,
    val errorMessage: String? = null
)

class DetailViewModel(
    private val movieSlug: String,
    private val repository: MovieRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DetailUiState())
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    val isFavorite: StateFlow<Boolean> = repository.observeIsFavorite(movieSlug)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val watchProgress: StateFlow<WatchProgress?> = repository.observeWatchProgress(movieSlug)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val res = repository.getMovieDetail(movieSlug)
            res.fold(
                onSuccess = { detail ->
                    val saved = repository.getWatchProgress(movieSlug)
                    val initialServerIdx = if (saved != null) {
                        detail.servers.indexOfFirst { it.serverName == saved.serverName }
                            .takeIf { it >= 0 } ?: 0
                    } else 0
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            movie = detail,
                            selectedServerIndex = initialServerIdx,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.localizedMessage ?: "Không thể tải chi tiết phim"
                        )
                    }
                }
            )
        }
    }

    fun selectServer(index: Int) {
        _uiState.update { it.copy(selectedServerIndex = index) }
    }

    fun toggleFavorite() {
        val movie = _uiState.value.movie ?: return
        viewModelScope.launch {
            repository.setFavorite(movie, !isFavorite.value)
        }
    }

    class Factory(
        private val movieSlug: String,
        private val repository: MovieRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            DetailViewModel(movieSlug, repository) as T
    }
}
