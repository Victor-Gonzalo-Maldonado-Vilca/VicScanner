package com.unsa.vicscanner

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.unsa.vicscanner.data.Images
import com.unsa.vicscanner.ui.theme.Night
import com.unsa.vicscanner.ui.theme.Veil
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun Photo(file: File, maxDim: Int, description: String?, scale: ContentScale, modifier: Modifier = Modifier) {
    val bitmap by produceState<Bitmap?>(null, file, maxDim) {
        value = withContext(Dispatchers.IO) { runCatching { Images.decode(file, maxDim) }.getOrNull() }
    }
    bitmap?.let { Image(it.asImageBitmap(), description, modifier.fillMaxSize(), contentScale = scale) }
}

/** Miniaturas de las fotos tomadas; al tocar una se abre [PhotoReview]. */
@Composable
fun PhotoStrip(photos: List<File>, enabled: Boolean, onOpen: (Int) -> Unit) {
    val list = rememberLazyListState()
    LaunchedEffect(photos.size) { if (photos.isNotEmpty()) list.animateScrollToItem(photos.lastIndex) }
    LazyRow(
        state = list,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        itemsIndexed(photos, key = { _, file -> file.name }) { index, file ->
            Box(
                Modifier
                    .size(width = 56.dp, height = 74.dp)
                    .clip(CardShape)
                    .background(Veil)
                    .border(2.dp, Color.White, CardShape)
                    .testTag("foto_${index + 1}")
                    .clickable(enabled = enabled, onClickLabel = "Ver foto") { onOpen(index) },
            ) {
                Photo(file, 200, "Foto ${index + 1}", ContentScale.Crop)
                NumberBadge("${index + 1}", Modifier.align(Alignment.BottomEnd).padding(4.dp))
            }
        }
    }
}

/** Las fotos tomadas, en grande: se deslizan para revisarlas y se puede quitar la que salió mal. */
@Composable
fun PhotoReview(photos: List<File>, start: Int, onRemove: (File) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val pager = rememberPagerState(initialPage = start) { photos.size }
    val current = pager.currentPage.coerceIn(0, photos.lastIndex.coerceAtLeast(0))
    Column(
        Modifier.fillMaxSize().background(Night),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().padding(8.dp)) {
            IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, "Volver a la cámara", tint = Color.White) }
            Text("Foto ${current + 1} de ${photos.size}", color = Color.White, modifier = Modifier.align(Alignment.Center))
        }
        HorizontalPager(
            state = pager,
            key = { photos.getOrNull(it)?.name ?: it },
            pageSpacing = 16.dp,
            contentPadding = PaddingValues(horizontal = 16.dp),
            modifier = Modifier.weight(1f).testTag("revisar_fotos"),
        ) { index ->
            Box(Modifier.fillMaxSize()) {
                photos.getOrNull(index)?.let { Photo(it, 1600, "Foto ${index + 1}", ContentScale.Fit) }
            }
        }
        PrimaryButton(
            "Quitar esta foto",
            onClick = { photos.getOrNull(current)?.let(onRemove) },
            icon = Icons.Outlined.Delete,
            container = MaterialTheme.colorScheme.errorContainer,
            content = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
    }
}
