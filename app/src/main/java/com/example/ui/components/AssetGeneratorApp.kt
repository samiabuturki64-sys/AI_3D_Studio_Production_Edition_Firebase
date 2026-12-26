package com.example.ui.components

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.AssetEntity
import com.example.viewmodel.AetherAnalysisUiState
import com.example.viewmodel.AetherGenerationUiState
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.flow.collectLatest
import java.io.File
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.offset

@Composable
fun AssetGeneratorApp(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val selectedTab by viewModel.selectedTab.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    val analysisState by viewModel.analysisState.collectAsState()
    val selectedImageUri by viewModel.selectedImageUri.collectAsState()
    val historyAssets by viewModel.historyAssets.collectAsState()
    val usageLabel by viewModel.usageLabel.collectAsState()

    var textPrompt by remember {
        mutableStateOf("Dark fantasy pirate cannon, weathered wood, detailed iron work, 8k resolution, isometric view, Unreal Engine 5 render.")
    }

    val styleChips = listOf(
        "#isometric",
        "#low-poly",
        "#stylized",
        "#cyberpunk",
        "#dark-fantasy",
        "#hand-painted",
        "#voxel",
        "#pbr-textured"
    )

    // Handle incoming notifications (e.g. snackbars)
    LaunchedEffect(Unit) {
        viewModel.refreshUsage()
        viewModel.notifications.collectLatest { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    // Standard Android Activity Result picker for choosing files from gallery
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.setSelectedImageUri(uri)
            viewModel.analyzeImage(context, uri)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color(0xFF0B0B0C) // Theme primary deep black canvas
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            // Elegant header logo bar
            AppHeader(onClearAll = { viewModel.clearAllHistory() })

            // Clean custom Nav Tabs
            NavTabsHorizontal(
                selectedTabIndex = selectedTab,
                onTabSelected = { index -> viewModel.setSelectedTab(index) }
            )
            Text(
                text = usageLabel,
                color = Color(0xFF94A3B8),
                fontSize = 10.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 4.dp)
            )

            // Dynamic Tab Switch Container
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (selectedTab) {
                    0 -> TextTo3DTab(
                        uiState = uiState,
                        prompt = textPrompt,
                        onPromptChange = { textPrompt = it },
                        styleChips = styleChips,
                        onChipClicked = { chip ->
                            if (!textPrompt.contains(chip)) {
                                val trimmed = textPrompt.trim()
                                textPrompt = if (trimmed.endsWith(".") || trimmed.isEmpty()) {
                                    "$trimmed $chip".trim()
                                } else {
                                    "$trimmed, $chip"
                                }
                            }
                        },
                        onGenerate = {
                            viewModel.generate3DAsset(context, textPrompt, "TEXT")
                        },
                        onDownload = { asset ->
                            viewModel.downloadToGallery(context, asset)
                        },
                        onExport = { asset, format ->
                            viewModel.exportAsset(context, asset, format)
                        }
                    )

                    1 -> ImageTo3DTab(
                        selectedImageUri = selectedImageUri,
                        analysisState = analysisState,
                        generationState = uiState,
                        onPickNewImage = {
                            imagePickerLauncher.launch("image/*")
                        },
                        onPromptExtracted = { extractedPrompt ->
                            textPrompt = extractedPrompt
                            viewModel.setSelectedTab(0) // Transition immediately to workspace viewer
                            viewModel.generate3DAsset(context, extractedPrompt, "IMAGE")
                        }
                    )

                    2 -> HistoryLibraryTab(
                        historyList = historyAssets,
                        onSelectAsset = { asset ->
                            viewModel.selectActiveAsset(asset)
                        },
                        onDeleteAsset = { asset ->
                            viewModel.deleteAsset(asset)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun AppHeader(onClearAll: () -> Unit) {
    val context = LocalContext.current
    var showDialog by remember { mutableStateOf(false) }

    // Firebase AI Logic is configured through the linked Firebase project; no Gemini key is bundled.

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Gradient Icon matching modern Aether branding
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF6366F1), Color(0xFF8B5CF6))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "A",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Column {
                Text(
                    text = "AI 3D Studio",
                    color = Color(0xFFE2E2E6),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp
                )
                Text(
                    text = "PRODUCTION 3D ASSET STUDIO",
                    color = Color(0xFF64748B),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { showDialog = true },
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF131315))
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete all history entries",
                    tint = Color(0xFFFDA4AF),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }

    if (showDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Reset Workspace Assets?", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = { Text("This will permanently remove your entire local model generation catalog. Proceed?", color = Color(0xFF94A3B8), fontSize = 13.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAll()
                        showDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text("Delete All", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                Button(
                    onClick = { showDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E1E21))
                ) {
                    Text("Cancel", color = Color.White)
                }
            },
            containerColor = Color(0xFF131315),
            titleContentColor = Color.White,
            textContentColor = Color(0xFF94A3B8)
        )
    }
}

@Composable
fun NavTabsHorizontal(
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 4.dp)
            .border(1.dp, Color(0xFF1C1C1E), RoundedCornerShape(14.dp))
            .background(Color(0xFF0F0F10), RoundedCornerShape(14.dp))
            .padding(4.dp)
    ) {
        val tabLabels = listOf("Text to 3D", "Image to 3D", "History Core")
        tabLabels.forEachIndexed { index, label ->
            val isActive = selectedTabIndex == index
            val bgColor by animateColorAsState(
                targetValue = if (isActive) Color(0xFF1C1C1E) else Color.Transparent
            )
            val textColor by animateColorAsState(
                targetValue = if (isActive) Color(0xFF818CF8) else Color(0x66FFFFFF)
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(bgColor)
                    .clickable { onTabSelected(index) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = textColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun TextTo3DTab(
    uiState: AetherGenerationUiState,
    prompt: String,
    onPromptChange: (String) -> Unit,
    styleChips: List<String>,
    onChipClicked: (String) -> Unit,
    onGenerate: () -> Unit,
    onDownload: (AssetEntity) -> Unit,
    onExport: (AssetEntity, String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Upper Viewer Canvas Container
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF131315)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1C1C1E))
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    when (uiState) {
                        is AetherGenerationUiState.Idle -> {
                            DefaultMeshPlaceholder()
                        }

                        is AetherGenerationUiState.Loading -> {
                            GenerationLoadingDisplay(uiState.message)
                        }

                        is AetherGenerationUiState.Success -> {
                            Box(modifier = Modifier.fillMaxSize()) {
                                Interactive3DViewer(imagePath = uiState.asset.imagePath, modelPath = uiState.asset.modelLocalPath)

                                var exportMenuOpen by remember { mutableStateOf(false) }
                                IconButton(
                                    onClick = { exportMenuOpen = true },
                                    modifier = Modifier.align(Alignment.BottomEnd)
                                        .padding(16.dp).size(44.dp)
                                        .background(Color(0xE6FFFFFF), CircleShape)
                                        .testTag("download_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Export 3D model",
                                        tint = Color.Black,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = exportMenuOpen,
                                    onDismissRequest = { exportMenuOpen = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Share GLB") },
                                        onClick = { exportMenuOpen = false; onDownload(uiState.asset) }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Convert to glTF") },
                                        onClick = { exportMenuOpen = false; onExport(uiState.asset, "GLTF") }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Convert to FBX") },
                                        onClick = { exportMenuOpen = false; onExport(uiState.asset, "FBX") }
                                    )
                                }
                            }
                        }

                        is AetherGenerationUiState.Error -> {
                            ErrorLoadingDisplay(uiState.errorMessage)
                        }
                    }
                }
            }
        }

        // Prompt Input Configuration Details
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "PROMPT DESCRIPTION",
                    color = Color(0xFF64748B),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                )

                OutlinedTextField(
                    value = prompt,
                    onValueChange = onPromptChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp)
                        .testTag("input_prompt_text"),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFF131315),
                        unfocusedContainerColor = Color(0xFF131315),
                        focusedBorderColor = Color(0xFF6366F1),
                        unfocusedBorderColor = Color(0xFF1C1C1E),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    textStyle = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
                )
            }
        }

        // Quick Tag Modifiers Row
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "QUICK STYLE MODIFIERS",
                    color = Color(0xFF64748B),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    items(styleChips) { chip ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF1A1A1D))
                                .border(1.dp, Color(0xFF26262B).copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                .clickable { onChipClicked(chip) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = chip,
                                color = Color(0xFF818CF8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }

        // Generation Trigger
        item {
            Button(
                onClick = onGenerate,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("generate_mesh_trigger"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                contentPadding = PaddingValues(0.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(Color(0xFF4F46E5), Color(0xFF7C3AED))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Bake 3D Graphic Mesh",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ImageTo3DTab(
    selectedImageUri: Uri?,
    analysisState: AetherAnalysisUiState,
    generationState: AetherGenerationUiState,
    onPickNewImage: () -> Unit,
    onPromptExtracted: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Image Picker Target Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .clickable { onPickNewImage() }
                    .testTag("gallery_picker_frame"),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF131315)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1C1C1E))
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (selectedImageUri != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(selectedImageUri)
                                .crossfade(true)
                                .build(),
                            contentDescription = "Selected image preview to extract model from",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        
                        // Small upload overlay icon
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(16.dp)
                                .size(40.dp)
                                .background(Color(0xBA000000), CircleShape)
                                .border(1.dp, Color(0x3BFFFFFF), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Choose another Image",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        // Empty Image Selector placeholder
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = Color(0xFF4F46E5),
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "UPLOAD SOURCE ARTWORK",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Select reference concept art from your local device gallery to analyze features and bake meshes.",
                                color = Color(0xFF64748B),
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }
        }

        // Analysis Phase status details
        item {
            AnimatedVisibility(
                visible = selectedImageUri != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF0F0F10)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1C1C1E))
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = Color(0xFF818CF8),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "MULTIMODAL CONCEPT SCANNER",
                                color = Color(0xFF818CF8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        when (analysisState) {
                            is AetherAnalysisUiState.Idle -> {
                                Text(
                                    text = "Ready to analyze image components...",
                                    color = Color(0x66FFFFFF),
                                    fontSize = 12.sp
                                )
                            }

                            is AetherAnalysisUiState.Analyzing -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = Color(0xFF818CF8),
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "Deconstructing physical structures & rendering materials...",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.SansSerif
                                    )
                                }
                            }

                            is AetherAnalysisUiState.Analyzed -> {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFF131315), RoundedCornerShape(12.dp))
                                            .padding(14.dp)
                                    ) {
                                        Text(
                                            text = analysisState.prompt,
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            lineHeight = 18.sp,
                                            fontFamily = FontFamily.SansSerif
                                        )
                                    }

                                    // Action buttons
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        // Copy prompt
                                        IconButton(
                                            onClick = {
                                                clipboardManager.setText(AnnotatedString(analysisState.prompt))
                                                Toast.makeText(context, "Prompt copied to clipboard!", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier
                                                .size(38.dp)
                                                .background(Color(0xFF1E1E21), CircleShape)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Send,
                                                contentDescription = "Copy prompt description",
                                                tint = Color.White,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }

                                        // Push directly to 3D Generation tab Workspace in Success
                                        Button(
                                            onClick = { onPromptExtracted(analysisState.prompt) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(38.dp),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5))
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Send,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = "Generate Concept Image",
                                                    color = Color.White,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            is AetherAnalysisUiState.Error -> {
                                Text(
                                    text = "Error analyzing concept: ${analysisState.msg}",
                                    color = Color(0xFFF87171),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HistoryLibraryTab(
    historyList: List<AssetEntity>,
    onSelectAsset: (AssetEntity) -> Unit,
    onDeleteAsset: (AssetEntity) -> Unit
) {
    if (historyList.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = Color(0xFF3F3F46),
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "YOUR LIBRARY IS EMPTY",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "AI-generated concept images are stored locally in your private history.",
                color = Color(0xFF64748B),
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                lineHeight = 16.sp,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(historyList) { asset ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectAsset(asset) }
                        .testTag("history_asset_item_${asset.id}"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF131315)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1C1C1E))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Thumbnail
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF0B0B0C))
                                .border(1.dp, Color(0xFF1C1C1E), RoundedCornerShape(12.dp))
                        ) {
                            if (!asset.imagePath.isNullOrEmpty()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(File(asset.imagePath))
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        // Text Details
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(
                                            if (asset.mode == "IMAGE") Color(0x2E06B6D4) else Color(0x2E6366F1)
                                        )
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (asset.mode == "IMAGE") "IMAGE-LINK" else "TEXT-TO-3D",
                                        color = if (asset.mode == "IMAGE") Color(0xFF22D3EE) else Color(0xFF818CF8),
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = asset.originalPrompt,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(1.dp))
                            Text(
                                text = android.text.format.DateFormat.format("yyyy-MM-dd kk:mm", asset.timestamp).toString(),
                                color = Color(0xFF64748B),
                                fontSize = 10.sp
                            )
                        }

                        // Remove Icon
                        IconButton(
                            onClick = { onDeleteAsset(asset) },
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1E1E21))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete from Room history list",
                                tint = Color(0xFFEF4444).copy(alpha = 0.7f),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}


@Composable
fun DefaultMeshPlaceholder() {
    val infiniteTransition = rememberInfiniteTransition(label = "mesh_float")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        // Rotating Isometric Shadow Cube Design to resemble the mock theme file exactly!
        Box(
            modifier = Modifier
                .size(160.dp)
                .rotate(rotation)
                .graphicsLayer {
                    this.rotationX = 35f
                    this.rotationY = -45f
                }
                .border(2.dp, Color(0xFF818CF8).copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF4F46E5).copy(alpha = 0.15f), Color(0xFFEC4899).copy(alpha = 0.05f))
                    ),
                    RoundedCornerShape(16.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            // Inner Core Floating Geometry
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFFEC4899), Color(0xFF818CF8))
                        )
                    )
            )
        }

        // Base plate shadow resting below the cube
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 56.dp)
                .size(140.dp, 10.dp)
                .background(
                    Brush.radialGradient(
                        listOf(Color.Black.copy(alpha = 0.8f), Color.Transparent)
                    )
                )
        )

        // Overlay text badge
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF1E1E21))
                .border(1.dp, Color(0xFF26262B), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = "SYSTEM WORKSPACE IDLE",
                color = Color(0xFF64748B),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }

        Text(
            text = "Enter a prompt and click generate below\nto bake a realistic 3D game engine model render.",
            color = Color(0xFF64748B),
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            lineHeight = 16.sp,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = 110.dp)
        )
    }
}

@Composable
fun GenerationLoadingDisplay(message: String) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(
            color = Color(0xFF818CF8),
            strokeWidth = 3.dp,
            modifier = Modifier.size(44.dp)
        )
        
        Spacer(modifier = Modifier.height(20.dp))
        
        Text(
            text = "RENDERING ACTIVE GRAPHICS...",
            color = Color(0xFF818CF8),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            modifier = Modifier.graphicsLayer { this.alpha = pulseAlpha }
        )
        
        Spacer(modifier = Modifier.height(4.dp))
        
        Text(
            text = message,
            color = Color(0xFF94A3B8),
            fontSize = 12.sp,
            fontFamily = FontFamily.SansSerif,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
    }
}

@Composable
fun ErrorLoadingDisplay(msg: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Default.Info,
            contentDescription = "Error icon indicator",
            tint = Color(0xFFEF4444),
            modifier = Modifier.size(34.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "MESH BAKING GENERATOR FAILED",
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = msg,
            color = Color(0xFFEF4444),
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            lineHeight = 16.sp
        )
    }
}

// Inline TextStyle because of compiler version alignments
private fun TextStyle(fontSize: androidx.compose.ui.unit.TextUnit, lineHeight: androidx.compose.ui.unit.TextUnit) = androidx.compose.ui.text.TextStyle(
    fontSize = fontSize,
    lineHeight = lineHeight,
    fontFamily = FontFamily.SansSerif
)
