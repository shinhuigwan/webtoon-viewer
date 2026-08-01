package com.longtoon.viewer;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** Lightweight, offline library backgrounds drawn without bundled bitmap assets. */
final class LibraryBackgroundView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int preset;
    private final Bitmap background;

    LibraryBackgroundView(Context context, int preset) {
        super(context);
        this.preset = Math.max(0, Math.min(11, preset));
        paint.setFilterBitmap(true);
        int resourceId = resourceFor(this.preset);
        background = resourceId == 0 ? null
                : BitmapFactory.decodeResource(context.getResources(), resourceId);
        if (this.preset == 9) {
            setBackgroundColor(Color.rgb(246, 231, 204));
        } else if (this.preset == 10) {
            setBackgroundColor(Color.BLACK);
        }
    }

    static int resourceFor(int preset) {
        switch (Math.max(0, Math.min(11, preset))) {
            case 1: return R.drawable.bg_concept_02;
            case 2: return R.drawable.bg_concept_03;
            case 3: return R.drawable.bg_concept_04;
            case 4: return R.drawable.bg_concept_05;
            case 5: return R.drawable.bg_concept_06;
            case 6: return R.drawable.bg_concept_07;
            case 7: return R.drawable.bg_concept_08;
            case 8: return R.drawable.bg_concept_09;
            case 9: return 0;
            case 10: return 0;
            case 11: return R.drawable.bg_concept_12;
            default: return R.drawable.bg_concept_01;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (background != null) {
            // Source sheets can retain a few pixels from a neighboring theme.
            // Crop a safe inset first so wide foldable inner displays never reveal it.
            int safeInsetX = Math.max(1, Math.round(background.getWidth() * .055f));
            int safeInsetY = Math.max(0, Math.round(background.getHeight() * .005f));
            int safeWidth = background.getWidth() - safeInsetX * 2;
            int safeHeight = background.getHeight() - safeInsetY * 2;
            float sourceRatio = safeWidth / (float) safeHeight;
            float targetRatio = w / h;
            Rect source;
            if (sourceRatio > targetRatio) {
                int cropWidth = Math.round(safeHeight * targetRatio);
                int left = safeInsetX + (safeWidth - cropWidth) / 2;
                source = new Rect(left, safeInsetY, left + cropWidth, safeInsetY + safeHeight);
            } else {
                int cropHeight = Math.round(safeWidth / targetRatio);
                int top = safeInsetY + (safeHeight - cropHeight) / 2;
                source = new Rect(safeInsetX, top, safeInsetX + safeWidth, top + cropHeight);
            }
            canvas.drawBitmap(background, source, new RectF(0, 0, w, h), paint);
            return;
        }
        switch (preset) {
            case 1: drawNeon(canvas, w, h); break;
            case 2: drawSpace(canvas, w, h); break;
            case 3: drawForest(canvas, w, h); break;
            case 4: drawNight(canvas, w, h); break;
            case 5: drawSunset(canvas, w, h); break;
            case 6: drawComic(canvas, w, h); break;
            case 7: drawLight(canvas, w, h); break;
            case 9: drawBeigePaper(canvas, w, h); break;
            case 10: drawAmoled(canvas, w, h); break;
            default: drawMinimal(canvas, w, h); break;
        }
    }

    private void fillGradient(Canvas canvas, float w, float h, int... colors) {
        paint.setShader(new LinearGradient(0, 0, w, h, colors, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
    }

    private void drawMinimal(Canvas canvas, float w, float h) {
        fillGradient(canvas, w, h, Color.rgb(11, 15, 22), Color.rgb(25, 31, 43));
        paint.setColor(Color.argb(24, 157, 179, 204));
        Path p = new Path();
        p.moveTo(0, h * .54f); p.lineTo(w, h * .22f); p.lineTo(w, h * .44f); p.lineTo(0, h * .78f); p.close();
        canvas.drawPath(p, paint);
        paint.setColor(Color.argb(16, 255, 255, 255));
        canvas.drawCircle(w * .86f, h * .16f, w * .32f, paint);
    }

    private void drawNeon(Canvas canvas, float w, float h) {
        fillGradient(canvas, w, h, Color.rgb(5, 10, 28), Color.rgb(9, 22, 58), Color.rgb(23, 7, 45));
        paint.setStrokeWidth(Math.max(2f, w / 220f));
        paint.setColor(Color.argb(190, 0, 216, 255));
        canvas.drawLine(-w * .05f, h * .82f, w * .88f, h * .17f, paint);
        paint.setColor(Color.argb(190, 255, 15, 155));
        canvas.drawLine(w * .18f, h, w, h * .38f, paint);
        for (int i = 0; i < 12; i++) {
            float left = i * w / 11f - w * .03f;
            float top = h * (.72f + (i % 4) * .035f);
            paint.setColor(Color.argb(95, 10 + i * 4, 21, 46));
            canvas.drawRect(left, top, left + w * .1f, h, paint);
        }
    }

    private void drawSpace(Canvas canvas, float w, float h) {
        fillGradient(canvas, w, h, Color.rgb(3, 9, 25), Color.rgb(12, 30, 74), Color.rgb(38, 7, 69));
        paint.setShader(new RadialGradient(w * .83f, h * .65f, w * .36f,
                new int[]{Color.rgb(94, 74, 211), Color.rgb(25, 18, 78), Color.TRANSPARENT},
                null, Shader.TileMode.CLAMP));
        canvas.drawCircle(w * .83f, h * .65f, w * .36f, paint);
        paint.setShader(null);
        drawStars(canvas, w, h, 54, Color.rgb(185, 222, 255));
        paint.setColor(Color.argb(170, 188, 112, 255));
        paint.setStrokeWidth(2f);
        canvas.drawLine(w * .07f, h * .25f, w * .31f, h * .39f, paint);
    }

    private void drawForest(Canvas canvas, float w, float h) {
        fillGradient(canvas, w, h, Color.rgb(3, 20, 29), Color.rgb(8, 51, 61), Color.rgb(4, 34, 31));
        paint.setColor(Color.argb(200, 2, 28, 29));
        for (int i = 0; i < 9; i++) {
            float x = i * w / 8f;
            float base = h;
            float top = h * (.38f + (i % 3) * .08f);
            Path tree = new Path();
            tree.moveTo(x, top); tree.lineTo(x - w * .13f, base); tree.lineTo(x + w * .13f, base); tree.close();
            canvas.drawPath(tree, paint);
        }
        for (int i = 0; i < 18; i++) {
            float x = ((i * 73) % 101) / 101f * w;
            float y = (.48f + ((i * 47) % 43) / 100f) * h;
            paint.setColor(Color.argb(120 + (i % 3) * 35, 255, 211, 61));
            canvas.drawCircle(x, y, 2f + i % 2, paint);
        }
    }

    private void drawNight(Canvas canvas, float w, float h) {
        fillGradient(canvas, w, h, Color.rgb(5, 11, 31), Color.rgb(13, 37, 79), Color.rgb(7, 23, 51));
        paint.setShader(new RadialGradient(w * .76f, h * .22f, w * .12f,
                Color.rgb(239, 246, 229), Color.argb(0, 239, 246, 229), Shader.TileMode.CLAMP));
        canvas.drawCircle(w * .76f, h * .22f, w * .12f, paint);
        paint.setShader(null);
        drawStars(canvas, w, h, 34, Color.rgb(225, 235, 255));
        paint.setColor(Color.argb(46, 172, 194, 224));
        for (int i = 0; i < 7; i++) {
            canvas.drawCircle(w * (.08f + i * .16f), h * (.62f + (i % 2) * .08f), w * .18f, paint);
        }
    }

    private void drawSunset(Canvas canvas, float w, float h) {
        fillGradient(canvas, w, h, Color.rgb(31, 17, 58), Color.rgb(126, 47, 94), Color.rgb(242, 110, 78));
        paint.setColor(Color.argb(230, 255, 196, 104));
        canvas.drawCircle(w * .78f, h * .7f, w * .11f, paint);
        paint.setColor(Color.argb(170, 32, 23, 51));
        Path city = new Path(); city.moveTo(0, h * .8f);
        for (int i = 0; i <= 20; i++) city.lineTo(i * w / 20f, h * (.76f - (i % 4) * .025f));
        city.lineTo(w, h); city.lineTo(0, h); city.close();
        canvas.drawPath(city, paint);
        paint.setColor(Color.argb(44, 255, 255, 255));
        canvas.drawOval(w * .05f, h * .3f, w * .55f, h * .38f, paint);
    }

    private void drawComic(Canvas canvas, float w, float h) {
        fillGradient(canvas, w, h, Color.rgb(11, 12, 15), Color.rgb(30, 31, 35));
        paint.setColor(Color.argb(55, 255, 255, 255));
        for (int y = 0; y < h; y += 18) for (int x = 0; x < w; x += 18) {
            canvas.drawCircle(x + ((y / 18) % 2) * 6, y, 2.2f, paint);
        }
        paint.setColor(Color.argb(30, 255, 255, 255));
        Path ray = new Path(); ray.moveTo(w * .08f, h); ray.lineTo(w * .52f, 0); ray.lineTo(w * .72f, 0); ray.close();
        canvas.drawPath(ray, paint);
    }

    private void drawLight(Canvas canvas, float w, float h) {
        fillGradient(canvas, w, h, Color.rgb(247, 250, 253), Color.rgb(225, 238, 248));
        paint.setColor(Color.argb(80, 175, 205, 233));
        canvas.drawCircle(-w * .05f, h * .18f, w * .36f, paint);
        paint.setColor(Color.argb(65, 133, 180, 225));
        canvas.drawCircle(w * 1.02f, h * .7f, w * .42f, paint);
        paint.setColor(Color.argb(60, 79, 144, 205));
        for (int y = 0; y < 5; y++) for (int x = 0; x < 4; x++)
            canvas.drawCircle(w * (.72f + x * .065f), h * (.12f + y * .04f), 2.5f, paint);
    }

    private void drawBeigePaper(Canvas canvas, float w, float h) {
        fillGradient(canvas, w, h,
                Color.rgb(250, 238, 216), Color.rgb(239, 220, 187), Color.rgb(246, 231, 204));
        paint.setStrokeWidth(1f);
        for (int i = 0; i < 90; i++) {
            float x = ((i * 73 + 19) % 101) / 101f * w;
            float y = ((i * 47 + 11) % 103) / 103f * h;
            paint.setColor(Color.argb(10 + (i % 3) * 5, 104, 72, 41));
            canvas.drawCircle(x, y, 0.7f + i % 2, paint);
        }
        paint.setColor(Color.argb(18, 131, 92, 52));
        for (int i = 0; i < 8; i++) {
            float y = h * (.12f + i * .115f);
            canvas.drawLine(w * .04f, y, w * .96f, y + (i % 2 == 0 ? 2f : -2f), paint);
        }
    }

    private void drawAmoled(Canvas canvas, float w, float h) {
        canvas.drawColor(Color.BLACK);
        paint.setShader(new RadialGradient(w * .82f, h * .16f, w * .55f,
                Color.argb(42, 0, 255, 151), Color.TRANSPARENT, Shader.TileMode.CLAMP));
        canvas.drawCircle(w * .82f, h * .16f, w * .55f, paint);
        paint.setShader(null);
        paint.setColor(Color.argb(22, 0, 255, 151));
        paint.setStrokeWidth(Math.max(1f, w / 420f));
        canvas.drawLine(0, h * .84f, w, h * .68f, paint);
    }

    private void drawStars(Canvas canvas, float w, float h, int count, int color) {
        for (int i = 0; i < count; i++) {
            float x = ((i * 73) % 101) / 101f * w;
            float y = ((i * 41 + 13) % 97) / 97f * h;
            paint.setColor(Color.argb(90 + (i % 4) * 38, Color.red(color), Color.green(color), Color.blue(color)));
            canvas.drawCircle(x, y, 1f + i % 3, paint);
        }
    }
}
