package app.pluto.download

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/** Joins a video-only MP4 and its audio track into one MP4 with Android's own muxer. */
internal object MediaMux {
    fun merge(videoFile: File, audioFile: File, outFile: File) {
        val video = MediaExtractor().apply { setDataSource(videoFile.absolutePath) }
        val audio = MediaExtractor().apply { setDataSource(audioFile.absolutePath) }
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            val videoTrack = findTrack(video, "video/")
            val audioTrack = findTrack(audio, "audio/")
            video.selectTrack(videoTrack)
            audio.selectTrack(audioTrack)
            val vFormat = video.getTrackFormat(videoTrack)
            val aFormat = audio.getTrackFormat(audioTrack)
            val vOut = muxer.addTrack(vFormat)
            val aOut = muxer.addTrack(aFormat)
            if (vFormat.containsKey(MediaFormat.KEY_ROTATION)) {
                runCatching { muxer.setOrientationHint(vFormat.getInteger(MediaFormat.KEY_ROTATION)) }
            }
            muxer.start()
            copy(video, muxer, vOut, BufferSize)
            copy(audio, muxer, aOut, BufferSize)
            muxer.stop()
        } finally {
            runCatching { muxer.release() }
            video.release()
            audio.release()
        }
    }

    private fun findTrack(extractor: MediaExtractor, prefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith(prefix)) return i
        }
        error("No $prefix track to merge")
    }

    private fun copy(extractor: MediaExtractor, muxer: MediaMuxer, outTrack: Int, size: Int) {
        val buffer = ByteBuffer.allocate(size)
        val info = MediaCodec.BufferInfo()
        while (true) {
            val read = extractor.readSampleData(buffer, 0)
            if (read < 0) break
            val time = extractor.sampleTime
            if (time < 0) { extractor.advance(); continue }
            info.offset = 0
            info.size = read
            info.presentationTimeUs = time
            info.flags = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
            muxer.writeSampleData(outTrack, buffer, info)
            extractor.advance()
        }
    }

    private const val BufferSize = 4 * 1024 * 1024
}
