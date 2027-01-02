package app.pluto.download

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import java.io.File
import java.nio.ByteBuffer

/**
 * Joins a video-only file and its audio file into one file with Android's own muxer.
 * MP4 (H.264/AAC) goes into an MP4; WebM (VP9/VP8/AV1 with Opus/Vorbis) goes into a WebM.
 * Returns the file written.
 */
internal object MediaMux {
    fun merge(videoFile: File, audioFile: File, baseOutput: File): File {
        val video = MediaExtractor().apply { setDataSource(videoFile.absolutePath) }
        val audio = MediaExtractor().apply { setDataSource(audioFile.absolutePath) }
        try {
            val videoTrack = findTrack(video, "video/")
            val audioTrack = findTrack(audio, "audio/")
            val vFormat = video.getTrackFormat(videoTrack)
            val aFormat = audio.getTrackFormat(audioTrack)
            val webm = isWebm(vFormat, aFormat)
            val suffix = if (webm) ".webm" else ".mp4"
            val out = File(baseOutput.parentFile, baseOutput.name + suffix)
            val format = if (webm) MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM else MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            val muxer = MediaMuxer(out.absolutePath, format)
            try {
                video.selectTrack(videoTrack)
                audio.selectTrack(audioTrack)
                val vOut = muxer.addTrack(vFormat)
                val aOut = muxer.addTrack(aFormat)
                if (!webm && vFormat.containsKey(MediaFormat.KEY_ROTATION)) {
                    runCatching { muxer.setOrientationHint(vFormat.getInteger(MediaFormat.KEY_ROTATION)) }
                }
                muxer.start()
                val videoSamples = Samples(video, vOut)
                val audioSamples = Samples(audio, aOut)
                interleave(muxer, videoSamples, audioSamples)
                muxer.stop()
            } finally {
                runCatching { muxer.release() }
            }
            return out
        } finally {
            video.release()
            audio.release()
        }
    }

    /** WebM muxing arrives with Android 11; older systems get the MP4 attempt. */
    private fun isWebm(video: MediaFormat, audio: MediaFormat): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val v = video.getString(MediaFormat.KEY_MIME).orEmpty()
        val a = audio.getString(MediaFormat.KEY_MIME).orEmpty()
        val webmVideo = v == "video/x-vnd.on2.vp9" || v == "video/x-vnd.on2.vp8" || v == "video/av01"
        val webmAudio = a == "audio/opus" || a == "audio/vorbis"
        return webmVideo && webmAudio
    }

    private fun findTrack(extractor: MediaExtractor, prefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith(prefix)) return i
        }
        error("No $prefix track to merge")
    }

    /** Writes both tracks in time order: the muxer wants samples of both tracks interleaved. */
    private fun interleave(muxer: MediaMuxer, video: Samples, audio: Samples) {
        var v = video.next()
        var a = audio.next()
        while (v != null || a != null) {
            val takeVideo = when {
                a == null -> true
                v == null -> false
                else -> v.time <= a.time
            }
            if (takeVideo) {
                muxer.writeSampleData(video.track, video.buffer, v!!.info)
                v = video.next()
            } else {
                muxer.writeSampleData(audio.track, audio.buffer, a!!.info)
                a = audio.next()
            }
        }
    }

    /** One track's samples, read one at a time with growing timestamps only. */
    private class Samples(private val extractor: MediaExtractor, val track: Int) {
        val buffer: ByteBuffer = ByteBuffer.allocate(BufferSize)
        private val info = MediaCodec.BufferInfo()
        private var lastTime = Long.MIN_VALUE

        fun next(): Sample? {
            while (true) {
                val read = extractor.readSampleData(buffer, 0)
                if (read < 0) return null
                val time = extractor.sampleTime
                val flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else {
                    0
                }
                extractor.advance()
                if (time < 0L || time <= lastTime) continue
                lastTime = time
                info.set(0, read, time, flags)
                return Sample(time, info)
            }
        }
    }

    private class Sample(val time: Long, val info: MediaCodec.BufferInfo)

    private const val BufferSize = 4 * 1024 * 1024
}
