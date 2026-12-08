package com.busmovie.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.busmovie.app.core.data.repository.MovieRepository
import com.busmovie.app.core.model.CatalogFilter
import com.busmovie.app.core.model.CatalogListKind
import com.busmovie.app.core.model.MovieSummary
import com.busmovie.app.core.model.PaginationInfo
import com.busmovie.app.core.model.TaxonItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BrowseUiState(
    val filter: CatalogFilter = CatalogFilter(),
    val items: List<MovieSummary> = emptyList(),
    val pagination: PaginationInfo = PaginationInfo(1, 1, 0, 20),
    val categories: List<TaxonItem> = emptyList(),
    val countries: List<TaxonItem> = emptyList(),
    val years: List<TaxonItem> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null
)

class BrowseViewModel(
    private val repository: MovieRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(BrowseUiState())
    val uiState: StateFlow<BrowseUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var taxonJob: Job? = null
    private var lastRequestedPage: Int = 1
    private var lastRequestedAppend: Boolean = false

    init {
        loadTaxons()
        loadPage(1, append = false)
    }

    fun ensureTaxonsLoaded() {
        val state = _uiState.value
        if (state.categories.isEmpty() || state.countries.isEmpty() || state.years.isEmpty()) {
            loadTaxons()
        }
    }

    private fun loadTaxons() {
        if (taxonJob?.isActive == true) return
        taxonJob = viewModelScope.launch {
            val catDef = async { repository.getCategories() }
            val ctryDef = async { repository.getCountries() }
            val yrDef = async { repository.getYears() }
            _uiState.update { cur ->
                cur.copy(
                    categories = catDef.await().getOrNull()?.takeIf { it.isNotEmpty() } ?: cur.categories,
                    countries = ctryDef.await().getOrNull()?.takeIf { it.isNotEmpty() } ?: cur.countries,
                    years = yrDef.await().getOrNull()?.takeIf { it.isNotEmpty() } ?: cur.years
                )
            }
        }
    }

    fun updateKeyword(keyword: String) {
        _uiState.update { it.copy(filter = it.filter.copy(keyword = keyword)) }
    }

    fun submitSearch() {
        loadPage(1, append = false)
    }

    fun selectListKind(kind: CatalogListKind) {
        _uiState.update {
            it.copy(
                filter = it.filter.copy(
                    listKind = kind,
                    keyword = "",
                    categorySlug = null,
                    countrySlug = null
                )
            )
        }
        loadPage(1, append = false)
    }

    fun selectCategory(slug: String?) {
        _uiState.update {
            it.copy(
                filter = it.filter.copy(
                    keyword = "",
                    categorySlug = slug,
                    countrySlug = if (slug != null) null else it.filter.countrySlug
                )
            )
        }
        loadPage(1, append = false)
    }

    fun selectCountry(slug: String?) {
        _uiState.update {
            it.copy(
                filter = it.filter.copy(
                    keyword = "",
                    countrySlug = slug,
                    categorySlug = if (slug != null) null else it.filter.categorySlug
                )
            )
        }
        loadPage(1, append = false)
    }

    fun selectYear(year: Int?) {
        _uiState.update { it.copy(filter = it.filter.copy(year = year)) }
        loadPage(1, append = false)
    }

    fun clearFilters() {
        _uiState.update { it.copy(filter = CatalogFilter()) }
        loadPage(1, append = false)
    }

    fun loadNextPage() {
        val state = _uiState.value
        if (state.isLoading || state.isLoadingMore || !state.pagination.hasNextPage) return
        loadPage(state.pagination.currentPage + 1, append = true)
    }

    fun retry() {
        ensureTaxonsLoaded()
        if (_uiState.value.items.isEmpty()) {
            loadPage(1, append = false)
        } else {
            loadPage(lastRequestedPage, append = lastRequestedAppend)
        }
    }

    private fun loadPage(page: Int, append: Boolean) {
        loadJob?.cancel()
        lastRequestedPage = page
        lastRequestedAppend = append
        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !append,
                    isLoadingMore = append,
                    errorMessage = null
                )
            }
            val result = repository.browse(_uiState.value.filter, page = page)
            result.fold(
                onSuccess = { paged ->
                    _uiState.update { current ->
                        val merged = if (append) {
                            (current.items + paged.items).distinctBy { it.slug }
                        } else {
                            paged.items
                        }
                        current.copy(
                            items = merged,
                            pagination = paged.pagination,
                            isLoading = false,
                            isLoadingMore = false,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            errorMessage = err.localizedMessage ?: "Không thể tải danh sách phim"
                        )
                    }
                }
            )
        }
    }

    class Factory(private val repository: MovieRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            BrowseViewModel(repository) as T
    }
}
