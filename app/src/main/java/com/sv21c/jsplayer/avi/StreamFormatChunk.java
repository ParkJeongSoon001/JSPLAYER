/*
 * Copyright 2022 The Android Open Source Project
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
package com.sv21c.jsplayer.avi;
import androidx.media3.extractor.avi.*;

import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.Log;
import androidx.media3.common.util.ParsableByteArray;
import androidx.media3.common.util.Util;
import com.google.common.collect.ImmutableList;

/** Holds the {@link Format} information contained in an STRF chunk. */
/* package */ final class StreamFormatChunk implements AviChunk {
  private static final String TAG = "StreamFormatChunk";

  @Nullable
  public static AviChunk parseFrom(int trackType, ParsableByteArray body) {
    if (trackType == C.TRACK_TYPE_VIDEO) {
      return parseBitmapInfoHeader(body);
    } else if (trackType == C.TRACK_TYPE_AUDIO) {
      return parseWaveFormatEx(body);
    } else {
      Log.w(
          TAG,
          "Ignoring strf box for unsupported track type: " + Util.getTrackTypeString(trackType));
      return null;
    }
  }

  public final Format format;

  public StreamFormatChunk(Format format) {
    this.format = format;
  }

  @Override
  public int getType() {
    return AviExtractor.FOURCC_strf;
  }

  @Nullable
  private static AviChunk parseBitmapInfoHeader(ParsableByteArray body) {
    int startPosition = body.getPosition();
    int biSize = body.readLittleEndianInt(); // BITMAPINFOHEADER.biSize
    int width = body.readLittleEndianInt();
    int height = body.readLittleEndianInt();
    body.skipBytes(4); // biPlanes (2 bytes), biBitCount (2 bytes).
    int compression = body.readLittleEndianInt();
    String mimeType = getMimeTypeFromCompression(compression);
    if (mimeType == null) {
      Log.w(TAG, "Ignoring track with unsupported compression " + compression);
      return null;
    }

    // BITMAPINFOHEADER 이후의 codec extra data 추출
    // DivX/Xvid: MPEG-4 VOL(Video Object Layer) 헤더 포함
    // H.264: SPS/PPS 포함 가능
    // 이 데이터 없이는 디코더가 프레임을 해석할 수 없어 크래시 발생
    body.setPosition(startPosition + biSize); // biSize 이후로 이동
    int extraDataSize = body.bytesLeft();
    byte[] codecExtraData = new byte[0];
    if (extraDataSize > 0) {
      codecExtraData = new byte[extraDataSize];
      body.readBytes(codecExtraData, /* offset= */ 0, extraDataSize);
      Log.i(TAG, "Video codec extra data extracted: " + extraDataSize + " bytes for " + mimeType);
    }

    // DivX/Xvid 등 MPEG-4 Part 2 코덱이면서 codec extra data가 없는 경우,
    // 첫 번째 프레임에서 VOL 헤더를 추출해야 할 수 있음 (AviExtractor에서 처리)
    Format.Builder formatBuilder = new Format.Builder();
    formatBuilder.setWidth(width).setHeight(height).setSampleMimeType(mimeType);
    if (codecExtraData.length > 0) {
      formatBuilder.setInitializationData(ImmutableList.of(codecExtraData));
      Log.i(TAG, "✅ initializationData set for " + mimeType + " (" + codecExtraData.length + " bytes)");
    } else {
      Log.w(TAG, "⚠️ No codec extra data for " + mimeType + " — decoder may fail on DivX/Xvid streams");
    }
    return new StreamFormatChunk(formatBuilder.build());
  }

  // Syntax defined by the WAVEFORMATEX structure. See
  // https://docs.microsoft.com/en-us/previous-versions/dd757713(v=vs.85).
  @Nullable
  private static AviChunk parseWaveFormatEx(ParsableByteArray body) {
    int formatTag = body.readLittleEndianUnsignedShort();
    @Nullable String mimeType = getMimeTypeFromTag(formatTag);
    if (mimeType == null) {
      Log.w(TAG, "Ignoring track with unsupported format tag " + formatTag);
      return null;
    }
    int channelCount = body.readLittleEndianUnsignedShort();
    int samplesPerSecond = body.readLittleEndianInt();
    body.skipBytes(6); // averageBytesPerSecond (4 bytes), nBlockAlign (2 bytes).
    int bitsPerSample = body.readLittleEndianUnsignedShort();
    int pcmEncoding = Util.getPcmEncoding(bitsPerSample);
    int cbSize = body.bytesLeft() > 0 ? body.readLittleEndianUnsignedShort() : 0;
    byte[] codecData = new byte[cbSize];
    body.readBytes(codecData, /* offset= */ 0, codecData.length);

    Format.Builder formatBuilder = new Format.Builder();
    formatBuilder
        .setSampleMimeType(mimeType)
        .setChannelCount(channelCount)
        .setSampleRate(samplesPerSecond);
    if (MimeTypes.AUDIO_RAW.equals(mimeType) && pcmEncoding != C.ENCODING_INVALID) {
      formatBuilder.setPcmEncoding(pcmEncoding);
    }
    if (MimeTypes.AUDIO_AAC.equals(mimeType) && codecData.length > 0) {
      formatBuilder.setInitializationData(ImmutableList.of(codecData));
    }
    // WMA 코덱 데이터 전달 (FFmpeg WMA 디코더에 필요)
    if ("audio/x-ms-wma".equals(mimeType) && codecData.length > 0) {
      formatBuilder.setInitializationData(ImmutableList.of(codecData));
    }
    return new StreamFormatChunk(formatBuilder.build());
  }

  @Nullable
  private static String getMimeTypeFromTag(int tag) {
    switch (tag) {
      case 0x1: // WAVE_FORMAT_PCM
        return MimeTypes.AUDIO_RAW;
      case 0x02: // WAVE_FORMAT_ADPCM (MS ADPCM)
        // MS ADPCM은 압축 포맷이므로 AUDIO_RAW로 매핑하면 깨진 소리 발생.
        // 대부분의 기기에서 디코더가 없으므로 MPEG으로 매핑하여 graceful 실패 유도.
        // FFmpeg 커스텀 빌드에 adpcm_ms 포함 시 별도 MIME 사용 가능.
        return MimeTypes.AUDIO_MPEG; // graceful fallback: 재생 실패보다 무음이 나음
      case 0x06: // WAVE_FORMAT_ALAW
        return MimeTypes.AUDIO_ALAW;
      case 0x07: // WAVE_FORMAT_MULAW
        return MimeTypes.AUDIO_MLAW;
      case 0x11: // WAVE_FORMAT_IMA_ADPCM (DVI ADPCM)
        // IMA ADPCM도 압축 포맷. MS ADPCM과 동일한 이유로 수정.
        return MimeTypes.AUDIO_MPEG; // graceful fallback
      case 0x50: // WAVE_FORMAT_MPEG (MPEG Layer 1/2)
        return MimeTypes.AUDIO_MPEG;
      case 0x55: // WAVE_FORMAT_MPEGLAYER3
        return MimeTypes.AUDIO_MPEG;
      case 0xff: // WAVE_FORMAT_AAC
        return MimeTypes.AUDIO_AAC;
      case 0x160: // WAVE_FORMAT_WMAV1
      case 0x161: // WAVE_FORMAT_WMAV2
      case 0x162: // WAVE_FORMAT_WMAPRO
      case 0x163: // WAVE_FORMAT_WMALOSSLESS
        return "audio/x-ms-wma"; // FFmpeg WMA 디코더 사용
      case 0x2000: // WAVE_FORMAT_DVM - AC3
        return MimeTypes.AUDIO_AC3;
      case 0x2001: // WAVE_FORMAT_DTS2
        return MimeTypes.AUDIO_DTS;
      case 0xFFFE: // WAVE_FORMAT_EXTENSIBLE
        return MimeTypes.AUDIO_RAW; // 확장 포맷, 대부분 PCM 기반
      default:
        Log.w(TAG, "Unknown audio format tag: 0x" + Integer.toHexString(tag)
            + " (decimal: " + tag + ")");
        return null;
    }
  }

  @Nullable
  private static String getMimeTypeFromCompression(int compression) {
    switch (compression) {
      case 0x3134504d: // MP41 (MS MPEG-4 v1)
        return MimeTypes.VIDEO_MP4V;
      case 0x3234504d: // MP42
        return MimeTypes.VIDEO_MP42;
      case 0x3334504d: // MP43
        return MimeTypes.VIDEO_MP43;
      case 0x34363248: // H264
      case 0x31637661: // avc1
      case 0x31435641: // AVC1
        return MimeTypes.VIDEO_H264;
      case 0x44495633: // 3VID
      case 0x33564944: // DIV3
      case 0x34564944: // DIV4
      case 0x35564944: // DIV5
      case 0x36564944: // DIV6
      case 0x78766964: // divx
      case 0x58564944: // DIVX
      case 0x30355844: // DX50
      case 0x34504d46: // FMP4
      case 0x64697678: // xvid
      case 0x44495658: // XVID
        return MimeTypes.VIDEO_MP4V;
      case 0x47504a4d: // MJPG
      case 0x67706a6d: // mjpg
        return MimeTypes.VIDEO_MJPEG;
      // --- MPEG-1/2 ---
      case 0x3147504d: // MPG1
      case 0x3167706d: // mpg1
        return MimeTypes.VIDEO_MPEG;
      case 0x3247504d: // MPG2
      case 0x3267706d: // mpg2
      case 0x4745504d: // MPEG
        return MimeTypes.VIDEO_MPEG2;
      // --- H.263 ---
      case 0x33363248: // H263
      case 0x33363268: // h263
      case 0x33363273: // s263
        return MimeTypes.VIDEO_H263;
      // --- WMV (Windows Media Video) ---
      case 0x31564d57: // WMV1
      case 0x32564d57: // WMV2
      case 0x33564d57: // WMV3
        return "video/x-ms-wmv"; // FFmpeg WMV 디코더 사용
      // --- VP6 (On2/Flash) ---
      case 0x30365056: // VP60
      case 0x31365056: // VP61
      case 0x32365056: // VP62
        return "video/x-vnd.on2.vp6"; // FFmpeg VP6 디코더 사용
      // --- Flash Video ---
      case 0x31564c46: // FLV1 (Sorenson Spark / H.263 variant)
        return MimeTypes.VIDEO_H263;
      default:
        // 인식되지 않는 코덱의 FourCC를 디버그 로그에 출력
        char[] chars = new char[4];
        chars[0] = (char)(compression & 0xFF);
        chars[1] = (char)((compression >> 8) & 0xFF);
        chars[2] = (char)((compression >> 16) & 0xFF);
        chars[3] = (char)((compression >> 24) & 0xFF);
        Log.w(TAG, "Unknown video FourCC: " + new String(chars)
            + " (0x" + Integer.toHexString(compression) + ")");
        return null;
    }
  }
}
