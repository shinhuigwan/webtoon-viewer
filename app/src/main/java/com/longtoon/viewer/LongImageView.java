package com.longtoon.viewer;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapRegionDecoder;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.OverScroller;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Memory-bounded viewer for extremely tall PNG/JPEG/WebP files.
 * Only visible 2048px-high source regions are decoded and kept in a small LRU cache.
 */
public final class LongImageView extends View {
    interface Listener {
        void onImageReady(int width, int height);
        void onImageError(String message);
        void onPositionChanged(float progress);
        void onChromeVisibilityRequested(boolean show);
        void onEpisodeSwipe(int direction);
        void onSingleTap();
    }

    private static final int TILE_HEIGHT = 2048;
    private static final long CACHE_LIMIT_BYTES = 48L * 1024L * 1024L;
    private static final float MAX_USER_SCALE = 4f;
    private static final int MAX_PAGE_WIDTH_DP = 900;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint placeholderPaint = new Paint();
    private final LinkedHashMap<Integer, Bitmap> cache = new LinkedHashMap<>(16, 0.75f, true);
    private final Set<Integer> pending = ConcurrentHashMap.newKeySet();
    private final ExecutorService decoderExecutor = Executors.newSingleThreadExecutor();
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;
    private final OverScroller scroller;

    private BitmapRegionDecoder decoder;
    private ParcelFileDescriptor fileDescriptor;
    private Listener listener;
    private int imageWidth;
    private int imageHeight;
    private float pageScale = 1f;
    private float userScale = 1f;
    private float offsetX;
    private float offsetY;
    private float lastTouchX;
    private float lastTouchY;
    private long cacheBytes;
    private int generation;
    private boolean dragging;
    private float lastProgress;
    private float chromeGestureDistance;
    private boolean swipeNavigation = true;
    private float swipeThresholdPx;

    public LongImageView(Context context) {
        this(context, null);
    }

    public LongImageView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setBackgroundColor(Color.rgb(24, 26, 31));
        placeholderPaint.setColor(Color.rgb(38, 40, 46));
        scroller = new OverScroller(context);
        scaleDetector = new ScaleGestureDetector(context, new ScaleListener());
        gestureDetector = new GestureDetector(context, new GestureListener());
        swipeThresholdPx = 100f * getResources().getDisplayMetrics().density;
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    void setPageScale(float scale) {
        float progress = getProgress();
        pageScale = Math.max(0.6f, Math.min(1.4f, scale));
        userScale = 1f;
        clampOffsets();
        if (decoder != null) post(() -> jumpTo(progress));
        invalidate();
    }

    void setSwipeNavigation(boolean enabled, int thresholdDp) {
        swipeNavigation = enabled;
        swipeThresholdPx = Math.max(40, thresholdDp) * getResources().getDisplayMetrics().density;
    }

    void setViewerTheme(boolean dark) {
        setBackgroundColor(dark ? Color.rgb(9, 12, 18) : Color.rgb(235, 232, 226));
        placeholderPaint.setColor(dark ? Color.rgb(31, 35, 44) : Color.rgb(218, 215, 208));
        invalidate();
    }

    void pageBy(int direction) {
        if (decoder == null) return;
        offsetY -= direction * getHeight() * 0.88f;
        clampOffsets(); notifyPosition(); invalidate();
    }

    void open(ContentResolver resolver, Uri uri) {
        releaseImage();
        try {
            fileDescriptor = resolver.openFileDescriptor(uri, "r");
            if (fileDescriptor == null) {
                throw new IOException("이미지 파일을 열 수 없습니다.");
            }
            decoder = BitmapRegionDecoder.newInstance(fileDescriptor.getFileDescriptor(), false);
            imageWidth = decoder.getWidth();
            imageHeight = decoder.getHeight();
            userScale = 1f;
            offsetX = 0f;
            offsetY = 0f;
            lastProgress = 0f;
            clampOffsets();
            if (listener != null) {
                listener.onImageReady(imageWidth, imageHeight);
            }
            invalidate();
        } catch (Exception error) {
            releaseImage();
            if (listener != null) {
                listener.onImageError(error.getMessage() == null ? "이미지를 읽지 못했습니다." : error.getMessage());
            }
        }
    }

    void jumpTo(float progress) {
        if (decoder == null || getHeight() == 0) return;
        lastProgress = Math.max(0f, Math.min(1f, progress));
        float minY = Math.min(0f, getHeight() - contentHeight());
        offsetY = minY * lastProgress;
        clampOffsets();
        notifyPosition();
        invalidate();
    }

    float getProgress() {
        float minY = Math.min(0f, getHeight() - contentHeight());
        return minY == 0f ? lastProgress : Math.max(0f, Math.min(1f, offsetY / minY));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (decoder == null || imageWidth <= 0 || getWidth() <= 0) return;

        float scale = drawScale();
        int first = Math.max(0, (int) Math.floor((-offsetY / scale) / TILE_HEIGHT) - 1);
        int last = Math.min(tileCount() - 1,
                (int) Math.floor(((getHeight() - offsetY) / scale) / TILE_HEIGHT) + 1);

        for (int tile = first; tile <= last; tile++) {
            int sourceTop = tile * TILE_HEIGHT;
            int sourceBottom = Math.min(imageHeight, sourceTop + TILE_HEIGHT);
            float top = offsetY + sourceTop * scale;
            float bottom = offsetY + sourceBottom * scale;
            RectF destination = new RectF(offsetX, top, offsetX + imageWidth * scale, bottom);

            Bitmap bitmap;
            synchronized (cache) {
                bitmap = cache.get(tile);
            }
            if (bitmap != null && !bitmap.isRecycled()) {
                canvas.drawBitmap(bitmap, null, destination, paint);
            } else {
                canvas.drawRect(destination, placeholderPaint);
                requestTile(tile);
            }
        }
    }

    private void requestTile(int tile) {
        if (decoder == null || !pending.add(tile)) return;
        final int requestGeneration = generation;
        decoderExecutor.execute(() -> {
            Bitmap bitmap = null;
            try {
                BitmapRegionDecoder activeDecoder = decoder;
                if (activeDecoder == null || requestGeneration != generation) return;
                int top = tile * TILE_HEIGHT;
                int bottom = Math.min(imageHeight, top + TILE_HEIGHT);
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inPreferredConfig = Bitmap.Config.ARGB_8888;
                synchronized (activeDecoder) {
                    if (!activeDecoder.isRecycled()) {
                        bitmap = activeDecoder.decodeRegion(new Rect(0, top, imageWidth, bottom), options);
                    }
                }
                if (bitmap == null) throw new IOException("이미지 타일을 읽지 못했습니다.");
                if (requestGeneration != generation) {
                    bitmap.recycle();
                    return;
                }
                putTile(tile, bitmap);
                postInvalidate();
            } catch (Exception error) {
                if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
                post(() -> {
                    if (listener != null && requestGeneration == generation) {
                        listener.onImageError("이미지 일부를 읽지 못했습니다.");
                    }
                });
            } finally {
                pending.remove(tile);
            }
        });
    }

    private void putTile(int tile, Bitmap bitmap) {
        synchronized (cache) {
            Bitmap previous = cache.put(tile, bitmap);
            if (previous != null) {
                cacheBytes -= previous.getAllocationByteCount();
                if (!previous.isRecycled()) previous.recycle();
            }
            cacheBytes += bitmap.getAllocationByteCount();
            Iterator<Map.Entry<Integer, Bitmap>> iterator = cache.entrySet().iterator();
            while (cacheBytes > CACHE_LIMIT_BYTES && iterator.hasNext()) {
                Map.Entry<Integer, Bitmap> eldest = iterator.next();
                if (eldest.getKey() == tile) continue;
                Bitmap old = eldest.getValue();
                cacheBytes -= old.getAllocationByteCount();
                iterator.remove();
                if (!old.isRecycled()) old.recycle();
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        boolean scaled = scaleDetector.onTouchEvent(event);
        boolean gestured = gestureDetector.onTouchEvent(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                scroller.forceFinished(true);
                lastTouchX = event.getX();
                lastTouchY = event.getY();
                chromeGestureDistance = 0f;
                dragging = true;
                break;
            case MotionEvent.ACTION_MOVE:
                if (dragging && !scaleDetector.isInProgress() && event.getPointerCount() == 1) {
                    float x = event.getX();
                    float y = event.getY();
                    float deltaX = x - lastTouchX;
                    float deltaY = y - lastTouchY;
                    offsetX += deltaX;
                    offsetY += deltaY;
                    if (Math.abs(deltaY) > Math.abs(deltaX)) {
                        chromeGestureDistance += deltaY;
                        float trigger = 14f * getResources().getDisplayMetrics().density;
                        if (Math.abs(chromeGestureDistance) >= trigger && listener != null) {
                            listener.onChromeVisibilityRequested(chromeGestureDistance > 0f);
                            chromeGestureDistance = 0f;
                        }
                    }
                    lastTouchX = x;
                    lastTouchY = y;
                    clampOffsets();
                    notifyPosition();
                    invalidate();
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                break;
            default:
                break;
        }
        return scaled || gestured || true;
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            offsetX = scroller.getCurrX();
            offsetY = scroller.getCurrY();
            clampOffsets();
            notifyPosition();
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (decoder != null) {
            post(() -> jumpTo(lastProgress));
        }
    }

    private final class ScaleListener extends ScaleGestureDetector.SimpleOnScaleGestureListener {
        @Override
        public boolean onScale(ScaleGestureDetector detector) {
            float oldDrawScale = drawScale();
            float sourceFocusX = (detector.getFocusX() - offsetX) / oldDrawScale;
            float sourceFocusY = (detector.getFocusY() - offsetY) / oldDrawScale;
            userScale = Math.max(1f, Math.min(MAX_USER_SCALE, userScale * detector.getScaleFactor()));
            float newDrawScale = drawScale();
            offsetX = detector.getFocusX() - sourceFocusX * newDrawScale;
            offsetY = detector.getFocusY() - sourceFocusY * newDrawScale;
            clampOffsets();
            notifyPosition();
            invalidate();
            return true;
        }
    }

    private final class GestureListener extends GestureDetector.SimpleOnGestureListener {
        @Override
        public boolean onDown(MotionEvent event) {
            return true;
        }

        @Override
        public boolean onDoubleTap(MotionEvent event) {
            float oldDrawScale = drawScale();
            float sourceX = (event.getX() - offsetX) / oldDrawScale;
            float sourceY = (event.getY() - offsetY) / oldDrawScale;
            userScale = userScale > 1.05f ? 1f : 2f;
            float newDrawScale = drawScale();
            offsetX = event.getX() - sourceX * newDrawScale;
            offsetY = event.getY() - sourceY * newDrawScale;
            clampOffsets();
            notifyPosition();
            invalidate();
            return true;
        }

        @Override
        public boolean onSingleTapConfirmed(MotionEvent event) {
            if (listener != null) listener.onSingleTap();
            return true;
        }

        @Override
        public boolean onFling(MotionEvent start, MotionEvent end, float velocityX, float velocityY) {
            float horizontalDistance = start != null && end != null ? end.getX() - start.getX() : 0f;
            if (swipeNavigation && userScale <= 1.05f
                    && Math.abs(horizontalDistance) >= swipeThresholdPx
                    && Math.abs(velocityX) > Math.abs(velocityY) * 1.1f) {
                if (listener != null) listener.onEpisodeSwipe(horizontalDistance < 0f ? 1 : -1);
                return true;
            }
            if (listener != null && Math.abs(velocityY) > Math.abs(velocityX)) {
                listener.onChromeVisibilityRequested(velocityY > 0f);
            }
            int minX = Math.round(horizontalMin());
            int maxX = Math.round(horizontalMax());
            int minY = Math.round(Math.min(0f, getHeight() - contentHeight()));
            scroller.fling(Math.round(offsetX), Math.round(offsetY), Math.round(velocityX), Math.round(velocityY),
                    minX, maxX, minY, 0);
            postInvalidateOnAnimation();
            return true;
        }
    }

    private int tileCount() {
        return (imageHeight + TILE_HEIGHT - 1) / TILE_HEIGHT;
    }

    private float baseScale() {
        if (imageWidth <= 0 || getWidth() <= 0) return 1f;
        float density = getResources().getDisplayMetrics().density;
        float pageWidth = Math.min(getWidth(), MAX_PAGE_WIDTH_DP * density);
        return (pageWidth / imageWidth) * pageScale;
    }

    private float drawScale() {
        return baseScale() * userScale;
    }

    private float contentWidth() {
        return imageWidth * drawScale();
    }

    private float contentHeight() {
        return imageHeight * drawScale();
    }

    private void clampOffsets() {
        float minX = horizontalMin();
        float maxX = horizontalMax();
        float minY = Math.min(0f, getHeight() - contentHeight());
        offsetX = Math.max(minX, Math.min(maxX, offsetX));
        offsetY = Math.max(minY, Math.min(0f, offsetY));
    }

    private float horizontalMin() {
        float width = contentWidth();
        return width <= getWidth() ? (getWidth() - width) / 2f : getWidth() - width;
    }

    private float horizontalMax() {
        float width = contentWidth();
        return width <= getWidth() ? (getWidth() - width) / 2f : 0f;
    }

    private void notifyPosition() {
        lastProgress = getProgress();
        if (listener != null) listener.onPositionChanged(lastProgress);
    }

    void releaseImage() {
        generation++;
        pending.clear();
        synchronized (cache) {
            List<Bitmap> bitmaps = new ArrayList<>(cache.values());
            cache.clear();
            cacheBytes = 0L;
            for (Bitmap bitmap : bitmaps) {
                if (!bitmap.isRecycled()) bitmap.recycle();
            }
        }
        BitmapRegionDecoder oldDecoder = decoder;
        decoder = null;
        if (oldDecoder != null) {
            synchronized (oldDecoder) {
                if (!oldDecoder.isRecycled()) oldDecoder.recycle();
            }
        }
        if (fileDescriptor != null) {
            try {
                fileDescriptor.close();
            } catch (IOException ignored) {
            }
            fileDescriptor = null;
        }
        imageWidth = 0;
        imageHeight = 0;
    }

    void shutdown() {
        releaseImage();
        decoderExecutor.shutdownNow();
    }
}
