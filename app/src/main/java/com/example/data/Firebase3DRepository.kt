package com.example.data

import android.content.Context
import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.UUID

data class GeneratedModel(
    val localPath: String,
    val storagePath: String,
    val taskId: String,
    val assetId: String
)

/**
 * Client for callable Cloud Functions. Provider credentials never enter the Android process.
 * Cloud Functions enforce Firebase Auth + App Check, quotas and provider task ownership.
 */
class Firebase3DRepository(
    private val functions: FirebaseFunctions = FirebaseFunctions.getInstance("europe-west1"),
    private val storage: FirebaseStorage = FirebaseStorage.getInstance()
) {
    suspend fun generate(
        context: Context,
        prompt: String,
        mode: String,
        imageUri: Uri?
    ): GeneratedModel {
        val auth = FirebaseAuth.getInstance()
        if (auth.currentUser == null) auth.signInAnonymously().await()
        val uid = auth.currentUser?.uid ?: error("تعذر إنشاء جلسة مستخدم آمنة.")

        var uploadedImagePath: String? = null
        if (mode == "IMAGE") {
            val uri = imageUri ?: error("اختر صورة مرجعية أولاً.")
            val inputRef = storage.reference.child("users/$uid/inputs/${UUID.randomUUID()}")
            val contentType = context.contentResolver.getType(uri) ?: "image/jpeg"
            val metadata = StorageMetadata.Builder().setContentType(contentType).build()
            inputRef.putFile(uri, metadata).await()
            uploadedImagePath = inputRef.path
        }

        val created = try {
            functions.getHttpsCallable("createModelTask").call(
                mapOf("prompt" to prompt, "mode" to mode, "imageStoragePath" to uploadedImagePath)
            ).await().data as? Map<*, *> ?: error("تعذر بدء مهمة التوليد.")
        } catch (error: Exception) {
            uploadedImagePath?.let { runCatching { storage.reference.child(it).delete().await() } }
            throw error
        }
        val taskId = created["taskId"] as? String ?: error("لم يتم استلام رقم المهمة.")

        repeat(90) {
            delay(4_000)
            val state = functions.getHttpsCallable("getModelTask")
                .call(mapOf("taskId" to taskId)).await().data as? Map<*, *>
                ?: error("استجابة حالة المهمة غير صالحة.")
            when (state["status"] as? String) {
                "success" -> {
                    val storagePath = state["storagePath"] as? String
                        ?: error("اكتملت المهمة دون مسار ملف.")
                    val assetId = state["assetId"] as? String ?: error("معرّف الأصل السحابي غير موجود.")
                    val output = File(context.filesDir, "models/$taskId.glb")
                    output.parentFile?.mkdirs()
                    storage.reference.child(storagePath).getFile(output).await()
                    if (!output.isFile || output.length() < 16) error("ملف GLB الناتج غير صالح.")
                    return GeneratedModel(output.absolutePath, storagePath, taskId, assetId)
                }
                "failed", "cancelled", "banned", "expired" ->
                    error("تعذر إنشاء المجسم. تحقق من رصيد مزود التوليد وحاول مجدداً.")
            }
        }
        error("استغرق التوليد وقتاً أطول من المتوقع. يمكنك المحاولة لاحقاً من سجل المهام.")
    }

    suspend fun export(assetId: String, format: String, context: Context): File {
        val created = functions.getHttpsCallable("createExportTask")
            .call(mapOf("assetId" to assetId, "format" to format.uppercase())).await().data as? Map<*, *>
            ?: error("تعذر بدء التصدير.")
        val exportId = created["exportId"] as? String ?: error("رقم مهمة التصدير غير موجود.")
        repeat(90) {
            delay(4_000)
            val state = functions.getHttpsCallable("getExportTask")
                .call(mapOf("exportId" to exportId)).await().data as? Map<*, *>
                ?: error("حالة التصدير غير صالحة.")
            when (state["status"] as? String) {
                "success" -> {
                    val path = state["storagePath"] as? String ?: error("مسار الملف غير موجود.")
                    val extension = format.lowercase()
                    val output = File(context.filesDir, "exports/$exportId.$extension")
                    output.parentFile?.mkdirs()
                    storage.reference.child(path).getFile(output).await()
                    if (!output.isFile || output.length() == 0L) error("ملف التصدير فارغ.")
                    return output
                }
                "failed", "cancelled" -> error("فشل تحويل صيغة المجسم.")
            }
        }
        error("انتهت مهلة التصدير.")
    }

    suspend fun deleteCloudAsset(assetId: String) {
        functions.getHttpsCallable("deleteCloudAsset").call(mapOf("assetId" to assetId)).await()
    }

    suspend fun getUsage(): Map<*, *> =
        functions.getHttpsCallable("getUsageSummary").call().await().data as? Map<*, *>
            ?: emptyMap<Any, Any>()
}
