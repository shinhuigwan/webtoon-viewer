package com.longtoon.viewer;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.ListView;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A virtual, seamless long-image list that only decodes visible webtoon pages. */
final class PageStripView extends ListView implements AbsListView.OnScrollListener {
    interface Listener {
        void onReady(int pageCount, int totalHeight);
        void onError(String message);
        default void onProgress(float progress) {}
        default void onScrollDirection(int direction) {}
    }

    private static final long CACHE_LIMIT_BYTES = 48L * 1024L * 1024L;
    private static final int MAX_PAGE_WIDTH_DP = 900;

    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint placeholderPaint = new Paint();
    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final LinkedHashMap<Integer, Bitmap> cache = new LinkedHashMap<>(8, 0.75f, true);
    private final Set<Integer> pending = Collections.synchronizedSet(new HashSet<>());
    private final List<PageInfo> pages = new ArrayList<>();
    private final PageAdapter adapter = new PageAdapter();
    private Listener listener;
    private long cacheBytes;
    private float pageScale = 1f;
    private int contentWidth;
    private int totalHeight;
    private int generation;
    private float lastTouchY = Float.NaN;

    private static final class PageInfo {
        final File file;
        final int width;
        final int height;
        int top;
        int displayHeight;

        PageInfo(File file, int width, int height) {
            this.file = file;
            this.width = width;
            this.height = height;
        }
    }

    PageStripView(Context context) {
        this(context, null);
    }

    PageStripView(Context context, AttributeSet attrs) {
        super(context, attrs);
        placeholderPaint.setColor(Color.rgb(34, 38, 47));
        setBackgroundColor(Color.rgb(9, 12, 18));
        setDivider(null);
        setDividerHeight(0);
        setCacheColorHint(Color.TRANSPARENT);
        setScrollingCacheEnabled(false);
        setOnScrollListener(this);
        setAdapter(adapter);
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    void setViewerTheme(boolean dark) {
        setBackgroundColor(dark ? Color.rgb(9, 12, 18) : Color.rgb(235, 232, 226));
        placeholderPaint.setColor(dark ? Color.rgb(31, 35, 44) : Color.rgb(218, 215, 208));
        invalidateViews();
    }

    void setPageScale(float scale) {
        pageScale = Math.max(0.6f, Math.min(1.4f, scale));
        calculateGeometry(getWidth());
        adapter.notifyDataSetChanged();
        clearCache();
    }

    void open(File bundleDirectory) {
        generation++;
        pages.clear();
        clearCache();
        File pagesDirectory = new File(bundleDirectory, "pages");
        File[] files = pagesDirectory.listFiles(file -> file.isFile() && !file.getName().endsWith(".part"));
        if (files == null || files.length == 0) {
            adapter.notifyDataSetChanged();
            if (listener != null) listener.onError("저장된 페이지 이미지가 없습니다.");
            return;
        }
        Arrays.sort(files, (left, right) -> left.getName().compareToIgnoreCase(right.getName()));
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        for (File file : files) {
            bounds.outWidth = 0;
            bounds.outHeight = 0;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                pages.add(new PageInfo(file, bounds.outWidth, bounds.outHeight));
            }
        }
        adapter.notifyDataSetChanged();
        calculateGeometry(getWidth());
        if (pages.isEmpty()) {
            if (listener != null) listener.onError("페이지 이미지 크기를 읽지 못했습니다.");
        } else if (listener != null && totalHeight > 0) {
            post(() -> listener.onReady(pages.size(), totalHeight));
        }
    }

    int getPageCount() {
        return pages.size();
    }

    float getProgress() {
        if (pages.isEmpty() || getChildCount() == 0) return 0f;
        int first = getFirstVisiblePosition();
        if (first < 0 || first >= pages.size()) return 0f;
        int offset = pages.get(first).top - getChildAt(0).getTop() + getPaddingTop();
        int range = Math.max(1, totalHeight - getHeight());
        return Math.max(0f, Math.min(1f, offset / (float) range));
    }

    void setProgress(float progress) {
        post(() -> scrollToOffset(Math.round(Math.max(0f, Math.min(1f, progress))
                * Math.max(0, totalHeight - getHeight()))));
    }

    void pageBy(int direction) {
        int current = Math.round(getProgress() * Math.max(0, totalHeight - getHeight()));
        int amount = Math.max(dp(240), getHeight() - dp(120));
        scrollToOffset(current + direction * amount);
    }

    private void scrollToOffset(int requested) {
        if (pages.isEmpty()) return;
        int target = Math.max(0, Math.min(Math.max(0, totalHeight - getHeight()), requested));
        int low = 0;
        int high = pages.size() - 1;
        while (low < high) {
            int middle = (low + high + 1) >>> 1;
            if (pages.get(middle).top <= target) low = middle;
            else high = middle - 1;
        }
        setSelectionFromTop(low, -(target - pages.get(low).top));
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (width != oldWidth) {
            calculateGeometry(width);
            adapter.notifyDataSetChanged();
        }
        if (!pages.isEmpty() && listener != null) post(() -> listener.onReady(pages.size(), totalHeight));
    }

    private void calculateGeometry(int width) {
        if (width <= 0) return;
        int maxWidth = Math.round(MAX_PAGE_WIDTH_DP * getResources().getDisplayMetrics().density);
        contentWidth = Math.max(1, Math.min(maxWidth, Math.round(width * pageScale)));
        totalHeight = 0;
        for (PageInfo page : pages) {
            page.top = totalHeight;
            page.displayHeight = Math.max(1, Math.round(page.height * contentWidth / (float) page.width));
            totalHeight += page.displayHeight;
        }
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) lastTouchY = event.getY();
        else if (event.getActionMasked() == MotionEvent.ACTION_MOVE && !Float.isNaN(lastTouchY)) {
            float difference = event.getY() - lastTouchY;
            if (Math.abs(difference) >= dp(8)) {
                if (listener != null) listener.onScrollDirection(difference < 0 ? 1 : -1);
                lastTouchY = event.getY();
            }
        } else if (event.getActionMasked() == MotionEvent.ACTION_UP
                || event.getActionMasked() == MotionEvent.ACTION_CANCEL) lastTouchY = Float.NaN;
        return super.onTouchEvent(event);
    }

    @Override public void onScrollStateChanged(AbsListView view, int state) {}

    @Override public void onScroll(AbsListView view, int first, int visible, int total) {
        if (listener != null) listener.onProgress(getProgress());
    }

    private final class PageAdapter extends BaseAdapter {
        @Override public int getCount() { return pages.size(); }
        @Override public PageInfo getItem(int position) { return pages.get(position); }
        @Override public long getItemId(int position) { return position; }
        @Override public View getView(int position, View recycled, android.view.ViewGroup parent) {
            PageTileView tile = recycled instanceof PageTileView
                    ? (PageTileView) recycled : new PageTileView(getContext());
            tile.setPage(position);
            return tile;
        }
    }

    private final class PageTileView extends View {
        private int index;

        PageTileView(Context context) { super(context); }

        void setPage(int index) {
            this.index = index;
            requestLayout();
            invalidate();
        }

        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = MeasureSpec.getSize(widthMeasureSpec);
            PageInfo page = pages.get(index);
            int shownWidth = contentWidth > 0 ? Math.min(contentWidth, width) : width;
            int height = page.displayHeight > 0 ? page.displayHeight
                    : Math.max(1, Math.round(page.height * shownWidth / (float) page.width));
            setMeasuredDimension(width, height);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int shownWidth = Math.max(1, Math.min(contentWidth, getWidth()));
            int left = (getWidth() - shownWidth) / 2;
            RectF destination = new RectF(left, 0, left + shownWidth, getHeight());
            Bitmap bitmap;
            synchronized (cache) { bitmap = cache.get(index); }
            if (bitmap != null && !bitmap.isRecycled()) canvas.drawBitmap(bitmap, null, destination, bitmapPaint);
            else {
                canvas.drawRect(destination, placeholderPaint);
                requestPage(index, this);
            }
        }
    }

    private void requestPage(int index, PageTileView tile) {
        if (!pending.add(index)) return;
        final int requestGeneration = generation;
        final PageInfo page = pages.get(index);
        final int requestedWidth = contentWidth;
        executor.execute(() -> {
            Bitmap bitmap = null;
            try {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inPreferredConfig = Bitmap.Config.RGB_565;
                int sample = 1;
                while (page.width / (sample * 2) >= requestedWidth) sample *= 2;
                options.inSampleSize = sample;
                bitmap = BitmapFactory.decodeFile(page.file.getAbsolutePath(), options);
            } catch (OutOfMemoryError ignored) {}
            final Bitmap decoded = bitmap;
            post(() -> {
                pending.remove(index);
                if (requestGeneration != generation) {
                    if (decoded != null) decoded.recycle();
                    return;
                }
                if (decoded == null) {
                    if (listener != null) listener.onError("페이지 " + (index + 1) + "을 읽지 못했습니다.");
                    return;
                }
                putCache(index, decoded);
                if (tile.index == index) tile.invalidate();
            });
        });
    }

    private void putCache(int index, Bitmap bitmap) {
        synchronized (cache) {
            Bitmap previous = cache.put(index, bitmap);
            if (previous != null && previous != bitmap) {
                cacheBytes -= previous.getAllocationByteCount();
                previous.recycle();
            }
            cacheBytes += bitmap.getAllocationByteCount();
            while (cacheBytes > CACHE_LIMIT_BYTES && !cache.isEmpty()) {
                Map.Entry<Integer, Bitmap> eldest = cache.entrySet().iterator().next();
                int removedIndex = eldest.getKey();
                Bitmap removed = eldest.getValue();
                cache.remove(removedIndex);
                cacheBytes -= removed.getAllocationByteCount();
                removed.recycle();
                for (int child = 0; child < getChildCount(); child++) {
                    View view = getChildAt(child);
                    if (view instanceof PageTileView && ((PageTileView) view).index == removedIndex) view.invalidate();
                }
            }
        }
    }

    private void clearCache() {
        synchronized (cache) {
            for (Bitmap bitmap : cache.values()) if (!bitmap.isRecycled()) bitmap.recycle();
            cache.clear();
            cacheBytes = 0;
        }
        pending.clear();
        invalidateViews();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    void shutdown() {
        generation++;
        clearCache();
        pages.clear();
        adapter.notifyDataSetChanged();
        executor.shutdownNow();
    }
}
