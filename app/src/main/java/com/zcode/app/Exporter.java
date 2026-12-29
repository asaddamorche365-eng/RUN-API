package com.zcode.app;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.*;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.ArrayList;

// Motion Studio MP4: player frames -> H.264, the imported voice -> AAC, muxed. Use from one thread.
class Exporter {
    static final int FPS = 30;
    private final File out;
    private final ArrayList<byte[]> audio = new ArrayList<>();
    private final ArrayList<MediaCodec.BufferInfo> audioInfo = new ArrayList<>();
    private final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
    private MediaFormat audioFormat;
    private MediaCodec video;
    private MediaMuxer muxer;
    private int videoTrack = -1, frames, width, height;
    private int[] pixels;

    private final double[] times;  // sound effect cues
    private final byte[][] sounds; // their 16-bit mono WAV files
    private final double seconds;  // video length

    // voice may be null: effects only, or a silent video
    Exporter(File voice, File out, double[] times, byte[][] sounds, double seconds) throws IOException {
        this.out = out;
        this.times = times;
        this.sounds = sounds;
        this.seconds = seconds;
        if (voice != null || times.length > 0) encodeAudio(voice);
    }

    void frame(Bitmap b) throws IOException {
        if (video == null) start(b.getWidth(), b.getHeight());
        if (b.getWidth() != width || b.getHeight() != height) throw new IOException("frame size bodle gese");
        int i;
        while ((i = video.dequeueInputBuffer(10000)) < 0) drain(false);
        fill(video.getInputImage(i), b);
        video.queueInputBuffer(i, 0, width * height * 3 / 2, frames++ * 1000000L / FPS, 0);
        drain(false);
    }

    void finish() throws IOException {
        if (video == null) throw new IOException("frame nai");
        int i;
        while ((i = video.dequeueInputBuffer(10000)) < 0) drain(false);
        video.queueInputBuffer(i, 0, 0, frames * 1000000L / FPS, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
        drain(true);
        muxer.stop();
        release();
    }

    void release() {
        try { if (video != null) video.release(); } catch (Exception ignored) { }
        try { if (muxer != null) muxer.release(); } catch (Exception ignored) { }
        video = null;
        muxer = null;
    }

    private void start(int w, int h) throws IOException {
        width = w;
        height = h;
        pixels = new int[w * h];
        MediaFormat f = MediaFormat.createVideoFormat("video/avc", w, h);
        f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
        f.setInteger(MediaFormat.KEY_BIT_RATE, 6000000);
        f.setInteger(MediaFormat.KEY_FRAME_RATE, FPS);
        f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
        f.setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT601_NTSC);
        f.setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED);
        video = MediaCodec.createEncoderByType("video/avc");
        video.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        video.start();
        muxer = new MediaMuxer(out.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
    }

    private void drain(boolean end) throws IOException {
        long deadline = System.currentTimeMillis() + 20000;
        while (true) {
            int i = video.dequeueOutputBuffer(info, end ? 10000 : 0);
            if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                videoTrack = muxer.addTrack(video.getOutputFormat());
                int audioTrack = audioFormat == null ? -1 : muxer.addTrack(audioFormat);
                muxer.start();
                for (int k = 0; k < audio.size(); k++)
                    muxer.writeSampleData(audioTrack, ByteBuffer.wrap(audio.get(k)), audioInfo.get(k));
            } else if (i >= 0) {
                if (info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0)
                    muxer.writeSampleData(videoTrack, video.getOutputBuffer(i), info);
                video.releaseOutputBuffer(i, false);
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return;
            } else if (!end) {
                return;
            } else if (System.currentTimeMillis() > deadline) {
                throw new IOException("encoder atke gese");
            }
        }
    }

    // ARGB -> BT.601 limited YUV420, honouring whatever plane layout the encoder has
    private void fill(Image image, Bitmap b) {
        b.getPixels(pixels, 0, width, 0, 0, width, height);
        Image.Plane[] p = image.getPlanes();
        ByteBuffer yb = p[0].getBuffer(), ub = p[1].getBuffer(), vb = p[2].getBuffer();
        int yr = p[0].getRowStride(), ys = p[0].getPixelStride();
        int ur = p[1].getRowStride(), us = p[1].getPixelStride(), vr = p[2].getRowStride(), vs = p[2].getPixelStride();
        byte[] line = new byte[(width - 1) * ys + 1];
        for (int y = 0; y < height; y++) {
            for (int x = 0, at = y * width; x < width; x++, at++) {
                int c = pixels[at], r = c >> 16 & 255, g = c >> 8 & 255, bl = c & 255;
                line[x * ys] = (byte) ((66 * r + 129 * g + 25 * bl + 128 >> 8) + 16);
                if ((x & 1) == 0 && (y & 1) == 0) {
                    ub.put((y >> 1) * ur + (x >> 1) * us, (byte) ((-38 * r - 74 * g + 112 * bl + 128 >> 8) + 128));
                    vb.put((y >> 1) * vr + (x >> 1) * vs, (byte) ((112 * r - 94 * g - 18 * bl + 128 >> 8) + 128));
                }
            }
            yb.position(y * yr);
            yb.put(line);
        }
    }

    // voice (or silence) plus the effects, as AAC
    private void encodeAudio(File voice) throws IOException {
        if (voice != null) decode(voice);
        else encode(mix(new byte[(int) (Math.min(600, seconds) * 48000) * 2], 48000, 1), 48000, 1);
    }

    private static int le(byte[] a, int at, int bytes) {
        int v = 0;
        for (int i = 0; i < bytes; i++) v |= (a[at + i] & 255) << 8 * i;
        return v;
    }

    private byte[] mix(byte[] pcm, int rate, int channels) throws IOException {
        for (int k = 0; k < times.length; k++) {
            byte[] w = sounds[k];
            int at = 12, from = 0, size = 0, wavRate = 0;
            while (at + 8 <= w.length) { // walk the WAV chunks
                String id = new String(w, at, 4, "US-ASCII");
                int n = le(w, at + 4, 4);
                if (id.equals("fmt ")) wavRate = le(w, at + 12, 4);
                if (id.equals("data")) { from = at + 8; size = Math.min(n, w.length - from); }
                at += 8 + n + (n & 1);
            }
            if (wavRate <= 0 || size <= 0) continue;
            int start = (int) (times[k] * rate), length = (int) ((long) (size / 2) * rate / wavRate);
            for (int i = 0; i < length && (start + i + 1) * channels * 2 <= pcm.length; i++) {
                int v = (short) le(w, from + 2 * (int) ((long) i * wavRate / rate), 2) / 2; // quieter than the voice
                for (int ch = 0; ch < channels; ch++) {
                    int p = ((start + i) * channels + ch) * 2;
                    int sum = Math.max(-32768, Math.min(32767, (short) le(pcm, p, 2) + v));
                    pcm[p] = (byte) sum;
                    pcm[p + 1] = (byte) (sum >> 8);
                }
            }
        }
        return pcm;
    }

    // decode the whole voice file to PCM (a short voice-over fits in memory)
    private void decode(File voice) throws IOException {
        MediaExtractor ex = new MediaExtractor();
        ByteArrayOutputStream pcm = new ByteArrayOutputStream();
        int rate, channels;
        try {
            ex.setDataSource(voice.getPath());
            MediaFormat in = null;
            for (int t = 0; t < ex.getTrackCount() && in == null; t++) {
                MediaFormat f = ex.getTrackFormat(t);
                if (f.getString(MediaFormat.KEY_MIME).startsWith("audio/")) { in = f; ex.selectTrack(t); }
            }
            if (in == null) throw new IOException("audio file porte parlam na");
            rate = in.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            channels = in.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            String mime = in.getString(MediaFormat.KEY_MIME);
            if (mime.equals("audio/raw")) { // WAV: already PCM
                if (in.containsKey(MediaFormat.KEY_PCM_ENCODING) && in.getInteger(MediaFormat.KEY_PCM_ENCODING) != AudioFormat.ENCODING_PCM_16BIT)
                    throw new IOException("16-bit WAV ba MP3 dao");
                ByteBuffer b = ByteBuffer.allocate(1 << 20);
                for (int n; (n = ex.readSampleData(b, 0)) >= 0; ex.advance()) { add(pcm, b, 0, n); b.clear(); }
            } else {
                MediaCodec dec = MediaCodec.createDecoderByType(mime);
                try {
                    dec.configure(in, null, null, 0);
                    dec.start();
                    boolean fed = false;
                    long deadline = System.currentTimeMillis() + 60000;
                    while (true) {
                        if (System.currentTimeMillis() > deadline) throw new IOException("audio decode atke gese");
                        int i = fed ? -1 : dec.dequeueInputBuffer(5000);
                        if (i >= 0) {
                            int n = ex.readSampleData(dec.getInputBuffer(i), 0);
                            fed = n < 0;
                            dec.queueInputBuffer(i, 0, Math.max(0, n), fed ? 0 : ex.getSampleTime(), fed ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                            if (!fed) ex.advance();
                        }
                        int o = dec.dequeueOutputBuffer(info, 5000);
                        if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            rate = dec.getOutputFormat().getInteger(MediaFormat.KEY_SAMPLE_RATE);
                            channels = dec.getOutputFormat().getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                        } else if (o >= 0) {
                            add(pcm, dec.getOutputBuffer(o), info.offset, info.size);
                            dec.releaseOutputBuffer(o, false);
                            if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                        }
                    }
                } finally {
                    dec.release();
                }
            }
        } finally {
            ex.release();
        }
        if (channels > 2) throw new IOException("mono ba stereo audio dao");

        // effects after the last word still need room
        int bytes = (int) (Math.min(600, seconds) * rate) * channels * 2;
        byte[] data = pcm.toByteArray();
        if (data.length < bytes) data = java.util.Arrays.copyOf(data, bytes);
        encode(mix(data, rate, channels), rate, channels);
    }

    private void encode(byte[] data, int rate, int channels) throws IOException {
        MediaFormat f = MediaFormat.createAudioFormat("audio/mp4a-latm", rate, channels);
        f.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        f.setInteger(MediaFormat.KEY_BIT_RATE, 64000 * channels);
        MediaCodec enc = MediaCodec.createEncoderByType("audio/mp4a-latm");
        try {
            enc.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            enc.start();
            int at = 0, frameSize = 2 * channels;
            boolean fed = false;
            long deadline = System.currentTimeMillis() + 60000;
            while (true) {
                if (System.currentTimeMillis() > deadline) throw new IOException("audio encode atke gese");
                int i = fed ? -1 : enc.dequeueInputBuffer(5000);
                if (i >= 0) {
                    ByteBuffer b = enc.getInputBuffer(i);
                    b.clear();
                    int n = Math.min(b.remaining() / frameSize * frameSize, data.length - at);
                    b.put(data, at, n);
                    long time = at / frameSize * 1000000L / rate;
                    at += n;
                    fed = at >= data.length;
                    enc.queueInputBuffer(i, 0, n, time, fed ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                }
                int o = enc.dequeueOutputBuffer(info, 5000);
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    audioFormat = enc.getOutputFormat();
                } else if (o >= 0) {
                    if (info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        byte[] sample = new byte[info.size];
                        ByteBuffer b = enc.getOutputBuffer(o);
                        b.position(info.offset);
                        b.get(sample);
                        MediaCodec.BufferInfo n = new MediaCodec.BufferInfo();
                        n.set(0, info.size, info.presentationTimeUs, info.flags & MediaCodec.BUFFER_FLAG_KEY_FRAME);
                        audio.add(sample);
                        audioInfo.add(n);
                    }
                    enc.releaseOutputBuffer(o, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                }
            }
        } finally {
            enc.release();
        }
    }

    private static void add(ByteArrayOutputStream pcm, ByteBuffer b, int offset, int size) throws IOException {
        byte[] a = new byte[size];
        b.limit(offset + size);
        b.position(offset);
        b.get(a);
        pcm.write(a);
        if (pcm.size() > 120000000) throw new IOException("audio onek lomba");
    }

    static Uri toDownloads(Context context, File file, String name, String mime) throws IOException {
        ContentResolver r = context.getContentResolver();
        ContentValues v = new ContentValues();
        v.put(MediaStore.Downloads.DISPLAY_NAME, name);
        v.put(MediaStore.Downloads.MIME_TYPE, mime);
        v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
        v.put(MediaStore.Downloads.IS_PENDING, 1);
        Uri uri = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
        if (uri == null) throw new IOException("Downloads e save hoy nai");
        try (InputStream in = new FileInputStream(file); OutputStream o = r.openOutputStream(uri)) {
            byte[] b = new byte[65536];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
        } catch (IOException e) {
            r.delete(uri, null, null);
            throw e;
        }
        v.clear();
        v.put(MediaStore.Downloads.IS_PENDING, 0);
        r.update(uri, v, null, null);
        return uri;
    }
}
