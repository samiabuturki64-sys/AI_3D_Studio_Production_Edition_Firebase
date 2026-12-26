package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AssetEntity
import com.example.data.AssetRepository
import com.example.data.FirebaseAiRepository
import com.example.data.Firebase3DRepository
import com.example.utils.ImageStorageManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException

sealed interface AetherGenerationUiState {
    object Idle : AetherGenerationUiState
    data class Loading(val message: String) : AetherGenerationUiState
    data class Success(val asset: AssetEntity) : AetherGenerationUiState
    data class Error(val errorMessage: String) : AetherGenerationUiState
}

sealed interface AetherAnalysisUiState {
    object Idle : AetherAnalysisUiState
    object Analyzing : AetherAnalysisUiState
    data class Analyzed(val prompt: String) : AetherAnalysisUiState
    data class Error(val msg: String) : AetherAnalysisUiState
}

class MainViewModel(
    private val repository: AssetRepository,
    private val aiRepository: FirebaseAiRepository = FirebaseAiRepository(),
    private val modelRepository: Firebase3DRepository? = null
) : ViewModel() {

    private val cloudRepository by lazy { modelRepository ?: Firebase3DRepository() }
    private var generationJob: Job? = null
    private var analysisJob: Job? = null

    private val tag = "MainViewModel"

    // UI state for the current 3D asset generation
    private val _uiState = MutableStateFlow<AetherGenerationUiState>(AetherGenerationUiState.Idle)
    val uiState: StateFlow<AetherGenerationUiState> = _uiState

    // UI state for image analyzing (Image to 3D tab)
    private val _analysisState = MutableStateFlow<AetherAnalysisUiState>(AetherAnalysisUiState.Idle)
    val analysisState: StateFlow<AetherAnalysisUiState> = _analysisState

    // Track chosen gallery image URI
    private val _selectedImageUri = MutableStateFlow<Uri?>(null)
    val selectedImageUri: StateFlow<Uri?> = _selectedImageUri

    // Selected tab index: 0 = Text to 3D, 1 = Image to 3D, 2 = History Canvas
    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab

    // Toast/Snackbar notifications channel
    private val _notifications = MutableSharedFlow<String>()
    val notifications: SharedFlow<String> = _notifications.asSharedFlow()

    private val _usageLabel = MutableStateFlow("الحصة اليومية: جارٍ التحميل…")
    val usageLabel: StateFlow<String> = _usageLabel

    fun refreshUsage() {
        viewModelScope.launch {
            runCatching { cloudRepository.getUsage() }.onSuccess { usage ->
                val used = (usage["usageUnits"] as? Number)?.toInt() ?: 0
                val limit = (usage["dailyUnitLimit"] as? Number)?.toInt() ?: 5
                _usageLabel.value = "استخدام اليوم: $used / $limit وحدة"
            }.onFailure {
                _usageLabel.value = "تعذّر تحميل الحصة اليومية"
            }
        }
    }

    // Room persistence history stream
    val historyAssets: StateFlow<List<AssetEntity>> = repository.allAssets
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun setSelectedTab(index: Int) {
        _selectedTab.value = index
    }

    fun setSelectedImageUri(uri: Uri?) {
        _selectedImageUri.value = uri
        _analysisState.value = AetherAnalysisUiState.Idle
    }

    /** Analyze a selected reference image using Firebase AI Logic. */
    fun analyzeImage(context: Context, uri: Uri) {
        if (analysisJob?.isActive == true) return
        analysisJob = viewModelScope.launch {
            _analysisState.value = AetherAnalysisUiState.Analyzing
            try {
                val bitmap = ImageStorageManager.uriToBitmap(context, uri)
                    ?: throw IllegalArgumentException("تعذر قراءة الصورة. جرّب صورة أصغر أو بصيغة أخرى.")
                val result = try { aiRepository.analyzeImage(bitmap) } finally { bitmap.recycle() }
                if (result.isBlank()) throw IllegalStateException("لم يُرجع الذكاء الاصطناعي وصفاً.")
                _analysisState.value = AetherAnalysisUiState.Analyzed(result)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(tag, "Firebase image analysis failed", error)
                _analysisState.value = AetherAnalysisUiState.Error(friendlyError(error))
            }
        }
    }

    private fun friendlyError(error: Exception): String {
        val message = error.message.orEmpty().lowercase()
        return when {
            "429" in message || "quota" in message || "resource exhausted" in message -> "تم تجاوز حد الاستخدام مؤقتاً. انتظر قليلاً ثم حاول مجدداً."
            "app check" in message || "403" in message -> "تعذّر التحقق من التطبيق عبر Firebase App Check. راجع إعدادات Firebase."
            "401" in message || "unauthenticated" in message -> "تعذّر التحقق من صلاحية الطلب. تحقق من إعداد Firebase."
            "network" in message || "timeout" in message || "unable to resolve host" in message -> "تعذّر الاتصال بالإنترنت. تحقق من الشبكة ثم أعد المحاولة."
            else -> "تعذّر إكمال الطلب. تحقق من إعداد Firebase ورصيد مزود توليد المجسمات."
        }
    }

    /** Submit a real mesh-generation task through the Firebase-protected cloud backend. */
    fun generate3DAsset(context: Context, prompt: String, mode: String) {
        if (generationJob?.isActive == true) return
        generationJob = viewModelScope.launch {
            _uiState.value = AetherGenerationUiState.Loading("إنشاء مجسم ثلاثي الأبعاد في السحابة…")
            try {
                val result = cloudRepository.generate(context, prompt, mode, _selectedImageUri.value)
                val item = AssetEntity(
                    prompt = prompt,
                    originalPrompt = prompt,
                    mode = mode,
                    imagePath = null,
                    modelLocalPath = result.localPath,
                    providerTaskId = result.taskId,
                    cloudStoragePath = result.storagePath,
                    cloudAssetId = result.assetId
                )
                val id = repository.insertAsset(item)
                _uiState.value = AetherGenerationUiState.Success(item.copy(id = id))
                _notifications.emit("تم إنشاء مجسم GLB ثلاثي الأبعاد وحفظه سحابياً.")
                refreshUsage()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e(tag, "3D generation failed", error)
                _uiState.value = AetherGenerationUiState.Error(friendlyError(error))
            }
        }
    }

    fun downloadToGallery(context: Context, asset: AssetEntity) {
        viewModelScope.launch {
            val path = asset.modelLocalPath
            if (path.isNullOrBlank()) {
                _notifications.emit("لا يوجد ملف GLB لتصديره.")
                return@launch
            }
            try {
                val file = java.io.File(path)
                val uri = androidx.core.content.FileProvider.getUriForFile(
                    context, "${context.packageName}.fileprovider", file
                )
                val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "model/gltf-binary"
                    putExtra(android.content.Intent.EXTRA_STREAM, uri)
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(android.content.Intent.createChooser(intent, "تصدير نموذج GLB"))
            } catch (error: Exception) {
                Log.e(tag, "Model export share failed", error)
                _notifications.emit("تعذر مشاركة ملف GLB.")
            }
        }
    }

    fun exportAsset(context: Context, asset: AssetEntity, format: String) {
        if (generationJob?.isActive == true) return
        generationJob = viewModelScope.launch {
            try {
                val cloudId = asset.cloudAssetId ?: error("معرّف الأصل السحابي غير متوفر.")
                val file = cloudRepository.export(cloudId, format, context)
                val mime = when (format.uppercase()) {
                    "GLTF" -> "model/gltf+json"
                    "FBX" -> "application/octet-stream"
                    else -> "model/gltf-binary"
                }
                val uri = androidx.core.content.FileProvider.getUriForFile(
                    context, "${context.packageName}.fileprovider", file
                )
                val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = mime
                    putExtra(android.content.Intent.EXTRA_STREAM, uri)
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(android.content.Intent.createChooser(intent, "تصدير $format"))
            } catch (error: Exception) {
                Log.e(tag, "Model format export failed", error)
                _notifications.emit("تعذر تصدير صيغة $format.")
            }
        }
    }

    /**
     * Delete an asset from local history
     */
    fun deleteAsset(asset: AssetEntity) {
        viewModelScope.launch {
            try {
                asset.cloudAssetId?.let { cloudRepository.deleteCloudAsset(it) }
            } catch (error: Exception) {
                Log.e(tag, "Cloud asset deletion failed", error)
                _notifications.emit("تعذر حذف النسخة السحابية. تحقق من الاتصال ثم أعد المحاولة.")
                return@launch
            }
            repository.deleteAsset(asset.id)
            ImageStorageManager.deleteLocalAsset(asset.imagePath)
            ImageStorageManager.deleteLocalAsset(asset.modelLocalPath)
            _notifications.emit("Deleted asset from history.")
            refreshUsage()
            // If deleting active success, go idle
            val current = _uiState.value
            if (current is AetherGenerationUiState.Success && current.asset.id == asset.id) {
                _uiState.value = AetherGenerationUiState.Idle
            }
        }
    }

    /**
     * Set a custom asset as active success viewer model (clicked from history)
     */
    fun selectActiveAsset(asset: AssetEntity) {
        _uiState.value = AetherGenerationUiState.Success(asset)
        _selectedTab.value = 0 // Transition to primary canvas text-to-3D view
    }

    /**
     * Clear all history assets
     */
    fun clearAllHistory() {
        viewModelScope.launch {
            try {
                historyAssets.value.forEach { asset ->
                    asset.cloudAssetId?.let { cloudRepository.deleteCloudAsset(it) }
                }
            } catch (error: Exception) {
                Log.e(tag, "Cloud history cleanup failed", error)
                _notifications.emit("تعذر حذف كل الأصول السحابية. لم يتم مسح السجل المحلي.")
                return@launch
            }
            historyAssets.value.forEach {
                ImageStorageManager.deleteLocalAsset(it.imagePath)
                ImageStorageManager.deleteLocalAsset(it.modelLocalPath)
            }
            repository.clearAll()
            _uiState.value = AetherGenerationUiState.Idle
            _notifications.emit("تم حذف سجل الأصول المحلي والسحابي.")
            refreshUsage()
        }
    }
}

class MainViewModelFactory(private val repository: AssetRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return MainViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
