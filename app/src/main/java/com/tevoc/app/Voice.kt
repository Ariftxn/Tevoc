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
    val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS)
    encoder.configure(target, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
    val muxer = MediaMuxer(output.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG)
    decoder.start(); encoder.start()

    var rate = source.getInteger(MediaFormat.KEY_SAMPLE_RATE)
    var channels = source.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
    var pcm = ShortArray(0)   // resampled audio waiting for the encoder
    var used = 0
    var next = 0.0            // resampler position
    var written = 0L
    var inputDone = false
    var decodeDone = false
    var encodeDone = false
    var track = -1
    val info = MediaCodec.BufferInfo()
    try {
        while (!encodeDone) {
            if (!inputDone) {
                val i = decoder.dequeueInputBuffer(10000)
                if (i >= 0) {
                    val size = extractor.readSampleData(decoder.getInputBuffer(i)!!, 0)
                    if (size < 0) {
                        decoder.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        decoder.queueInputBuffer(i, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            if (!decodeDone && used >= pcm.size) {
                val o = decoder.dequeueOutputBuffer(info, 10000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    rate = decoder.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = decoder.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (o >= 0) {
                    val buffer = decoder.getOutputBuffer(o)!!
                    buffer.position(info.offset); buffer.limit(info.offset + info.size)
                    val s = buffer.order(ByteOrder.nativeOrder()).asShortBuffer()
                    val mono = ShortArray(s.remaining() / channels) { f ->
                        var sum = 0
                        for (c in 0 until channels) sum += s.get(f * channels + c)
                        (sum / channels).toShort()
                    }
                    val step = rate.toDouble() / RATE
                    val out = ArrayList<Short>()
                    while (next < mono.size) { out.add(mono[next.toInt()]); next += step }
                    next -= mono.size
                    pcm = out.toShortArray(); used = 0
                    decodeDone = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    decoder.releaseOutputBuffer(o, false)
                }
            }
            if (used < pcm.size || decodeDone) {
                val i = encoder.dequeueInputBuffer(10000)
                if (i >= 0) {
                    val buffer = encoder.getInputBuffer(i)!!.order(ByteOrder.nativeOrder())
                    buffer.clear()
                    val count = minOf(pcm.size - used, buffer.remaining() / 2)
                    buffer.asShortBuffer().put(pcm, used, count)
                    val end = decodeDone && used + count >= pcm.size
                    encoder.queueInputBuffer(i, 0, count * 2, written * 1_000_000 / RATE,
                        if (end) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                    used += count; written += count
                    if (end) { decodeDone = false; used = Int.MAX_VALUE; inputDone = true }
                }
            }
            while (true) {
                val o = encoder.dequeueOutputBuffer(info, 0)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = muxer.addTrack(encoder.outputFormat); muxer.start()
                } else if (o >= 0) {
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
