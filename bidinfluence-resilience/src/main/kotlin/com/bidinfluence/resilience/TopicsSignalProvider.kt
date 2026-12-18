package com.bidinfluence.resilience

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log

/**
 * Optional Privacy Sandbox Topics reader. Missing AdServices, a denied permission,
 * or API below 33 yields an empty list instead of a crash.
 */
class TopicsSignalProvider(
    private val context: Context,
) {
    fun currentTopics(): List<TopicSignal> {
        if (Build.VERSION.SDK_INT < 33) return emptyList()
        if (context.checkSelfPermission(TOPICS_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }
        return try {
            Class.forName(TOPICS_MANAGER)
            readTopics()
        } catch (missing: ClassNotFoundException) {
            Log.i(TAG, "TopicsManager is not on this device")
            emptyList()
        } catch (error: Throwable) {
            Log.i(TAG, "Topics API unavailable: ${error.message}")
            emptyList()
        }
    }

    /**
     * OpenRTB 2.6 `user.data` fragment. Taxonomy 600 is the Chrome Topics taxonomy.
     */
    fun toOpenRtbUserData(topics: List<TopicSignal> = currentTopics()): String {
        val segments = topics.joinToString(separator = ",") { topic ->
            """{"id":"${topic.topicId}"}"""
        }
        val taxonomy = topics.firstOrNull()?.taxonomyVersion ?: CHROME_TOPICS_TAXONOMY
        return """{"user":{"data":[{"name":"chrome-topics","ext":{"segtax":$taxonomy},"segment":[$segments]}]}}"""
    }

    private fun readTopics(): List<TopicSignal> {
        val managerClass = Class.forName(TOPICS_MANAGER)
        val manager = managerClass.getMethod("get", Context::class.java).invoke(null, context) ?: return emptyList()
        val requestClass = Class.forName(TOPICS_REQUEST)
        val request = requestClass.getDeclaredMethod("newBuilder").let { builderMethod ->
            val builder = builderMethod.invoke(null)
            builder.javaClass.getMethod("build").invoke(builder)
        }
        val response = managerClass.methods.firstOrNull { method ->
            method.name == "getTopics" && method.parameterTypes.size == 1
        }?.invoke(manager, request) ?: return emptyList()
        val topics = response.javaClass.getMethod("getTopics").invoke(response) as? List<*> ?: return emptyList()
        return topics.mapNotNull { topic ->
            if (topic == null) return@mapNotNull null
            val id = topic.javaClass.getMethod("getTopicId").invoke(topic) as? Int ?: return@mapNotNull null
            val taxonomy = (topic.javaClass.methods.firstOrNull { it.name == "getTaxonomyVersion" }
                ?.invoke(topic) as? Number)?.toLong() ?: CHROME_TOPICS_TAXONOMY
            TopicSignal(taxonomy, id)
        }
    }

    data class TopicSignal(
        val taxonomyVersion: Long,
        val topicId: Int,
    )

    companion object {
        private const val TAG = "TopicsSignal"
        private const val TOPICS_PERMISSION = "android.permission.ACCESS_ADSERVICES_TOPICS"
        private const val TOPICS_MANAGER = "android.adservices.topics.TopicsManager"
        private const val TOPICS_REQUEST = "android.adservices.topics.GetTopicsRequest"
        const val CHROME_TOPICS_TAXONOMY = 600L
    }
}
