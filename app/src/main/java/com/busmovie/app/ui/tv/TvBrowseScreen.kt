package com.busmovie.app.ui.tv

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.busmovie.app.core.model.CatalogListKind
import com.busmovie.app.core.model.TaxonItem
import com.busmovie.app.ui.theme.BusMovieColors
import com.busmovie.app.ui.viewmodel.BrowseViewModel

private enum class TvPickerKind { CATEGORY, COUNTRY, YEAR }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvBrowseScreen(
    viewModel: BrowseViewModel,
    restoreSlug: String?,
    onMovieClick: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    var activePicker by remember { mutableStateOf<TvPickerKind?>(null) }
    var showDpadKeyboard by remember { mutableStateOf(false) }
    val restoreRequester = remember { FocusRequester() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = state.filter.keyword,
                onValueChange = { viewModel.updateKeyword(it) },
                placeholder = { Text("Nhập từ khóa tìm phim...", color = BusMovieColors.TextSecondary) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        showDpadKeyboard = false
                        viewModel.submitSearch()
                    }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BusMovieColors.FocusBorder,
                    unfocusedBorderColor = BusMovieColors.Outline,
                    focusedContainerColor = BusMovieColors.SurfaceElevated,
                    unfocusedContainerColor = BusMovieColors.Surface,
                    focusedTextColor = BusMovieColors.TextPrimary,
                    unfocusedTextColor = BusMovieColors.TextPrimary
                ),
                modifier = Modifier.weight(1f)
            )
            TvActionButton("Bàn phím remote", selected = showDpadKeyboard) {
                showDpadKeyboard = !showDpadKeyboard
            }
            TvActionButton("Tìm kiếm", selected = true) {
                showDpadKeyboard = false
                viewModel.submitSearch()
            }
        }

        if (showDpadKeyboard) {
            Spacer(Modifier.height(10.dp))
            TvDpadKeyboard(
                onKey = { ch -> viewModel.updateKeyword(state.filter.keyword + ch) },
                onBackspace = {
                    val cur = state.filter.keyword
                    if (cur.isNotEmpty()) viewModel.updateKeyword(cur.dropLast(1))
                },
                onClear = { viewModel.updateKeyword("") },
                onSearch = {
                    showDpadKeyboard = false
                    viewModel.submitSearch()
                }
            )
        }

        Spacer(Modifier.height(12.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(CatalogListKind.entries) { kind ->
                val selected = state.filter.listKind == kind
                TvActionButton(kind.displayName, selected = selected) {
                    viewModel.selectListKind(kind)
                }
            }
            item {
                val catName = state.categories.firstOrNull { it.slug == state.filter.categorySlug }?.name
                TvActionButton(catName ?: "Thể loại", selected = state.filter.categorySlug != null) {
                    viewModel.ensureTaxonsLoaded()
                    activePicker = TvPickerKind.CATEGORY
                }
            }
            item {
                val countryName = state.countries.firstOrNull { it.slug == state.filter.countrySlug }?.name
                TvActionButton(countryName ?: "Quốc gia", selected = state.filter.countrySlug != null) {
                    viewModel.ensureTaxonsLoaded()
                    activePicker = TvPickerKind.COUNTRY
                }
            }
            item {
                TvActionButton(state.filter.year?.toString() ?: "Năm", selected = state.filter.year != null) {
                    viewModel.ensureTaxonsLoaded()
                    activePicker = TvPickerKind.YEAR
                }
            }
            if (state.filter.hasActiveCriteria) {
                item {
                    TvActionButton("Đặt lại", selected = false) {
                        viewModel.clearFilters()
                    }
                }
            }
        }

        if (state.filter.hasActiveCriteria) {
            val activeParts = buildList {
                if (state.filter.listKind != CatalogListKind.NEW_UPDATES) add(state.filter.listKind.displayName)
                state.categories.firstOrNull { it.slug == state.filter.categorySlug }?.name?.let { add(it) }
                state.countries.firstOrNull { it.slug == state.filter.countrySlug }?.name?.let { add(it) }
                state.filter.year?.let { add("Năm $it") }
                state.filter.keyword.trim().takeIf { it.isNotEmpty() }?.let { add("\"$it\"") }
            }
            val countSuffix = if (!state.isLoading && state.errorMessage == null) {
                " · ${state.pagination.totalItems} phim"
            } else {
                ""
            }
            if (activeParts.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Đang lọc: ${activeParts.joinToString(" · ")}$countSuffix",
                    fontSize = 14.sp,
                    color = BusMovieColors.BrandCyan
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        when {
            state.isLoading && state.items.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = BusMovieColors.Primary)
                }
            }

            state.errorMessage != null && state.items.isEmpty() -> {
                val retryFocus = remember { FocusRequester() }
                LaunchedEffect(state.errorMessage) {
                    runCatching { retryFocus.requestFocus() }
                }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(state.errorMessage ?: "Lỗi tải danh sách", fontSize = 18.sp, color = BusMovieColors.TextPrimary)
                        TvActionButton("Thử lại", selected = true, modifier = Modifier.focusRequester(retryFocus)) { viewModel.retry() }
                    }
                }
            }

            state.items.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Không có phim phù hợp", fontSize = 18.sp, color = BusMovieColors.TextSecondary)
                }
            }

            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(state.items, key = { it.slug }) { movie ->
                        val mod = if (movie.slug == restoreSlug) {
                            Modifier.focusRequester(restoreRequester)
                        } else Modifier
                        TvMoviePosterCard(
                            movie = movie,
                            onClick = { onMovieClick(movie.slug) },
                            modifier = mod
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
                                    state.isLoadingMore -> CircularProgressIndicator(color = BusMovieColors.Primary)
                                    state.errorMessage != null -> TvActionButton("Lỗi tải thêm — Thử lại", selected = true) {
                                        viewModel.retry()
                                    }
                                    state.pagination.hasNextPage -> TvActionButton(
                                        "Tải thêm (Trang ${state.pagination.currentPage}/${state.pagination.totalPages})",
                                        selected = false
                                    ) {
                                        viewModel.loadNextPage()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(restoreSlug, state.items.size) {
        if (restoreSlug != null) {
            runCatching { restoreRequester.requestFocus() }
        }
    }

    activePicker?.let { kind ->
        val (title, items, selectedSlug) = when (kind) {
            TvPickerKind.CATEGORY -> Triple("Chọn thể loại", state.categories, state.filter.categorySlug)
            TvPickerKind.COUNTRY -> Triple("Chọn quốc gia", state.countries, state.filter.countrySlug)
            TvPickerKind.YEAR -> Triple("Chọn năm phát hành", state.years, state.filter.year?.toString())
        }
        TvTaxonPickerDialog(
            title = title,
            items = items,
            selectedSlug = selectedSlug,
            onClear = {
                when (kind) {
                    TvPickerKind.CATEGORY -> viewModel.selectCategory(null)
                    TvPickerKind.COUNTRY -> viewModel.selectCountry(null)
                    TvPickerKind.YEAR -> viewModel.selectYear(null)
                }
                activePicker = null
            },
            onSelect = { item ->
                when (kind) {
                    TvPickerKind.CATEGORY -> viewModel.selectCategory(item.slug)
                    TvPickerKind.COUNTRY -> viewModel.selectCountry(item.slug)
                    TvPickerKind.YEAR -> viewModel.selectYear(item.slug.toIntOrNull())
                }
                activePicker = null
            },
            onDismiss = { activePicker = null }
        )
    }
}

@Composable
fun TvActionButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.colors(
            containerColor = if (selected) BusMovieColors.Primary else BusMovieColors.SurfaceElevated,
            focusedContainerColor = if (selected) BusMovieColors.PrimaryHover else BusMovieColors.SurfaceFocus,
            contentColor = BusMovieColors.TextPrimary,
            focusedContentColor = BusMovieColors.TextPrimary
        ),
        border = ButtonDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, BusMovieColors.FocusBorder))
        ),
        modifier = modifier.tvTapSupport(onClick = onClick)
    ) {
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TvDpadKeyboard(
    onKey: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onSearch: () -> Unit
) {
    val keys = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789".map { it.toString() }
    Surface(
        shape = RoundedCornerShape(12.dp),
        colors = androidx.tv.material3.SurfaceDefaults.colors(containerColor = BusMovieColors.Surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                keys.forEach { k ->
                    Surface(
                        onClick = { onKey(k.lowercase()) },
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(6.dp)),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = BusMovieColors.SurfaceElevated,
                            focusedContainerColor = BusMovieColors.Primary
                        ),
                        border = ClickableSurfaceDefaults.border(
                            focusedBorder = Border(BorderStroke(2.dp, BusMovieColors.FocusBorder))
                        ),
                        modifier = Modifier.tvTapSupport { onKey(k.lowercase()) }
                    ) {
                        Text(
                            k,
                            fontSize = 14.sp,
                            color = BusMovieColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvActionButton("Khoảng trắng", selected = false) { onKey(" ") }
                TvActionButton("Xóa 1 ký tự", selected = false) { onBackspace() }
                TvActionButton("Xóa hết", selected = false) { onClear() }
                TvActionButton("Tìm ngay", selected = true) { onSearch() }
            }
        }
    }
}

@Composable
private fun TvTaxonPickerDialog(
    title: String,
    items: List<TaxonItem>,
    selectedSlug: String?,
    onClear: () -> Unit,
    onSelect: (TaxonItem) -> Unit,
    onDismiss: () -> Unit
) {
    val firstItemFocus = remember { FocusRequester() }
    val closeFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(BusMovieColors.Surface, RoundedCornerShape(14.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = BusMovieColors.TextPrimary)
            LazyColumn(
                modifier = Modifier.heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(items.size, key = { items[it].slug }) { idx ->
                    val item = items[idx]
                    val isSelected = selectedSlug != null && item.slug == selectedSlug
                    Surface(
                        onClick = { onSelect(item) },
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = if (isSelected) BusMovieColors.Primary.copy(alpha = 0.30f) else BusMovieColors.SurfaceElevated,
                            focusedContainerColor = BusMovieColors.Primary
                        ),
                        border = ClickableSurfaceDefaults.border(
                            focusedBorder = Border(BorderStroke(2.dp, BusMovieColors.FocusBorder))
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .let { if (idx == 0) it.focusRequester(firstItemFocus) else it }
                            .tvTapSupport { onSelect(item) }
                    ) {
                        Text(
                            text = if (isSelected) "✓ ${item.name}" else item.name,
                            fontSize = 16.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = BusMovieColors.TextPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvActionButton("Bỏ lọc", selected = false) { onClear() }
                TvActionButton("Đóng", selected = false, modifier = Modifier.focusRequester(closeFocus)) { onDismiss() }
            }
        }
        LaunchedEffect(items.size) {
            runCatching {
                if (items.isNotEmpty()) firstItemFocus.requestFocus() else closeFocus.requestFocus()
            }
        }
    }
}
