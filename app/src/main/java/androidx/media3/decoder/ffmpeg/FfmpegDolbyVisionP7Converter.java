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

import androidx.media3.common.util.UnstableApi;
import java.nio.ByteBuffer;

/**
 * Dolby Vision profile 7 converter.
 *
 * <p>This project only uses the FFmpeg audio renderer. {@code libffmpegJNI.so} registers its native
 * methods for this class unconditionally in {@code JNI_OnLoad}, so the class must exist with the
 * exact native method signatures below. If one is missing the library fails to load and FFmpeg
 * audio decoding is unavailable.
 */
@UnstableApi
public final class FfmpegDolbyVisionP7Converter {

  private FfmpegDolbyVisionP7Converter() {}

  private native boolean ffmpegIsDolbyVisionP7ConversionAvailable(int flags);

  private native long ffmpegCreateDolbyVisionP7Converter(
      int width, int height, boolean flag, byte[] metadata);

  private native int ffmpegConvertDolbyVisionP7(
      long context, ByteBuffer inputData, int width, int height);

  private native void ffmpegFlushDolbyVisionP7Converter(long context);

  private native void ffmpegReleaseDolbyVisionP7Converter(long context);
}
