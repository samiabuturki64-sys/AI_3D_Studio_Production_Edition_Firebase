package com.example.data

import android.graphics.Bitmap
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeBackend
import com.google.firebase.ai.generativeModel
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig

/** All generative AI requests go through Firebase AI Logic (Firebase proxy + App Check). */
class FirebaseAiRepository {
    private val backend get() = Firebase.ai(backend = GenerativeBackend.googleAI())

    suspend fun analyzeImage(bitmap: Bitmap): String {
        val model = backend.generativeModel(modelName = "gemini-3.8-flash")
        val prompt = content {
            image(bitmap)
            text("Analyze the subject and return one concise professional game-asset prompt. Do not claim this is a 3D mesh.")
        }
        return model.generateContent(prompt).text?.trim().orEmpty()
    }

    suspend fun generateConceptImage(prompt: String): Bitmap? {
        val model = backend.generativeModel(
            modelName = "gemini-nano-banana-3",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
        val response = model.generateContent(
            "Create a high-quality 2D concept render for this game asset: $prompt. " +
                "This is a concept image, not a 3D mesh or exportable model."
        )
        return response.candidates.firstOrNull()?.content?.parts
            ?.filterIsInstance<ImagePart>()?.firstOrNull()?.image
    }
}
