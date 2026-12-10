package com.animeneko.app;

import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.os.Build;
import android.util.Log;

public class DeviceCodecUtils {
    private static final String TAG = "DeviceCodecUtils";
    private static Boolean sAv1Supported = null;
    private static Boolean sHevcSupported = null;
    private static Boolean sDolbyVisionSupported = null;

    public static boolean isAv1Supported() {
        if (sAv1Supported != null) return sAv1Supported;
        sAv1Supported = hasDecoderForMime("video/av01");
        Log.d(TAG, "Device AV1 Hardware Decoder Supported: " + sAv1Supported);
        return sAv1Supported;
    }

    public static boolean isHevcSupported() {
        if (sHevcSupported != null) return sHevcSupported;
        sHevcSupported = hasDecoderForMime("video/hevc");
        return sHevcSupported;
    }

    public static boolean isDolbyVisionSupported() {
        if (sDolbyVisionSupported != null) return sDolbyVisionSupported;
        sDolbyVisionSupported = hasDecoderForMime("video/dolby-vision");
        return sDolbyVisionSupported;
    }

    private static boolean hasDecoderForMime(String mimeType) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                MediaCodecList mcl = new MediaCodecList(MediaCodecList.REGULAR_CODECS);
                MediaCodecInfo[] codecInfos = mcl.getCodecInfos();
                for (MediaCodecInfo info : codecInfos) {
                    if (info.isEncoder()) continue;
                    for (String type : info.getSupportedTypes()) {
                        if (type.equalsIgnoreCase(mimeType)) {
                            return true;
                        }
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Failed checking codec for: " + mimeType, e);
        }
        return false;
    }

    /**
     * Kiểm tra bản torrent có nguy cơ không decode được trên TV này không
     */
    public static String getCodecWarning(String title) {
        if (title == null || title.isEmpty()) return null;
        String t = title.toUpperCase();
        
        // 1. AV1 Check
        if ((t.contains("AV1") || t.contains("AV01")) && !isAv1Supported()) {
            return "TV kén AV1";
        }

        // 2. Dolby Vision Check (Profile 5 không có HDR10 fallback)
        if ((t.contains("DV") || t.contains("DOVI") || t.contains("DOLBY VISION") || t.contains("DOLBYVISION")) 
                && !t.contains("HDR") && !isDolbyVisionSupported()) {
            return "TV kén DV";
        }

        // 3. DTS audio check
        if (t.contains("DTS-HD") || t.contains("DTS.HD") || t.contains("DTS-MA") || t.contains("DTS_HD") || t.contains("DTS")) {
            return "Âm thanh DTS";
        }

        return null;
    }

    /**
     * Điểm số tương thích phần cứng để ưu tiên bản chạy mượt nhất lên đầu
     */
    public static int getHardwareCompatibilityScore(String title) {
        if (title == null || title.isEmpty()) return 100;
        String t = title.toUpperCase();
        int score = 100;

        // Trừ điểm nếu TV không hỗ trợ AV1 mà bản là AV1
        if ((t.contains("AV1") || t.contains("AV01")) && !isAv1Supported()) {
            score -= 80;
        }

        // Trừ điểm nếu TV không hỗ trợ DV đơn thuần
        if ((t.contains("DV") || t.contains("DOVI")) && !t.contains("HDR") && !isDolbyVisionSupported()) {
            score -= 70;
        }

        // Trừ điểm nếu âm thanh là DTS (nhiều TV Android không giải mã được DTS)
        if (t.contains("DTS")) {
            score -= 30;
        }

        // Ưu tiên chuẩn AAC / AC3 / EAC3 (Dolby Digital Plus)
        if (t.contains("AAC") || t.contains("EAC3") || t.contains("DDP") || t.contains("AC3")) {
            score += 25;
        }

        // H.264 (x264/AVC) tương thích 100% tất cả TV
        if (t.contains("X264") || t.contains("H264") || t.contains("AVC")) {
            score += 20;
        }

        // 1080p chạy nhẹ nhàng hơn 4K bitrate khủng
        if (t.contains("1080P")) {
            score += 15;
        }

        return score;
    }
}
