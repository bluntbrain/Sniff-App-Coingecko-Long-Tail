package app.sniff.seeker.check

import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Asks the proxy for one plain sentence that sums up a finished report.
 *
 * The verdict is already decided by [VerdictRules] before this runs. The sentence is
 * only wording: it is shown under the verdict and can never change it. If the proxy
 * fails, is switched off, or sends back something odd, this returns null and the app
 * shows its own built-in line.
 */
class Explainer(
    private val client: ProxyClient,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun explain(report: TokenReport): String? = withContext(io) {
        if (report.reasons.isEmpty()) return@withContext null
        val word = wordFor(report.verdict)
        try {
            val response = client.post(PATH, requestBody(report))
            if (response.status != 200) return@withContext null
            val json = JSONObject(response.body)
            // The proxy echoes the verdict it was given. Anything else is not our answer.
            if (json.optString("verdict") != word) return@withContext null
            clean(json.optString("sentence"), report.verdict)
        } catch (e: IOException) {
            null
        } catch (e: JSONException) {
            null
        }
    }

    companion object {
        const val PATH = "/api/explain"
        const val MAX_REASONS = 4
        const val MAX_REASON_CHARS = 200
        const val MIN_SENTENCE_CHARS = 12
        const val MAX_SENTENCE_CHARS = 240

        /** The proxy's names for the three verdicts. */
        fun wordFor(verdict: Verdict): String = when (verdict) {
            Verdict.PASS -> "pass"
            Verdict.CAUTION -> "caution"
            Verdict.DANGER -> "danger"
        }

        fun requestBody(report: TokenReport): String = JSONObject()
            .put("verdict", wordFor(report.verdict))
            .put("reasons", JSONArray(report.reasons.take(MAX_REASONS).map { it.text.take(MAX_REASON_CHARS) }))
            .toString()

        private val LINK = Regex("https?://|www\\.", RegexOption.IGNORE_CASE)
        private val PROMISE = Regex("\\b(guarantee\\w*|risk[- ]free|can't lose|cannot lose)\\b", RegexOption.IGNORE_CASE)
        private val CALLS_IT_SAFE =
            Regex("\\b(is|looks|seems|appears)\\s+(completely |totally |very |perfectly )?(safe|fine|normal)\\b", RegexOption.IGNORE_CASE)
        private val SAFE_WORD = Regex("\\bsafe\\b", RegexOption.IGNORE_CASE)
        private val CALLS_IT_BAD = Regex("\\b(scam|rug ?pull|dangerous)\\b", RegexOption.IGNORE_CASE)

        /**
         * Returns the sentence if it is fit to show, otherwise null. A sentence that
         * argues with the verdict, promises anything or carries a link is dropped.
         */
        fun clean(raw: String?, verdict: Verdict): String? {
            val sentence = raw?.lineSequence()?.firstOrNull { it.isNotBlank() }
                ?.replace(Regex("\\s+"), " ")?.trim()?.trim('"')?.trim()
                ?: return null
            if (sentence.length !in MIN_SENTENCE_CHARS..MAX_SENTENCE_CHARS) return null
            if (LINK.containsMatchIn(sentence) || PROMISE.containsMatchIn(sentence)) return null
            val argues = when (verdict) {
                // A pass is "no red flags in the checks that ran". It is never "safe".
                Verdict.PASS -> CALLS_IT_BAD.containsMatchIn(sentence) || SAFE_WORD.containsMatchIn(sentence)
                else -> CALLS_IT_SAFE.containsMatchIn(sentence)
            }
            return sentence.takeUnless { argues }
        }
    }
}
