/*
 * Copyright (C) 2016 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package androidx.media3.decoder.ffmpeg;

import android.view.Surface;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.decoder.VideoDecoderOutputBuffer;
import java.nio.ByteBuffer;

/**
 * FFmpeg video decoder.
 *
 * <p>This project only uses the FFmpeg audio renderer. {@code libffmpegJNI.so} registers its native
 * methods for this class unconditionally in {@code JNI_OnLoad}, so the class must exist with the
 * exact native method signatures below. If one is missing the library fails to load and FFmpeg
 * audio decoding is unavailable.
 */
@UnstableApi
public final class FfmpegVideoDecoder {

  private FfmpegVideoDecoder() {}

  private native long ffmpegInitialize(
      String codecName,
      byte[] extraData,
      byte[] extraData2,
      int parameter1,
      int parameter2,
      int parameter3,
      int parameter4,
      int parameter5,
      int parameter6,
      int parameter7,
      int parameter8,
      byte[] extraData3);

  private native long ffmpegReset(long context);

  private native void ffmpegRelease(long context);

  private native void ffmpegDetachSurface(long context);

  private native void ffmpegFlushSurface(long context);

  private native int ffmpegRedrawFrame(long context, Surface surface, int width, int height, long timeUs);

  private native void ffmpegReleaseFrame(long context);

  private native int ffmpegRenderFrame(
      long context,
      Surface surface,
      long timeUs,
      int width,
      int height,
      int colorInfo1,
      int colorInfo2,
      long colorInfo3,
      int flags);

  private native int ffmpegSendPacket(
      long context,
      ByteBuffer inputData,
      int inputPosition,
      int inputSize,
      byte[] sideData,
      int sideDataSize,
      int flags,
      long timeUs,
      int parameter1,
      int parameter2);

  private native int ffmpegSendEndOfStream(long context);

  private native int ffmpegGetSurfaceOutputStatus(long context);

  private native boolean ffmpegIsSurfaceOutputReady(long context);

  private native int ffmpegReceiveFrame(long context, int flags, VideoDecoderOutputBuffer outputBuffer);
}
