package com.example.ui.screens

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.DarkAiRepository
import com.example.ai.FREE_IMAGE_MODEL_ID
import com.example.model.ImageAspectOption
import com.example.model.ImageGenEngine
import com.example.ui.GeneratedImageItem
import com.example.ui.ImageGenUiState
import com.example.ui.ImageStudioState
import com.example.ui.theme.AbyssalCyan
import com.example.ui.theme.AmethystBright
import com.example.ui.theme.AmethystContainer
import com.example.ui.theme.AmethystGlow
import com.example.ui.theme.AmethystPrimary
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonSecondary
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.ObsidianVoid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val PROMPT_SUGGESTIONS = listOf(
    "Castelo gótico roxo sob lua cheia",
    "Orbe neural cyberpunk obsidiana",
    "Dragão de ametista em névoa escura",
    "Sala executiva futurista em néon"
)

@Composable
fun ImageGenScreen(
    state: ImageStudioState,
    onPromptChange: (String) -> Unit,
    onSelectAspect: (ImageAspectOption) -> Unit,
    onSelectEngine: (ImageGenEngine) -> Unit,
    onReferenceImagePicked: (Bitmap?) -> Unit,
    onGenerateClick: () -> Unit,
    onSelectRecent: (GeneratedImageItem) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedMsg = stringResource(R.string.image_studio_saved)
    val saveErrorMsg = stringResource(R.string.image_studio_save_error)
    val editNeedsNanoMsg = stringResource(R.string.image_studio_edit_needs_nano)
    val isFreeEngine = state.engine == ImageGenEngine.FREE_POLLINATIONS

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val decoded = withContext(Dispatchers.IO) { decodeScaledBitmap(context, uri) }
                if (decoded != null) {
                    onReferenceImagePicked(decoded)
                } else {
                    onShowMessage("Não foi possível ler a imagem selecionada.")
                }
            }
        }
    }

    val isLoading = state.uiState is ImageGenUiState.Loading

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0xFF1A0D2B),
                        0.28f to Color(0xFF0E0916),
                        1.0f to ObsidianVoid
                    )
                )
            )
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.Center),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(
                            text = stringResource(
                                if (isFreeEngine) R.string.image_studio_overline_free else R.string.image_studio_overline_nano
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = AbyssalCyan
                        )
                        Text(
                            text = stringResource(R.string.image_studio_title),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(AmethystContainer.copy(alpha = 0.72f))
                            .border(1.dp, AmethystPrimary.copy(alpha = 0.50f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.brand_company),
                            style = MaterialTheme.typography.labelSmall,
                            color = AmethystGlow
                        )
                    }
                }
            }

            // Preview Stage
            item {
                ImagePreviewStage(
                    uiState = state.uiState,
                    selectedEngine = state.engine,
                    onRetry = onGenerateClick,
                    onSave = { item ->
                        scope.launch {
                            val uri = withContext(Dispatchers.IO) { saveBitmapToGallery(context, item.bitmap) }
                            onShowMessage(if (uri != null) savedMsg else saveErrorMsg)
                        }
                    },
                    onShare = { item ->
                        scope.launch {
                            val uri = withContext(Dispatchers.IO) { saveBitmapToGallery(context, item.bitmap) }
                            if (uri != null) {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "image/png"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                runCatching {
                                    context.startActivity(Intent.createChooser(sendIntent, "Compartilhar imagem"))
                                }.onFailure {
                                    onShowMessage("Nenhum app disponível para compartilhar.")
                                }
                            } else {
                                onShowMessage(saveErrorMsg)
                            }
                        }
                    }
                )
            }

            // Controls Card
            item {
                Surface(
                    color = ObsidianSurface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Engine Selector (Free integrated vs Nano Banana)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ImageGenEngine.entries.forEach { engineOption ->
                                val selected = state.engine == engineOption
                                val chipAccent = if (engineOption == ImageGenEngine.FREE_POLLINATIONS) {
                                    AbyssalCyan
                                } else {
                                    AmethystPrimary
                                }
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectEngine(engineOption) },
                                    label = {
                                        Text(
                                            text = engineOption.label,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = chipAccent.copy(alpha = 0.22f),
                                        selectedLabelColor = if (engineOption == ImageGenEngine.FREE_POLLINATIONS) AbyssalCyan else AmethystGlow,
                                        containerColor = ObsidianSurfaceHigh,
                                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = ObsidianBorder,
                                        selectedBorderColor = chipAccent
                                    ),
                                    modifier = Modifier.testTag("image_engine_${engineOption.name.lowercase()}")
                                )
                            }
                        }

                        Text(
                            text = stringResource(
                                if (isFreeEngine) R.string.image_studio_free_note else R.string.image_studio_nano_note
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = state.prompt,
                            onValueChange = onPromptChange,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.image_studio_prompt_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            trailingIcon = {
                                if (state.prompt.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onPromptChange("") },
                                        modifier = Modifier.testTag("image_clear_prompt_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Limpar descrição",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = ObsidianSurfaceHigh,
                                unfocusedContainerColor = ObsidianSurfaceHigh,
                                focusedBorderColor = AmethystPrimary,
                                unfocusedBorderColor = ObsidianBorder,
                                cursorColor = AmethystBright
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("image_prompt_input")
                        )

                        // Optional Reference Image for Nano Banana Image Editing
                        if (state.referenceBitmap != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(ObsidianSurfaceHigh)
                                    .border(1.dp, AmethystPrimary.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                    .padding(8.dp)
                            ) {
                                Image(
                                    bitmap = state.referenceBitmap.asImageBitmap(),
                                    contentDescription = stringResource(R.string.image_studio_ref_cd),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Modo edição ativo",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AmethystGlow,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onReferenceImagePicked(null) },
                                    modifier = Modifier.testTag("image_clear_ref_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.image_studio_clear_photo),
                                        tint = CrimsonBright,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        // Aspect Ratio + Edit Photo Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ImageAspectOption.entries.forEach { option ->
                                val selected = state.aspect == option
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectAspect(option) },
                                    label = { Text(option.label, maxLines = 1, softWrap = false) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = AmethystContainer,
                                        selectedLabelColor = AmethystGlow,
                                        containerColor = ObsidianSurfaceHigh,
                                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = ObsidianBorder,
                                        selectedBorderColor = AmethystPrimary
                                    ),
                                    modifier = Modifier.testTag("image_aspect_${option.name.lowercase()}")
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            IconButton(
                                onClick = {
                                    if (isFreeEngine) {
                                        onShowMessage(editNeedsNanoMsg)
                                    } else {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("image_pick_photo_button")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ObsidianSurfaceHigh)
                                        .border(
                                            1.dp,
                                            if (isFreeEngine) ObsidianBorder else AbyssalCyan.copy(alpha = 0.40f),
                                            RoundedCornerShape(10.dp)
                                        )
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AddPhotoAlternate,
                                        contentDescription = stringResource(R.string.image_studio_pick_photo),
                                        tint = if (isFreeEngine) MaterialTheme.colorScheme.onSurfaceVariant else AbyssalCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = onGenerateClick,
                            enabled = state.prompt.isNotBlank() && !isLoading,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isFreeEngine) AbyssalCyan.copy(alpha = 0.85f) else AmethystPrimary,
                                contentColor = if (isFreeEngine) Color(0xFF06131A) else Color.White,
                                disabledContainerColor = ObsidianSurfaceHigh,
                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("generate_image_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(
                                    if (isFreeEngine) R.string.image_studio_generate_cta_free else R.string.image_studio_generate_cta
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Prompt Suggestions
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PROMPT_SUGGESTIONS) { suggestion ->
                        Surface(
                            color = ObsidianSurfaceHigh,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .border(1.dp, ObsidianBorder, RoundedCornerShape(18.dp))
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { onPromptChange(suggestion) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.bodySmall,
                                color = AmethystGlow,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Recent Session Thumbnails
            if (state.recentImages.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.image_studio_recent_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = AmethystBright
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(state.recentImages, key = { it.id }) { item ->
                                Image(
                                    bitmap = item.bitmap.asImageBitmap(),
                                    contentDescription = item.prompt,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(1.dp, AmethystPrimary.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                        .clickable { onSelectRecent(item) }
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(6.dp)) }
        }
    }
}

@Composable
private fun ImagePreviewStage(
    uiState: ImageGenUiState,
    selectedEngine: ImageGenEngine,
    onRetry: () -> Unit,
    onSave: (GeneratedImageItem) -> Unit,
    onShare: (GeneratedImageItem) -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "img_pulse")
    val pulseAlpha by infinite.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.78f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "pulse_alpha"
    )

    val borderColor = when (uiState) {
        is ImageGenUiState.Loading -> AmethystBright.copy(alpha = pulseAlpha)
        is ImageGenUiState.Error -> CrimsonSecondary.copy(alpha = 0.75f)
        is ImageGenUiState.Success -> AmethystPrimary.copy(alpha = 0.60f)
        ImageGenUiState.Idle -> ObsidianBorder
    }

    Surface(
        color = ObsidianSurface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(22.dp))
            .testTag("image_preview_stage")
    ) {
        when (uiState) {
            ImageGenUiState.Idle -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.25f)
                        .padding(24.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(AmethystContainer.copy(alpha = 0.45f))
                            .border(1.dp, AmethystPrimary.copy(alpha = 0.40f), RoundedCornerShape(20.dp))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            tint = AmethystBright,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.image_studio_idle_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(
                            if (selectedEngine == ImageGenEngine.FREE_POLLINATIONS) {
                                R.string.image_studio_idle_body_free
                            } else {
                                R.string.image_studio_idle_body
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            is ImageGenUiState.Loading -> {
                var elapsedSec by remember(uiState.startedAtMs) { mutableLongStateOf(0L) }
                LaunchedEffect(uiState.startedAtMs) {
                    while (true) {
                        elapsedSec = ((System.currentTimeMillis() - uiState.startedAtMs) / 1000L).coerceAtLeast(0L)
                        delay(500L)
                    }
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.2f)
                        .padding(24.dp)
                ) {
                    CircularProgressIndicator(
                        color = AmethystBright,
                        trackColor = ObsidianSurfaceHigh,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "${elapsedSec}s",
                        style = MaterialTheme.typography.titleMedium,
                        color = AbyssalCyan
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(
                            if (uiState.engine == ImageGenEngine.FREE_POLLINATIONS) {
                                R.string.image_studio_generating_free
                            } else {
                                R.string.image_studio_generating
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            is ImageGenUiState.Success -> {
                val item = uiState.item
                Column(modifier = Modifier.padding(12.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black)
                    ) {
                        Image(
                            bitmap = item.bitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.image_studio_generated_cd),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.68f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            val engineTag = if (item.modelUsed == FREE_IMAGE_MODEL_ID) "Gratuito" else "Nano Banana"
                            Text(
                                text = "$engineTag • ${DarkAiRepository.formatLatency(item.elapsedMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AbyssalCyan
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = item.prompt,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onSave(item) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AmethystContainer,
                                contentColor = AmethystGlow
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_generated_image_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.image_studio_save), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onShare(item) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("share_generated_image_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, tint = AbyssalCyan, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.image_studio_share), color = AbyssalCyan, maxLines = 1)
                        }
                    }
                }
            }

            is ImageGenUiState.Error -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = CrimsonBright,
                        modifier = Modifier.size(38.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = uiState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CrimsonBright,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonSecondary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("retry_image_gen_button")
                    ) {
                        Text(stringResource(R.string.action_retry))
                    }
                }
            }
        }
    }
}

private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int = 1024): Bitmap? {
    return runCatching {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        var sampleSize = 1
        while (boundsOpts.outWidth / sampleSize > maxDim || boundsOpts.outHeight / sampleSize > maxDim) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    }.getOrNull()
}

private fun saveBitmapToGallery(context: Context, bitmap: Bitmap): Uri? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
    val filename = "GEME_${System.currentTimeMillis()}.png"
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, filename)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/GEME")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
    return runCatching {
        resolver.openOutputStream(uri)?.use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)) {
                throw IllegalStateException("PNG compression failed")
            }
        } ?: throw IllegalStateException("Unable to open output stream")
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        uri
    }.getOrElse {
        resolver.delete(uri, null, null)
        null
    }
}
