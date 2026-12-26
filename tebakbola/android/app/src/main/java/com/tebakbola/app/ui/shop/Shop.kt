package com.tebakbola.app.ui.shop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.tebakbola.app.ads.BannerAd
import com.tebakbola.app.core.Load
import com.tebakbola.app.core.reload
import com.tebakbola.app.domain.GameRepository
import com.tebakbola.app.domain.Product
import com.tebakbola.app.ui.components.FilterChips
import com.tebakbola.app.ui.components.LoadContent
import com.tebakbola.app.ui.components.PitchTitle
import com.tebakbola.app.ui.components.openLink
import com.tebakbola.app.ui.theme.ScoreStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ShopViewModel(private val game: GameRepository) : ViewModel() {
    private val _products = MutableStateFlow<Load<List<Product>>>(Load.Loading)
    val products: StateFlow<Load<List<Product>>> = _products.asStateFlow()

    fun refresh() {
        viewModelScope.launch { _products.value = reload(_products.value) { game.products() } }
    }
}

@Composable
fun ShopScreen(viewModel: ShopViewModel) {
    val products by viewModel.products.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    Column(Modifier.fillMaxSize()) {
        PitchTitle("SLW Sport Collection", "Rekomendasi Sport kit dari SuperLeagueWatch")
        LoadContent(products, viewModel::refresh, Modifier.weight(1f)) { list ->
            ShopContent(list, { openLink(context, it.affiliateUrl) }, Modifier.weight(1f))
        }
        BannerAd()
    }
}

@Composable
fun ShopContent(products: List<Product>, onBuy: (Product) -> Unit, modifier: Modifier = Modifier) {
    val categories = remember(products) { products.map { it.category }.distinct().sorted() }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val category = picked?.takeIf { it in categories }
    LazyVerticalGrid(
        GridCells.Fixed(2),
        modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Tautan mengarah ke mitra e-commerce. Pengelola dapat menerima komisi dari pembelianmu. " +
                        "Harga bisa berubah.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (products.isEmpty()) Text("Belum ada produk.")
            }
        }
        if (categories.size > 1) {
            item(span = { GridItemSpan(maxLineSpan) }) { FilterChips(categories, category) { picked = it } }
        }
        items(products.filter { category == null || it.category == category }, key = { it.id }) { product ->
            Card(shape = MaterialTheme.shapes.large) {
                AsyncImage(
                    product.imageUrl, contentDescription = null,
                    Modifier.fillMaxWidth().aspectRatio(1f), contentScale = ContentScale.Crop,
                )
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        product.title, style = MaterialTheme.typography.titleSmall,
                        minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Text(product.priceLabel, style = ScoreStyle.copy(fontSize = 24.sp, lineHeight = 28.sp))
                    Button({ onBuy(product) }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, contentPadding = PaddingValues(4.dp)) {
                        Text("Beli Sekarang", maxLines = 1)
                    }
                }
            }
        }
    }
}
