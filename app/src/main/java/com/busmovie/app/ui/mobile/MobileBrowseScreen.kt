package com.busmovie.app.ui.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.busmovie.app.core.model.CatalogListKind
import com.busmovie.app.core.model.TaxonItem
import com.busmovie.app.ui.theme.BusMovieColors
import com.busmovie.app.ui.viewmodel.BrowseViewModel

private enum class MobilePickerKind { CATEGORY, COUNTRY, YEAR }

@Composable
fun MobileBrowseScreen(
    viewModel: BrowseViewModel,
    onMovieClick: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    var activePicker by remember { mutableStateOf<MobilePickerKind?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BusMovieColors.Background)
    ) {
        OutlinedTextField(
            value = state.filter.keyword,
            onValueChange = { viewModel.updateKeyword(it) },
            placeholder = { Text("Tìm kiếm tên phim...", color = BusMovieColors.TextSecondary) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (state.filter.keyword.isNotEmpty()) {
                    IconButton(onClick = {
                        viewModel.updateKeyword("")
                        viewModel.submitSearch()
                    }) {
                        Icon(Icons.Default.Clear, contentDescription = "Xóa")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { viewModel.submitSearch() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = BusMovieColors.BrandCyan,
                unfocusedBorderColor = BusMovieColors.Outline,
                focusedContainerColor = BusMovieColors.Surface,
                unfocusedContainerColor = BusMovieColors.Surface,
                focusedTextColor = BusMovieColors.TextPrimary,
                unfocusedTextColor = BusMovieColors.TextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CatalogListKind.entries.forEach { kind ->
                val selected = state.filter.categorySlug == null &&
                    state.filter.countrySlug == null &&
                    state.filter.keyword.isBlank() &&
                    state.filter.listKind == kind
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.selectListKind(kind) },
                    label = { Text(kind.displayName) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = BusMovieColors.SurfaceElevated,
                        labelColor = BusMovieColors.TextPrimary,
                        selectedContainerColor = BusMovieColors.Primary,
                        selectedLabelColor = androidx.compose.ui.graphics.Color.White
                    )
                )
            }

            val catName = state.categories.firstOrNull { it.slug == state.filter.categorySlug }?.name
            FilterChip(
                selected = state.filter.categorySlug != null,
                onClick = {
                    viewModel.ensureTaxonsLoaded()
                    activePicker = MobilePickerKind.CATEGORY
                },
                label = { Text(catName ?: "Thể loại") },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = BusMovieColors.SurfaceElevated,
                    labelColor = BusMovieColors.TextPrimary,
                    selectedContainerColor = BusMovieColors.Primary,
                    selectedLabelColor = androidx.compose.ui.graphics.Color.White
                )
            )

            val countryName = state.countries.firstOrNull { it.slug == state.filter.countrySlug }?.name
            FilterChip(
                selected = state.filter.countrySlug != null,
                onClick = {
                    viewModel.ensureTaxonsLoaded()
                    activePicker = MobilePickerKind.COUNTRY
                },
                label = { Text(countryName ?: "Quốc gia") },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = BusMovieColors.SurfaceElevated,
                    labelColor = BusMovieColors.TextPrimary,
                    selectedContainerColor = BusMovieColors.Primary,
                    selectedLabelColor = androidx.compose.ui.graphics.Color.White
                )
            )

            FilterChip(
                selected = state.filter.year != null,
                onClick = {
                    viewModel.ensureTaxonsLoaded()
                    activePicker = MobilePickerKind.YEAR
                },
                label = { Text(state.filter.year?.toString() ?: "Năm") },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = BusMovieColors.SurfaceElevated,
                    labelColor = BusMovieColors.TextPrimary,
                    selectedContainerColor = BusMovieColors.Primary,
                    selectedLabelColor = androidx.compose.ui.graphics.Color.White
                )
            )

            if (state.filter.categorySlug != null ||
                state.filter.countrySlug != null ||
                state.filter.year != null ||
                state.filter.keyword.isNotBlank()
            ) {
                FilterChip(
                    selected = false,
                    onClick = { viewModel.clearFilters() },
                    label = { Text("Đặt lại") },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = BusMovieColors.SurfaceElevated,
                        labelColor = BusMovieColors.BrandCyan
                    )
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        when {
            state.isLoading && state.items.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = BusMovieColors.Primary)
                }
            }

            state.errorMessage != null && state.items.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Text(state.errorMessage ?: "Lỗi tải dữ liệu", color = BusMovieColors.TextPrimary)
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { viewModel.retry() },
                            colors = ButtonDefaults.buttonColors(containerColor = BusMovieColors.Primary)
                        ) {
                            Text("Thử lại")
                        }
                    }
                }
            }

            state.items.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Không có phim phù hợp", color = BusMovieColors.TextSecondary)
                }
            }

            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 112.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(state.items, key = { it.slug }) { movie ->
                        MobileMoviePosterCard(
                            movie = movie,
                            onClick = { onMovieClick(movie.slug) }
                        )
                    }

                    if (state.pagination.hasNextPage || state.isLoadingMore || state.errorMessage != null) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                when {
                                    state.isLoadingMore -> CircularProgressIndicator(color = BusMovieColors.BrandCyan)
                                    state.errorMessage != null -> Button(
                                        onClick = { viewModel.retry() },
                                        colors = ButtonDefaults.buttonColors(containerColor = BusMovieColors.Primary, contentColor = androidx.compose.ui.graphics.Color.White)
                                    ) {
                                        Text("Lỗi tải thêm — Thử lại")
                                    }
                                    state.pagination.hasNextPage -> Button(
                                        onClick = { viewModel.loadNextPage() },
                                        colors = ButtonDefaults.buttonColors(containerColor = BusMovieColors.SurfaceElevated, contentColor = BusMovieColors.TextPrimary)
                                    ) {
                                        Text("Tải thêm (Trang ${state.pagination.currentPage}/${state.pagination.totalPages})")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    activePicker?.let { kind ->
        val (title, items) = when (kind) {
            MobilePickerKind.CATEGORY -> "Chọn thể loại" to state.categories
            MobilePickerKind.COUNTRY -> "Chọn quốc gia" to state.countries
            MobilePickerKind.YEAR -> "Chọn năm phát hành" to state.years
        }
        TaxonPickerDialog(
            title = title,
            items = items,
            onClear = {
                when (kind) {
                    MobilePickerKind.CATEGORY -> viewModel.selectCategory(null)
                    MobilePickerKind.COUNTRY -> viewModel.selectCountry(null)
                    MobilePickerKind.YEAR -> viewModel.selectYear(null)
                }
                activePicker = null
            },
            onSelect = { item ->
                when (kind) {
                    MobilePickerKind.CATEGORY -> viewModel.selectCategory(item.slug)
                    MobilePickerKind.COUNTRY -> viewModel.selectCountry(item.slug)
                    MobilePickerKind.YEAR -> viewModel.selectYear(item.slug.toIntOrNull())
                }
                activePicker = null
            },
            onDismiss = { activePicker = null }
        )
    }
}

@Composable
private fun TaxonPickerDialog(
    title: String,
    items: List<TaxonItem>,
    onClear: () -> Unit,
    onSelect: (TaxonItem) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BusMovieColors.Surface,
        title = { Text(title, color = BusMovieColors.TextPrimary) },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                items(items, key = { it.slug }) { item ->
                    Text(
                        text = item.name,
                        color = BusMovieColors.TextPrimary,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(item) }
                            .padding(vertical = 10.dp, horizontal = 8.dp)
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onClear) { Text("Bỏ lọc", color = BusMovieColors.TextSecondary) }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Đóng", color = BusMovieColors.BrandCyan) }
        }
    )
}
