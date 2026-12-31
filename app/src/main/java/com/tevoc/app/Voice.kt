package com.tevoc.app

import android.media.*
import java.io.File
import java.nio.ByteOrder

private const val RATE = 48000

/** MP3 to mono 48 kHz OGG/Opus. Returns the duration in seconds. */
fun encodeVoice(input: File, output: File): Int {
    val extractor = MediaExtractor().apply { setDataSource(input.path) }
    val source = extractor.getTrackFormat(0)
    extractor.selectTrack(0)
    val decoder = MediaCodec.createDecoderByType(source.getString(MediaFormat.KEY_MIME)!!)
    decoder.configure(source, null, null, 0)
    val target = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, RATE, 1)
    target.setInteger(MediaFormat.KEY_BIT_RATE, 48000)
    target.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32768)
    val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS)
    encoder.configure(target, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
    val muxer = MediaMuxer(output.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG)
    decoder.start(); encoder.start()

    var rate = source.getInteger(MediaFormat.KEY_SAMPLE_RATE)
    var channels = source.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
    val queue = ArrayDeque<ShortArray>()  // resampled audio waiting for the encoder
    var used = 0              // samples taken from the first chunk
    var next = 0.0            // resampler position
    var written = 0L
    var inputDone = false
    var decodeDone = false
    var sentEnd = false
    var encodeDone = false
    var track = -1
    val info = MediaCodec.BufferInfo()
    // Never block on one codec while the other has work: waiting here made conversion very slow
    try {
        while (!encodeDone) {
            var moved = false
            while (!inputDone) {
                val i = decoder.dequeueInputBuffer(0)
                if (i < 0) break
                moved = true
                val size = extractor.readSampleData(decoder.getInputBuffer(i)!!, 0)
                if (size < 0) {
                    decoder.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    inputDone = true
                } else {
                    decoder.queueInputBuffer(i, 0, size, extractor.sampleTime, 0)
                    extractor.advance()
                }
            }
            while (!decodeDone && queue.size < 32) {
                val o = decoder.dequeueOutputBuffer(info, 0)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    rate = decoder.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = decoder.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (o >= 0) {
                    moved = true
                    val buffer = decoder.getOutputBuffer(o)!!
                    buffer.position(info.offset); buffer.limit(info.offset + info.size)
                    val s = buffer.order(ByteOrder.nativeOrder()).asShortBuffer()
                    val raw = ShortArray(s.remaining())
                    s.get(raw)
                    val mono = ShortArray(raw.size / channels) { f ->
                        var sum = 0
                        for (c in 0 until channels) sum += raw[f * channels + c]
                        (sum / channels).toShort()
                    }
                    val step = rate.toDouble() / RATE
                    val count = maxOf(0, kotlin.math.ceil((mono.size - next) / step).toInt())
                    if (count > 0) queue.addLast(ShortArray(count) { mono[minOf((next + it * step).toInt(), mono.size - 1)] })
                    next += count * step - mono.size
                    decodeDone = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    decoder.releaseOutputBuffer(o, false)
                } else break
            }
            while (!sentEnd && (queue.isNotEmpty() || decodeDone)) {
                val i = encoder.dequeueInputBuffer(0)
                if (i < 0) break
                moved = true
                val buffer = encoder.getInputBuffer(i)!!.order(ByteOrder.nativeOrder())
                buffer.clear()
                val shorts = buffer.asShortBuffer()
                while (shorts.hasRemaining() && queue.isNotEmpty()) {
                    val chunk = queue.first()
                    val n = minOf(chunk.size - used, shorts.remaining())
                    shorts.put(chunk, used, n)
                    used += n
                    if (used == chunk.size) { queue.removeFirst(); used = 0 }
                }
                val count = shorts.position()
                sentEnd = decodeDone && queue.isEmpty()
                encoder.queueInputBuffer(i, 0, count * 2, written * 1_000_000 / RATE,
                    if (sentEnd) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                written += count
            }
            while (true) {
                val o = encoder.dequeueOutputBuffer(info, if (moved) 0L else 2000L)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = muxer.addTrack(encoder.outputFormat); muxer.start()
                } else if (o >= 0) {
                    moved = true
                    if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0)
                        muxer.writeSampleData(track, encoder.getOutputBuffer(o)!!, info)
                    encoder.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) { encodeDone = true; break }
                } else break
            }
        }
        muxer.stop()
    } finally {
        muxer.release(); decoder.release(); encoder.release(); extractor.release()
    }
    require(written > 0) { "Audio kosong" }
    return maxOf(1, (written / RATE).toInt())
}
