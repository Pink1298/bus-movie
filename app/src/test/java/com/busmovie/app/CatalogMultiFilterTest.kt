package com.busmovie.app

import com.busmovie.app.core.data.repository.BrowseApiRoute
import com.busmovie.app.core.data.repository.CatalogQueryPlanner
import com.busmovie.app.core.model.CatalogFilter
import com.busmovie.app.core.model.CatalogListKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogMultiFilterTest {

    @Test
    fun `default CatalogFilter routes to ByListKind phim-moi-cap-nhat and hasActiveCriteria is false`() {
        val filter = CatalogFilter()
        assertFalse(filter.hasActiveCriteria)
        assertEquals(
            BrowseApiRoute.ByListKind(listPath = "phim-moi-cap-nhat", page = 1, limit = 20),
            CatalogQueryPlanner.plan(filter)
        )
    }

    @Test
    fun `combining category and country preserves both via ByCategory route`() {
        val filter = CatalogFilter(
            categorySlug = "hanh-dong",
            countrySlug = "han-quoc"
        )
        assertTrue(filter.hasActiveCriteria)
        assertEquals(
            BrowseApiRoute.ByCategory(
                categorySlug = "hanh-dong",
                countrySlug = "han-quoc",
                year = null,
                type = null,
                page = 1,
                limit = 20
            ),
            CatalogQueryPlanner.plan(filter)
        )
    }

    @Test
    fun `combining all five criteria routes through Search with category, country, year, and type`() {
        val filter = CatalogFilter(
            keyword = "  tinh yeu  ",
            listKind = CatalogListKind.SINGLE_MOVIES,
            categorySlug = "tinh-cam",
            countrySlug = "han-quoc",
            year = 2025
        )
        assertTrue(filter.hasActiveCriteria)
        assertEquals(
            BrowseApiRoute.Search(
                keyword = "tinh yeu",
                categorySlug = "tinh-cam",
                countrySlug = "han-quoc",
                year = 2025,
                type = "single",
                page = 2,
                limit = 20
            ),
            CatalogQueryPlanner.plan(filter, page = 2)
        )
    }

    @Test
    fun `combining category, country, year, and series routes through ByCategory with type series`() {
        val filter = CatalogFilter(
            listKind = CatalogListKind.SERIES_MOVIES,
            categorySlug = "chinh-kich",
            countrySlug = "trung-quoc",
            year = 2026
        )
        assertEquals(
            BrowseApiRoute.ByCategory(
                categorySlug = "chinh-kich",
                countrySlug = "trung-quoc",
                year = 2026,
                type = "series",
                page = 1,
                limit = 20
            ),
            CatalogQueryPlanner.plan(filter)
        )
    }

    @Test
    fun `combining country, year, and single without category or keyword routes through ByCountry`() {
        val filter = CatalogFilter(
            listKind = CatalogListKind.SINGLE_MOVIES,
            countrySlug = "au-my",
            year = 2024
        )
        assertEquals(
            BrowseApiRoute.ByCountry(
                countrySlug = "au-my",
                year = 2024,
                type = "single",
                page = 1,
                limit = 20
            ),
            CatalogQueryPlanner.plan(filter)
        )
    }

    @Test
    fun `year with series listKind routes through ByYear with type series`() {
        val filter = CatalogFilter(
            listKind = CatalogListKind.SERIES_MOVIES,
            year = 2025
        )
        assertTrue(filter.hasActiveCriteria)
        assertEquals(
            BrowseApiRoute.ByYear(
                year = 2025,
                type = "series",
                page = 1,
                limit = 20
            ),
            CatalogQueryPlanner.plan(filter)
        )
    }

    @Test
    fun `hasActiveCriteria returns true when any individual criterion is active`() {
        assertTrue(CatalogFilter(listKind = CatalogListKind.SINGLE_MOVIES).hasActiveCriteria)
        assertTrue(CatalogFilter(categorySlug = "hanh-dong").hasActiveCriteria)
        assertTrue(CatalogFilter(countrySlug = "nhat-ban").hasActiveCriteria)
        assertTrue(CatalogFilter(year = 2025).hasActiveCriteria)
        assertTrue(CatalogFilter(keyword = "conan").hasActiveCriteria)
    }
}
