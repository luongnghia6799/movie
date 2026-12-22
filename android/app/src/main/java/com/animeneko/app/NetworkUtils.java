package com.animeneko.app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.cert.X509Certificate;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSession;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

public class NetworkUtils {
    private static final int CONNECT_TIMEOUT_MS = 10000;
    private static final int READ_TIMEOUT_MS = 12000;
    private static final int MAX_IMAGE_BYTES = 3 * 1024 * 1024; // 3 MB safety cap per image
    private static final int DEFAULT_POSTER_WIDTH = 180;
    private static final int DEFAULT_POSTER_HEIGHT = 270;
    private static final int BACKDROP_MAX_WIDTH = 240;
    private static final int BACKDROP_MAX_HEIGHT = 135;

    private static final java.util.concurrent.ThreadFactory BG_THREAD_FACTORY = new java.util.concurrent.ThreadFactory() {
        @Override
        public Thread newThread(final Runnable r) {
            Thread t = new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                    } catch (Throwable ignored) {}
                    r.run();
                }
            });
            t.setDaemon(true);
            return t;
        }
    };

    // Separate executor for JSON/API requests so image downloads never starve API calls
    private static final ExecutorService apiExecutor = Executors.newFixedThreadPool(3, BG_THREAD_FACTORY);

    // Low-concurrency background-priority image executor (2 threads) so TV UI & RenderThread always keep 60fps priority
    private static final LinkedBlockingDeque<Runnable> imageQueue = new LinkedBlockingDeque<>();
    private static final ThreadPoolExecutor imageExecutor = new ThreadPoolExecutor(
            2, 2,
            30L, TimeUnit.SECONDS,
            imageQueue,
            BG_THREAD_FACTORY
    );

    // Single background-priority thread for blur work so rapid D-pad navigation never spawns unbounded threads
    private static final ExecutorService blurExecutor = Executors.newSingleThreadExecutor(BG_THREAD_FACTORY);
    private static final AtomicInteger backdropRequestGen = new AtomicInteger(0);

    // Short-lived in-memory JSON cache (60s TTL, max 24 entries) for instant tab/detail revisits
    private static class CachedJson {
        final String body;
        final long timestamp;
        CachedJson(String body, long timestamp) {
            this.body = body;
            this.timestamp = timestamp;
        }
    }
    private static final long JSON_CACHE_TTL_MS = 60_000L;
    private static final LruCache<String, CachedJson> jsonCache = new LruCache<>(24);

    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> memoryCache;
    private static final LruCache<String, Bitmap> blurCache;

    static {
        // Cap memory cache to 1/12th of max heap, and at most 14 MB for 1GB RAM Android TVs
        final int maxMemoryKb = (int) (Runtime.getRuntime().maxMemory() / 1024);
        final int cacheSizeKb = Math.min(maxMemoryKb / 12, 14 * 1024);

        memoryCache = new LruCache<String, Bitmap>(Math.max(cacheSizeKb, 4 * 1024)) {
            @Override
            protected int sizeOf(String key, Bitmap bitmap) {
                if (bitmap == null || bitmap.isRecycled()) return 0;
                return Math.max(1, bitmap.getByteCount() / 1024);
            }
        };

        // Tiny cache for blurred backdrops (each blurred bitmap is ~128x72 RGB_565 ~= 18 KB)
        blurCache = new LruCache<String, Bitmap>(2 * 1024) {
            @Override
            protected int sizeOf(String key, Bitmap bitmap) {
                if (bitmap == null || bitmap.isRecycled()) return 0;
                return Math.max(1, bitmap.getByteCount() / 1024);
            }
        };
    }

    public static void clearPendingImageLoads() {
        try {
            imageQueue.clear();
        } catch (Throwable ignored) {}
    }

    public static void trimMemoryCache(boolean clearAll) {
        try {
            if (clearAll) {
                memoryCache.evictAll();
                blurCache.evictAll();
            } else {
                memoryCache.trimToSize(memoryCache.maxSize() / 2);
                blurCache.trimToSize(blurCache.maxSize() / 2);
            }
        } catch (Throwable ignored) {}
    }

    public static void disableSSLCertificateChecking() {
        try {
            TrustManager[] trustAllCerts = new TrustManager[] {
                new X509TrustManager() {
                    public java.security.cert.X509Certificate[] getAcceptedIssuers() {
                        return null;
                    }
                    public void checkClientTrusted(X509Certificate[] certs, String authType) {}
                    public void checkServerTrusted(X509Certificate[] certs, String authType) {}
                }
            };

            SSLContext sc = SSLContext.getInstance("SSL");
            sc.init(null, trustAllCerts, new java.security.SecureRandom());
            HttpsURLConnection.setDefaultSSLSocketFactory(sc.getSocketFactory());
            HttpsURLConnection.setDefaultHostnameVerifier(new HostnameVerifier() {
                public boolean verify(String hostname, SSLSession session) {
                    return true;
                }
            });
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public interface Callback<T> {
        void onSuccess(T result);
        void onFailure(Exception e);
    }

    public static String fetchString(String urlString) {
        HttpURLConnection urlConnection = null;
        BufferedReader reader = null;
        try {
            URL url = new URL(urlString);
            urlConnection = (HttpURLConnection) url.openConnection();
            urlConnection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            urlConnection.setReadTimeout(READ_TIMEOUT_MS);
            urlConnection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36");

            InputStream in = urlConnection.getInputStream();
            reader = new BufferedReader(new InputStreamReader(in));
            StringBuilder result = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                result.append(line);
            }
            return result.toString();
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        } finally {
            if (reader != null) {
                try { reader.close(); } catch (Exception e) {}
            }
            if (urlConnection != null) {
                urlConnection.disconnect();
            }
        }
    }

    public static void fetchJson(final String urlString, final Callback<String> callback) {
        if (urlString == null || urlString.isEmpty()) return;
        CachedJson cached = jsonCache.get(urlString);
        if (cached != null && (System.currentTimeMillis() - cached.timestamp) < JSON_CACHE_TTL_MS) {
            final String cachedBody = cached.body;
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    callback.onSuccess(cachedBody);
                }
            });
            return;
        }
        apiExecutor.execute(new Runnable() {
            @Override
            public void run() {
                HttpURLConnection urlConnection = null;
                BufferedReader reader = null;
                InputStream in = null;
                try {
                    URL url = new URL(urlString);
                    urlConnection = (HttpURLConnection) url.openConnection();
                    urlConnection.setConnectTimeout(CONNECT_TIMEOUT_MS);
                    urlConnection.setReadTimeout(READ_TIMEOUT_MS);
                    urlConnection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36");

                    in = urlConnection.getInputStream();
                    reader = new BufferedReader(new InputStreamReader(in));
                    StringBuilder result = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        result.append(line);
                    }

                    final String response = result.toString();
                    if (response.length() > 2 && response.length() < 512 * 1024) {
                        jsonCache.put(urlString, new CachedJson(response, System.currentTimeMillis()));
                    }
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            callback.onSuccess(response);
                        }
                    });
                } catch (final Exception e) {
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            callback.onFailure(e);
                        }
                    });
                } finally {
                    if (reader != null) {
                        try { reader.close(); } catch (Exception e) {}
                    }
                    if (in != null) {
                        try { in.close(); } catch (Exception e) {}
                    }
                    if (urlConnection != null) {
                        urlConnection.disconnect();
                    }
                }
            }
        });
    }

    /**
     * Loads a crisp hero backdrop masked with smooth alpha feathers on the left & bottom
     * so it reveals sharp detail ONLY in the top-right spotlight while blending seamlessly
     * into the blurred full-screen backdrop around the left text & bottom poster rows.
     */
    public static void loadFeatheredHeroSpotlight(final String urlString, final ImageView targetView) {
        if (targetView == null || urlString == null || urlString.trim().isEmpty()) return;
        targetView.setTag(urlString);
        final WeakReference<ImageView> viewRef = new WeakReference<>(targetView);

        imageExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    byte[] imageBytes = downloadBytesCapped(urlString, MAX_IMAGE_BYTES);
                    if (imageBytes == null || imageBytes.length == 0) return;
                    // Decode at crisp 1280x720 HD so the top-right Hero Spotlight is razor-sharp on 1080p/4K TVs
                    Bitmap src = decodeSampledBitmapFromByteArray(imageBytes, 1280, 720);
                    if (src == null || src.isRecycled()) return;

                    int w = src.getWidth();
                    int h = src.getHeight();
                    Bitmap masked = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    android.graphics.Canvas canvas = new android.graphics.Canvas(masked);
                    canvas.drawBitmap(src, 0, 0, null);

                    android.graphics.Paint maskPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                    maskPaint.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN));

                    // 1. Horizontal feather: transparent on left (behind sidebar & hero title) -> sharp on right
                    maskPaint.setShader(new android.graphics.LinearGradient(
                            0, 0, w, 0,
                            new int[]{0x00000000, 0x00000000, 0xd8000000, 0xff000000},
                            new float[]{0f, 0.30f, 0.56f, 0.72f},
                            android.graphics.Shader.TileMode.CLAMP
                    ));
                    canvas.drawRect(0, 0, w, h, maskPaint);

                    // 2. Vertical feather: sharp in top hero zone -> transparent at bottom (behind poster rows)
                    maskPaint.setShader(new android.graphics.LinearGradient(
                            0, 0, 0, h,
                            new int[]{0xff000000, 0xff000000, 0x00000000, 0x00000000},
                            new float[]{0f, 0.44f, 0.70f, 1f},
                            android.graphics.Shader.TileMode.CLAMP
                    ));
                    canvas.drawRect(0, 0, w, h, maskPaint);

                    if (src != masked && !src.isRecycled()) {
                        src.recycle();
                    }

                    final Bitmap finalBm = masked;
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            ImageView iv = viewRef.get();
                            if (iv != null && urlString.equals(iv.getTag()) && !finalBm.isRecycled()) {
                                iv.setImageBitmap(finalBm);
                            }
                        }
                    });
                } catch (Throwable t) {
                    t.printStackTrace();
                }
            }
        });
    }

    public static void loadImage(final String urlString, final ImageView imageView) {
        loadImage(urlString, imageView, DEFAULT_POSTER_WIDTH, DEFAULT_POSTER_HEIGHT);
    }

    private static void applyBitmapToImageView(ImageView iv, Bitmap bm) {
        if (iv == null || bm == null || bm.isRecycled()) return;
        if (iv.getId() == R.id.moviePoster) {
            // Full rectangular poster: fastest opaque GPU blit with zero corner artifacts
            iv.setBackground(null);
        }
        iv.setImageBitmap(bm);
    }

    public static void loadImage(final String urlString, final ImageView imageView, final int reqWidth, final int reqHeight) {
        if (imageView == null) return;
        if (urlString == null || urlString.trim().isEmpty() || urlString.equalsIgnoreCase("null") || urlString.endsWith("/null") || urlString.endsWith("null")) {
            imageView.setTag(null);
            imageView.setImageBitmap(null);
            return;
        }
        imageView.setTag(urlString);

        // Check memory cache
        Bitmap cached = memoryCache.get(urlString);
        if (cached != null && !cached.isRecycled()) {
            applyBitmapToImageView(imageView, cached);
            return;
        }

        // Clear image to prevent showing stale bitmap
        imageView.setImageBitmap(null);

        final WeakReference<ImageView> imageViewRef = new WeakReference<>(imageView);

        imageExecutor.execute(new Runnable() {
            @Override
            public void run() {
                // Skip network work if ImageView was GC'd, detached, or reassigned
                ImageView ivBefore = imageViewRef.get();
                if (ivBefore == null || !urlString.equals(ivBefore.getTag())) {
                    return;
                }

                // Re-check cache in case an earlier queued task already downloaded this URL
                Bitmap cachedNow = memoryCache.get(urlString);
                if (cachedNow != null && !cachedNow.isRecycled()) {
                    final Bitmap bm = cachedNow;
                    mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            ImageView iv = imageViewRef.get();
                            if (iv != null && urlString.equals(iv.getTag()) && !bm.isRecycled()) {
                                applyBitmapToImageView(iv, bm);
                            }
                        }
                    });
                    return;
                }

                try {
                    byte[] imageBytes = downloadBytesCapped(urlString, MAX_IMAGE_BYTES);
                    if (imageBytes == null || imageBytes.length == 0) {
                        return;
                    }

                    // Re-check tag before expensive decode
                    ImageView ivMid = imageViewRef.get();
                    if (ivMid == null || !urlString.equals(ivMid.getTag())) {
                        return;
                    }

                    final Bitmap bitmap = decodeSampledBitmapFromByteArray(imageBytes, reqWidth, reqHeight);
                    if (bitmap != null && !bitmap.isRecycled()) {
                        memoryCache.put(urlString, bitmap);

                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                ImageView iv = imageViewRef.get();
                                if (iv != null && urlString.equals(iv.getTag()) && !bitmap.isRecycled()) {
                                    applyBitmapToImageView(iv, bitmap);
                                }
                            }
                        });
                    }
                } catch (OutOfMemoryError oom) {
                    trimMemoryCache(true);
                    System.gc();
                } catch (Throwable t) {
                    // Never crash on malformed image or network error
                }
            }
        });
    }

    public interface ImageCallback {
        void onBitmapLoaded(Bitmap bitmap);
    }

    /**
     * Loads a lightweight blurred backdrop bitmap safely on a single background thread.
     * Cancels stale requests when focus moves quickly, and caches the tiny blurred result.
     */
    public static void loadBlurredBackdrop(final String urlString, final int radius, final ImageCallback callback) {
        if (urlString == null || urlString.trim().isEmpty() || callback == null) {
            return;
        }
        final int gen = backdropRequestGen.incrementAndGet();
        final String blurKey = urlString + "#blur" + radius;

        Bitmap cachedBlur = blurCache.get(blurKey);
        if (cachedBlur != null && !cachedBlur.isRecycled()) {
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    if (gen == backdropRequestGen.get()) {
                        callback.onBitmapLoaded(cachedBlur);
                    }
                }
            });
            return;
        }

        blurExecutor.execute(new Runnable() {
            @Override
            public void run() {
                if (gen != backdropRequestGen.get()) return;
                try {
                    Bitmap source = memoryCache.get(urlString);
                    if (source == null || source.isRecycled()) {
                        byte[] imageBytes = downloadBytesCapped(urlString, MAX_IMAGE_BYTES);
                        if (gen != backdropRequestGen.get() || imageBytes == null || imageBytes.length == 0) {
                            return;
                        }
                        source = decodeSampledBitmapFromByteArray(imageBytes, BACKDROP_MAX_WIDTH, BACKDROP_MAX_HEIGHT);
                    }
                    if (gen != backdropRequestGen.get() || source == null || source.isRecycled()) {
                        return;
                    }

                    final Bitmap blurred = blur(source, radius);
                    if (blurred != null && !blurred.isRecycled()) {
                        blurCache.put(blurKey, blurred);
                        if (gen == backdropRequestGen.get()) {
                            mainHandler.post(new Runnable() {
                                @Override
                                public void run() {
                                    if (gen == backdropRequestGen.get() && !blurred.isRecycled()) {
                                        callback.onBitmapLoaded(blurred);
                                    }
                                }
                            });
                        }
                    }
                } catch (OutOfMemoryError oom) {
                    trimMemoryCache(true);
                    System.gc();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    public static void getPosterBitmap(final String urlString, final ImageCallback callback) {
        if (urlString == null || urlString.isEmpty() || callback == null) {
            return;
        }
        Bitmap cached = memoryCache.get(urlString);
        if (cached != null && !cached.isRecycled()) {
            callback.onBitmapLoaded(cached);
            return;
        }
        imageExecutor.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    byte[] imageBytes = downloadBytesCapped(urlString, MAX_IMAGE_BYTES);
                    if (imageBytes == null || imageBytes.length == 0) {
                        return;
                    }

                    // Keep decoded backdrop compact (max 480x270) to prevent OOM
                    final Bitmap bitmap = decodeSampledBitmapFromByteArray(imageBytes, BACKDROP_MAX_WIDTH, BACKDROP_MAX_HEIGHT);
                    if (bitmap != null && !bitmap.isRecycled()) {
                        memoryCache.put(urlString, bitmap);
                        mainHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                if (!bitmap.isRecycled()) {
                                    callback.onBitmapLoaded(bitmap);
                                }
                            }
                        });
                    }
                } catch (OutOfMemoryError oom) {
                    trimMemoryCache(true);
                    System.gc();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private static byte[] downloadBytesCapped(String urlString, int maxBytes) {
        HttpURLConnection connection = null;
        InputStream input = null;
        ByteArrayOutputStream buffer = null;
        try {
            URL url = new URL(urlString);
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36");
            connection.setDoInput(true);
            connection.connect();

            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                return null;
            }
            int contentLength = connection.getContentLength();
            if (contentLength > maxBytes) {
                return null;
            }

            input = connection.getInputStream();
            buffer = new ByteArrayOutputStream(contentLength > 0 ? Math.min(contentLength, 65536) : 16384);
            byte[] data = new byte[16384];
            int totalRead = 0;
            int nRead;
            while ((nRead = input.read(data, 0, data.length)) != -1) {
                totalRead += nRead;
                if (totalRead > maxBytes) {
                    return null;
                }
                buffer.write(data, 0, nRead);
            }
            return buffer.toByteArray();
        } catch (OutOfMemoryError oom) {
            trimMemoryCache(true);
            return null;
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (buffer != null) {
                try { buffer.close(); } catch (Exception ignored) {}
            }
            if (input != null) {
                try { input.close(); } catch (Exception ignored) {}
            }
            if (connection != null) {
                try { connection.disconnect(); } catch (Exception ignored) {}
            }
        }
    }

    private static Bitmap decodeSampledBitmapFromByteArray(byte[] data, int reqWidth, int reqHeight) {
        try {
            final BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, options);

            if (options.outWidth <= 0 || options.outHeight <= 0) {
                return null;
            }

            options.inSampleSize = calculateInSampleSize(options, reqWidth, reqHeight);
            options.inJustDecodeBounds = false;
            // RGB_565 uses 50% less memory than ARGB_8888 for opaque posters/backdrops
            options.inPreferredConfig = Bitmap.Config.RGB_565;

            Bitmap decoded = BitmapFactory.decodeByteArray(data, 0, data.length, options);
            if (decoded == null) return null;

            // Extra guard: if either dimension still exceeds 2x target (e.g., extreme aspect ratio), scale down
            int maxW = reqWidth * 2;
            int maxH = reqHeight * 2;
            if (decoded.getWidth() > maxW || decoded.getHeight() > maxH) {
                float scale = Math.min((float) maxW / decoded.getWidth(), (float) maxH / decoded.getHeight());
                int scaledW = Math.max(1, Math.round(decoded.getWidth() * scale));
                int scaledH = Math.max(1, Math.round(decoded.getHeight() * scale));
                Bitmap scaled = Bitmap.createScaledBitmap(decoded, scaledW, scaledH, true);
                if (scaled != decoded) {
                    decoded.recycle();
                }
                return scaled;
            }
            return decoded;
        } catch (OutOfMemoryError oom) {
            trimMemoryCache(true);
            System.gc();
            return null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int calculateInSampleSize(BitmapFactory.Options options, int reqWidth, int reqHeight) {
        final int height = options.outHeight;
        final int width = options.outWidth;
        int inSampleSize = 1;

        if (height > reqHeight || width > reqWidth) {
            final int halfHeight = height / 2;
            final int halfWidth = width / 2;

            // Use OR so ultra-wide or ultra-tall images are also properly downsampled
            while ((halfHeight / inSampleSize) >= reqHeight || (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2;
            }
        }
        return inSampleSize;
    }

    public static Bitmap blur(Bitmap sentBitmap, int radius) {
        if (sentBitmap == null || sentBitmap.isRecycled() || radius < 1) {
            return null;
        }
        try {
            // Downscale to tiny dimensions (max 140px) BEFORE blurring:
            // Reduces memory allocation from ~40 MB to ~200 KB and blur time from 400ms to <2ms!
            int origW = sentBitmap.getWidth();
            int origH = sentBitmap.getHeight();
            if (origW <= 0 || origH <= 0) return null;

            int maxDim = 140;
            int targetW = origW;
            int targetH = origH;
            if (origW > maxDim || origH > maxDim) {
                float scale = Math.min((float) maxDim / origW, (float) maxDim / origH);
                targetW = Math.max(16, Math.round(origW * scale));
                targetH = Math.max(16, Math.round(origH * scale));
            }

            Bitmap scaled = Bitmap.createScaledBitmap(sentBitmap, targetW, targetH, true);
            Bitmap bitmap;
            if (scaled.isMutable() && scaled.getConfig() == Bitmap.Config.RGB_565) {
                bitmap = scaled;
            } else {
                bitmap = scaled.copy(Bitmap.Config.RGB_565, true);
                if (scaled != sentBitmap) {
                    scaled.recycle();
                }
            }
            if (bitmap == null) return null;

            // Scale blur radius proportionally for the small bitmap (keep effective visual blur smooth)
            int effectiveRadius = Math.max(3, Math.min(radius / 2, 12));

            int w = bitmap.getWidth();
            int h = bitmap.getHeight();
            int[] pix = new int[w * h];
            bitmap.getPixels(pix, 0, w, 0, 0, w, h);
            int wm = w - 1;
            int hm = h - 1;
            int wh = w * h;
            int div = effectiveRadius + effectiveRadius + 1;
            int[] r = new int[wh];
            int[] g = new int[wh];
            int[] b = new int[wh];
            int rsum, gsum, bsum, x, y, i, p, yp, yi, yw;
            int[] vmin = new int[Math.max(w, h)];
            int divsum = (div + 1) >> 1;
            divsum *= divsum;
            int[] tempmult = new int[256 * divsum];
            for (i = 0; i < 256 * divsum; i++) {
                tempmult[i] = (i / divsum);
            }
            yw = yi = 0;
            int[][] stack = new int[div][3];
            int stackpointer;
            int stackstart;
            int[] sir;
            int rscale;
            int rinsum, ginsum, binsum;
            int routsum, goutsum, boutsum;
            for (y = 0; y < h; y++) {
                rinsum = ginsum = binsum = routsum = goutsum = boutsum = rsum = gsum = bsum = 0;
                for (i = -effectiveRadius; i <= effectiveRadius; i++) {
                    p = pix[yi + Math.min(wm, Math.max(i, 0))];
                    sir = stack[i + effectiveRadius];
                    sir[0] = (p & 0xff0000) >> 16;
                    sir[1] = (p & 0x00ff00) >> 8;
                    sir[2] = (p & 0x0000ff);
                    rscale = effectiveRadius + 1 - Math.abs(i);
                    rsum += sir[0] * rscale;
                    gsum += sir[1] * rscale;
                    bsum += sir[2] * rscale;
                    if (i > 0) {
                        rinsum += sir[0];
                        ginsum += sir[1];
                        binsum += sir[2];
                    } else {
                        routsum += sir[0];
                        goutsum += sir[1];
                        boutsum += sir[2];
                    }
                }
                stackpointer = effectiveRadius;
                for (x = 0; x < w; x++) {
                    r[yi] = tempmult[rsum];
                    g[yi] = tempmult[gsum];
                    b[yi] = tempmult[bsum];
                    rsum -= routsum;
                    gsum -= goutsum;
                    bsum -= boutsum;
                    stackstart = stackpointer - effectiveRadius + div;
                    sir = stack[stackstart % div];
                    routsum -= sir[0];
                    goutsum -= sir[1];
                    boutsum -= sir[2];
                    if (y == 0) {
                        vmin[x] = Math.min(x + effectiveRadius + 1, wm);
                    }
                    p = pix[yw + vmin[x]];
                    sir[0] = (p & 0xff0000) >> 16;
                    sir[1] = (p & 0x00ff00) >> 8;
                    sir[2] = (p & 0x0000ff);
                    rinsum += sir[0];
                    ginsum += sir[1];
                    binsum += sir[2];
                    rsum += rinsum;
                    gsum += ginsum;
                    bsum += binsum;
                    stackpointer = (stackpointer + 1) % div;
                    sir = stack[(stackpointer) % div];
                    routsum += sir[0];
                    goutsum += sir[1];
                    boutsum += sir[2];
                    rinsum -= sir[0];
                    ginsum -= sir[1];
                    binsum -= sir[2];
                    yi++;
                }
                yw += w;
            }
            for (x = 0; x < w; x++) {
                rinsum = ginsum = binsum = routsum = goutsum = boutsum = rsum = gsum = bsum = 0;
                yp = -effectiveRadius * w;
                for (i = -effectiveRadius; i <= effectiveRadius; i++) {
                    yi = Math.max(0, yp) + x;
                    sir = stack[i + effectiveRadius];
                    sir[0] = r[yi];
                    sir[1] = g[yi];
                    sir[2] = b[yi];
                    rscale = effectiveRadius + 1 - Math.abs(i);
                    rsum += r[yi] * rscale;
                    gsum += g[yi] * rscale;
                    bsum += b[yi] * rscale;
                    if (i > 0) {
                        rinsum += sir[0];
                        ginsum += sir[1];
                        binsum += sir[2];
                    } else {
                        routsum += sir[0];
                        goutsum += sir[1];
                        boutsum += sir[2];
                    }
                    if (i < hm) {
                        yp += w;
                    }
                }
                yi = x;
                stackpointer = effectiveRadius;
                for (y = 0; y < h; y++) {
                    pix[yi] = (0xff000000 & pix[yi]) | (tempmult[rsum] << 16) | (tempmult[gsum] << 8) | tempmult[bsum];
                    rsum -= routsum;
                    gsum -= goutsum;
                    bsum -= boutsum;
                    stackstart = stackpointer - effectiveRadius + div;
                    sir = stack[stackstart % div];
                    routsum -= sir[0];
                    goutsum -= sir[1];
                    boutsum -= sir[2];
                    if (x == 0) {
                        vmin[y] = Math.min(y + effectiveRadius + 1, hm) * w;
                    }
                    p = x + vmin[y];
                    sir[0] = r[p];
                    sir[1] = g[p];
                    sir[2] = b[p];
                    rinsum += sir[0];
                    ginsum += sir[1];
                    binsum += sir[2];
                    rsum += rinsum;
                    gsum += ginsum;
                    bsum += binsum;
                    stackpointer = (stackpointer + 1) % div;
                    sir = stack[stackpointer];
                    routsum += sir[0];
                    goutsum += sir[1];
                    boutsum += sir[2];
                    rinsum -= sir[0];
                    ginsum -= sir[1];
                    binsum -= sir[2];
                    yi += w;
                }
            }
            bitmap.setPixels(pix, 0, w, 0, 0, w, h);
            return bitmap;
        } catch (OutOfMemoryError oom) {
            trimMemoryCache(true);
            return null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
