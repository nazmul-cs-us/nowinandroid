package com.starception.submission.ml

import android.content.Context
import android.util.Log
import com.starception.submission.BuildConfig
import org.json.JSONObject

/** Optional debug-only random forest. Its output is diagnostic, never prayer evidence. */
class SarmShadowModel private constructor(private val trees: List<Tree>) {
    private data class Tree(
        val left: IntArray, val right: IntArray, val feature: IntArray,
        val threshold: DoubleArray, val values: Array<DoubleArray>,
    )

    data class Prediction(val label: String, val confidence: Double)

    internal fun predict(input: FloatArray): Prediction {
        require(input.size == 3 && input.all { it.isFinite() })
        val sum = DoubleArray(3)
        for (tree in trees) {
            var node = 0
            var steps = 0
            while (tree.left[node] != -1) {
                check(++steps <= tree.left.size) { "Invalid cyclic SARM tree" }
                node = if (input[tree.feature[node]] <= tree.threshold[node]) tree.left[node] else tree.right[node]
            }
            val total = tree.values[node].sum()
            require(total > 0.0 && total.isFinite())
            for (i in sum.indices) sum[i] += tree.values[node][i] / total
        }
        val best = sum.indices.maxBy { sum[it] }
        return Prediction(LABELS[best], sum[best] / trees.size)
    }

    companion object {
        private val LABELS = listOf("ST", "STB", "STP")
        private const val ASSET = "sarm_shadow_model.json"

        @JvmStatic
        fun loadOptional(context: Context): SarmShadowModel? {
            if (!BuildConfig.DEBUG) return null
            return try {
                val json = context.assets.open(ASSET).bufferedReader().use { JSONObject(it.readText()) }
                parse(json)
            } catch (_: java.io.FileNotFoundException) {
                null
            } catch (error: Exception) {
                Log.w("SarmShadowModel", "Ignoring invalid research model", error)
                null
            }
        }

        internal fun parse(json: JSONObject): SarmShadowModel {
            require(json.getString("format") == "sarm_shadow_v1")
            val labels = json.getJSONArray("labels")
            require((0 until labels.length()).map { labels.getString(it) } == LABELS)
            val data = json.getJSONArray("trees")
            require(data.length() in 1..500)
            val trees = (0 until data.length()).map { index ->
                val obj = data.getJSONObject(index)
                val l = obj.getJSONArray("left")
                val r = obj.getJSONArray("right")
                val f = obj.getJSONArray("feature")
                val t = obj.getJSONArray("threshold")
                val v = obj.getJSONArray("values")
                val n = l.length()
                require(n in 1..100_000 && r.length() == n && f.length() == n && t.length() == n && v.length() == n)
                val left = IntArray(n) { l.getInt(it) }
                val right = IntArray(n) { r.getInt(it) }
                val feature = IntArray(n) { f.getInt(it) }
                val thresholds = DoubleArray(n) { t.getDouble(it) }
                val values = Array(n) { node ->
                    val row = v.getJSONArray(node)
                    require(row.length() == 3)
                    DoubleArray(3) { row.getDouble(it).also { value -> require(value.isFinite() && value >= 0) } }
                }
                for (node in 0 until n) {
                    require(thresholds[node].isFinite())
                    if (left[node] == -1) require(right[node] == -1 && values[node].sum() > 0)
                    else require(left[node] in 0 until n && right[node] in 0 until n && feature[node] in 0..2)
                }
                Tree(left, right, feature, thresholds, values)
            }
            return SarmShadowModel(trees)
        }
    }
}
