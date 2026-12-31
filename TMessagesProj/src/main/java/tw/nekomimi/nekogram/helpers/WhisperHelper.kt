package tw.nekomimi.nekogram.helpers

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Base64
import android.util.TypedValue
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import com.google.net.cronet.okhttptransport.CronetCallFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.BotWebViewVibrationEffect
import org.telegram.messenger.LocaleController.getString
import org.telegram.messenger.R
import org.telegram.messenger.UserConfig
import org.telegram.messenger.browser.Browser
import org.telegram.ui.ActionBar.AlertDialog
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.AlertsCreator
import org.telegram.ui.Components.BulletinFactory
import org.telegram.ui.Components.EditTextBoldCursor
import org.telegram.ui.Components.LayoutHelper
import org.telegram.ui.LaunchActivity
import tw.nekomimi.nekogram.NekoConfig
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

object WhisperHelper {

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val defaultJson = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    private val okHttpClient: Call.Factory by lazy {
        if (CronetHelper.isAvailable()) {
            val timeoutMs = (120L * 1000).toInt()
            CronetCallFactory.newBuilder(CronetHelper.getEngine())
                .setCallTimeoutMillis(timeoutMs)
                .setReadTimeoutMillis(timeoutMs)
                .setWriteTimeoutMillis(timeoutMs)
                .build()
        } else {
            OkHttpClient.Builder()
                .connectTimeout(120L, TimeUnit.SECONDS)
                .readTimeout(120L, TimeUnit.SECONDS)
                .writeTimeout(120L, TimeUnit.SECONDS)
                .build()
        }
    }

    fun chooseTranscribeProvider(account: Int): Int {
        if (NekoConfig.transcribeProvider != NekoConfig.TRANSCRIBE_AUTO) {
            return NekoConfig.transcribeProvider
        }
        // 1. Premium
        if (UserConfig.getInstance(account).isPremium()) {
            return NekoConfig.TRANSCRIBE_PREMIUM
        }
        // 2. Workers AI
        if (hasCloudflareCredentials()) {
            return NekoConfig.TRANSCRIBE_WORKERSAI
        }
        // 3. Local
        return NekoConfig.TRANSCRIBE_LOCAL
    }

    @JvmStatic
    fun useWorkersAi(account: Int): Boolean {
        return chooseTranscribeProvider(account) == NekoConfig.TRANSCRIBE_WORKERSAI
    }

    @JvmStatic
    fun useLocal(account: Int): Boolean {
        return chooseTranscribeProvider(account) == NekoConfig.TRANSCRIBE_LOCAL
    }

    @JvmStatic
    fun hasCloudflareCredentials(): Boolean {
        return NekoConfig.cfAccountID.isNotBlank() && NekoConfig.cfApiToken.isNotBlank()
    }

    @JvmStatic
    fun showErrorDialog(t: Throwable) {
        val fragment = LaunchActivity.getSafeLastFragment()
        val message = t.localizedMessage
        if (!BulletinFactory.canShowBulletin(fragment) || message == null) {
            return
        }
        if (message.length > 45) {
            AlertsCreator.showSimpleAlert(
                fragment,
                getString(R.string.ErrorOccurred),
                message
            )
        } else {
            BulletinFactory.of(fragment).createErrorBulletin(message).show()
        }
    }

    @JvmStatic
    fun showCfCredentialsDialog(fragment: BaseFragment) {
        val context = fragment.parentActivity ?: return
        val resourcesProvider = fragment.resourceProvider

        fun createEditText(text: String, hintRes: Int, imeOptions: Int) =
            object : EditTextBoldCursor(context) {
                override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                    super.onMeasure(
                        widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(AndroidUtilities.dp(64f), MeasureSpec.EXACTLY)
                    )
                }
            }.apply {
                setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18f)
                setTextColor(Theme.getColor(Theme.key_dialogTextBlack, resourcesProvider))
                setText(text)
                setHintText(getString(hintRes))
                setHintColor(
                    Theme.getColor(
                        Theme.key_windowBackgroundWhiteHintText,
                        resourcesProvider
                    )
                )
                setHeaderHintColor(
                    Theme.getColor(
                        Theme.key_windowBackgroundWhiteBlueHeader,
                        resourcesProvider
                    )
                )
                isSingleLine = true
                isFocusable = true
                setTransformHintToHeader(true)
                setLineColors(
                    Theme.getColor(Theme.key_windowBackgroundWhiteInputField, resourcesProvider),
                    Theme.getColor(
                        Theme.key_windowBackgroundWhiteInputFieldActivated,
                        resourcesProvider
                    ),
                    Theme.getColor(Theme.key_text_RedRegular, resourcesProvider)
                )
                this.imeOptions = imeOptions
                background = null
                setPadding(0, 0, 0, 0)
            }

        val editTextAccountId = createEditText(
            NekoConfig.cfAccountID,
            R.string.CloudflareAccountID,
            EditorInfo.IME_ACTION_NEXT
        ).apply { requestFocus() }

        val editTextApiToken = createEditText(
            NekoConfig.cfApiToken,
            R.string.CloudflareAPIToken,
            EditorInfo.IME_ACTION_DONE
        )

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val params = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 36, 0, 24, 0, 24, 0)
            addView(editTextAccountId, params)
            addView(editTextApiToken, params)
        }

        val dialog = AlertDialog.Builder(context, resourcesProvider)
            .setTitle(getString(R.string.CloudflareCredentials))
            .setMessage(
                AndroidUtilities.replaceSingleTag(
                    getString(R.string.CloudflareCredentialsDialog),
                    -1,
                    AndroidUtilities.REPLACING_TAG_TYPE_LINKBOLD,
                    { Browser.openUrl(context, "https://nekogram.app/cloudflare-credentials") },
                    resourcesProvider
                )
            )
            .setCustomViewOffset(0)
            .setView(container)
            .setNegativeButton(getString(R.string.Cancel), null)
            .setPositiveButton(getString(R.string.OK), null)
            .create()

        fragment.showDialog(dialog)

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setOnClickListener {
            val accountId = editTextAccountId.text?.toString().orEmpty().trim()
            if (accountId.isNotEmpty() && accountId.length != 32) {
                AndroidUtilities.shakeViewSpring(editTextAccountId, -6f)
                BotWebViewVibrationEffect.APP_ERROR.vibrate()
                return@setOnClickListener
            }
            val apiToken = editTextApiToken.text?.toString().orEmpty().trim()
            if (apiToken.isNotEmpty() && apiToken.length < 40) {
                AndroidUtilities.shakeViewSpring(editTextApiToken, -6f)
                BotWebViewVibrationEffect.APP_ERROR.vibrate()
                return@setOnClickListener
            }
            NekoConfig.setCfAccountID(accountId)
            NekoConfig.setCfApiToken(apiToken)
            dialog.dismiss()
        }
    }

    private fun extractAudio(inputFilePath: String, outputFilePath: String) {
        val extractor = MediaExtractor()
        extractor.setDataSource(inputFilePath)

        var audioFormat: MediaFormat? = null
        var audioTrackIndex = -1
        for (i in 0..<extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME)
            if (mime != null && mime.startsWith("audio/")) {
                audioFormat = format
                audioTrackIndex = i
                break
            }
        }

        if (audioFormat == null) {
            throw IOException("No audio track found in $inputFilePath")
        }

        val muxer = MediaMuxer(outputFilePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val trackIndex = muxer.addTrack(audioFormat)
        muxer.start()

        extractor.selectTrack(audioTrackIndex)

        val bufferInfo = MediaCodec.BufferInfo()
        val buffer = ByteBuffer.allocate(65536)

        while (true) {
            val sampleSize = extractor.readSampleData(buffer, 0)
            if (sampleSize < 0) {
                break
            }

            bufferInfo.offset = 0
            bufferInfo.size = sampleSize
            bufferInfo.presentationTimeUs = extractor.sampleTime
            bufferInfo.flags = 0

            muxer.writeSampleData(trackIndex, buffer, bufferInfo)
            extractor.advance()
        }

        muxer.stop()
        muxer.release()
        extractor.release()
    }

    @JvmStatic
    fun requestWorkersAi(path: String, video: Boolean, callback: WhisperCallback) {
        ioScope.launch {
            runCatching {
                val audioPath: File
                if (video) {
                    val audioFile = File("$path.m4a")
                    extractAudio(path, audioFile.absolutePath)
                    audioPath = if (audioFile.exists()) audioFile else File(path)
                } else {
                    audioPath = File(path)
                }
                val audio: ByteArray = audioPath.readBytes()
                val payload = WhisperRequest(Base64.encodeToString(audio, Base64.NO_WRAP), true)
                val request = Request.Builder()
                    .url("https://api.cloudflare.com/client/v4/accounts/" + NekoConfig.cfAccountID + "/ai/run/@cf/openai/whisper-large-v3-turbo")
                    .header("Authorization", "Bearer " + NekoConfig.cfApiToken)
                    .post(
                        defaultJson.encodeToString(payload)
                            .toRequestBody("application/json".toMediaType())
                    )
                okHttpClient.newCall(request.build()).execute().use { response ->
                    val body = response.body.string()
                    val whisperResponse = defaultJson.decodeFromString<WhisperResponse>(body)
                    val result = whisperResponse.result
                    if (whisperResponse.success && result != null) {
                        AndroidUtilities.runOnUIThread {
                            callback.onSuccess(
                                result.text,
                                segmentsToTimings(result.text, result.segments)
                            )
                        }
                    } else {
                        val errors = whisperResponse.errors
                        val errorMessage = errors.singleOrNull()?.message ?: errors.toString()
                        AndroidUtilities.runOnUIThread {
                            callback.onError(Exception(errorMessage))
                        }
                    }
                }
            }.onFailure { t ->
                AndroidUtilities.runOnUIThread {
                    callback.onError(t)
                }
            }
        }
    }

    private fun segmentsToTimings(text: String, segments: List<Segment>): IntArray {
        val words = segments.flatMap { it.words }
        val timings = IntArray(words.size * 4)
        var index = 0
        var from = 0
        for (word in words) {
            val start = text.indexOf(word.word, from)
            if (start < 0) {
                continue
            }
            from = start + word.word.length
            timings[index++] = start
            timings[index++] = from
            timings[index++] = (word.start * 1000).roundToInt()
            timings[index++] = (word.end * 1000).roundToInt()
        }
        return timings
    }

    interface WhisperCallback {
        fun onSuccess(text: String, words: IntArray)
        fun onError(t: Throwable)
    }

    @Serializable
    data class WhisperRequest(
        @SerialName("audio")
        val audio: String,

        @SerialName("vad_filter")
        val vadFilter: Boolean,
    )

    @Serializable
    data class Result(
        @SerialName("text")
        val text: String,
        @SerialName("segments")
        val segments: List<Segment>,
    )

    @Serializable
    data class Segment(
        @SerialName("start")
        val start: Float,
        @SerialName("end")
        val end: Float,
        @SerialName("text")
        val text: String,
        @SerialName("words")
        val words: List<Word>,
    )

    @Serializable
    data class Word(
        @SerialName("word")
        val word: String,
        @SerialName("start")
        val start: Float,
        @SerialName("end")
        val end: Float,
    )

    @Serializable
    data class WhisperResponse(
        @SerialName("result")
        val result: Result? = null,

        @SerialName("success")
        val success: Boolean,

        @SerialName("errors")
        val errors: List<Error>,
    )

    @Serializable
    data class Error(
        @SerialName("code")
        val code: Int,
        @SerialName("message")
        val message: String,
    )
}
