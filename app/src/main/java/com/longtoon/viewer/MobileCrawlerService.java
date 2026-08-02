package com.longtoon.viewer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.text.Html;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import okhttp3.OkHttpClient;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Foreground downloader that keeps working while the screen is off. */
public final class MobileCrawlerService extends Service {
    static final String ACTION_PROGRESS = "com.longtoon.viewer.CRAWLER_PROGRESS";
    static final String EXTRA_START_URL = "start_url";
    static final String EXTRA_START_EPISODE = "start_episode";
    static final String EXTRA_END_EPISODE = "end_episode";
    static final String EXTRA_UNTIL_FINAL = "until_final";
    static final String EXTRA_COOKIE = "cookie";
    static final String EXTRA_COOKIE_JAR = "cookie_jar";
    static final String EXTRA_USER_AGENT = "user_agent";
    static final String EXTRA_FIRST_PAGE = "first_page";

    private static final String CHANNEL_ID = "mobile_crawler";
    private static final int NOTIFICATION_ID = 4107;
    private static final Pattern WEBTOON_URL = Pattern.compile(
            "/webtoon/(\\d+)(?:/([^/?#]+))?(?:/)?(?:[?#].*)?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern NOVEL_URL = Pattern.compile(
            "/novel/(\\d+)/(\\d+)(?:/)?(?:[?#].*)?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern IMAGE_TAG = Pattern.compile("<img\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern META_TAG = Pattern.compile("<meta\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern ANCHOR_TAG = Pattern.compile("<a\\b([^>]*)>(.*?)</a>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern TITLE_TAG = Pattern.compile("<title[^>]*>(.*?)</title>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern ATTRIBUTE = Pattern.compile("([:\\w-]+)\\s*=\\s*([\"'])(.*?)\\2", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final String[] IMAGE_MIRRORS = {
            "shaomoi.org", "f1spard.site", "xiaomichina.com"
    };
    private static final int PAGE_WORKERS = 6;
    private static final int WEBP_QUALITY = 82;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ExecutorService pageExecutor = Executors.newFixedThreadPool(PAGE_WORKERS);
    private final AtomicBoolean running = new AtomicBoolean();
    private final AtomicLong lastNotificationAt = new AtomicLong();
    private final Set<String> ipv4OnlyHosts = Collections.synchronizedSet(new HashSet<>());
    private volatile boolean cancelled;
    private volatile String checkpointUrl = "";
    private volatile int checkpointEpisode;
    private PowerManager.WakeLock wakeLock;
    private OkHttpClient imageClient;

    private static final class ImageItem {
        final int page;
        final String url;
        ImageItem(int page, String url) { this.page = page; this.url = url; }
    }

    private static final class EpisodeLink {
        final int episode;
        final String url;
        EpisodeLink(int episode, String url) { this.episode = episode; this.url = url; }
    }

    private static final class SeriesMetadata {
        final String title;
        final String description;
        final String coverUrl;
        SeriesMetadata(String title, String description, String coverUrl) {
            this.title = title == null ? "" : title.trim();
            this.description = description == null ? "" : description.replaceAll("\\s+", " ").trim();
            this.coverUrl = coverUrl == null ? "" : coverUrl.trim();
        }
    }

    private static final class PageData {
        final boolean novel;
        final String pageTitle;
        final List<ImageItem> images;
        final String nextUrl;
        final String seriesTitle;
        final String chapterTitle;
        final int episode;
        final String novelText;
        final String token;
        final String captchaToken;
        final String description;
        final String coverUrl;
        final List<EpisodeLink> episodeLinks;
        PageData(String pageTitle, List<ImageItem> images, String nextUrl) {
            this(false, pageTitle, images, nextUrl, "", "", 0, "", "", "",
                    "", "", Collections.emptyList());
        }
        PageData(boolean novel, String pageTitle, List<ImageItem> images, String nextUrl,
                 String seriesTitle, String chapterTitle, int episode, String novelText,
                 String token, String captchaToken) {
            this(novel, pageTitle, images, nextUrl, seriesTitle, chapterTitle, episode, novelText,
                    token, captchaToken, "", "", Collections.emptyList());
        }
        PageData(boolean novel, String pageTitle, List<ImageItem> images, String nextUrl,
                 String seriesTitle, String chapterTitle, int episode, String novelText,
                 String token, String captchaToken, String description, String coverUrl,
                 List<EpisodeLink> episodeLinks) {
            this.novel = novel;
            this.pageTitle = pageTitle;
            this.images = images;
            this.nextUrl = nextUrl;
            this.seriesTitle = seriesTitle;
            this.chapterTitle = chapterTitle;
            this.episode = episode;
            this.novelText = novelText;
            this.token = token;
            this.captchaToken = captchaToken;
            this.description = description == null ? "" : description;
            this.coverUrl = coverUrl == null ? "" : coverUrl;
            this.episodeLinks = episodeLinks == null ? Collections.emptyList() : episodeLinks;
        }
    }

    private static final class HostnameSslSocketFactory extends SSLSocketFactory {
        private final SSLSocketFactory delegate;
        private final String tlsHost;
        private final InetAddress address;

        HostnameSslSocketFactory(SSLSocketFactory delegate, String tlsHost, InetAddress address) {
            this.delegate = delegate;
            this.tlsHost = tlsHost;
            this.address = address;
        }

        @Override public String[] getDefaultCipherSuites() { return delegate.getDefaultCipherSuites(); }
        @Override public String[] getSupportedCipherSuites() { return delegate.getSupportedCipherSuites(); }
        @Override public Socket createSocket(Socket socket, String host, int port, boolean close) throws java.io.IOException {
            return delegate.createSocket(socket, tlsHost, port, close);
        }
        @Override public Socket createSocket(String host, int port) throws java.io.IOException {
            Socket raw = new Socket(); raw.connect(new InetSocketAddress(address, port), 30_000);
            return delegate.createSocket(raw, tlsHost, port, true);
        }
        @Override public Socket createSocket(String host, int port, InetAddress local, int localPort) throws java.io.IOException {
            Socket raw = new Socket(); raw.bind(new InetSocketAddress(local, localPort));
            raw.connect(new InetSocketAddress(address, port), 30_000);
            return delegate.createSocket(raw, tlsHost, port, true);
        }
        @Override public Socket createSocket(InetAddress host, int port) throws java.io.IOException {
            return createSocket(tlsHost, port);
        }
        @Override public Socket createSocket(InetAddress host, int port, InetAddress local, int localPort) throws java.io.IOException {
            return createSocket(tlsHost, port, local, localPort);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        System.setProperty("java.net.preferIPv4Stack", "true");
        System.setProperty("java.net.preferIPv6Addresses", "false");
        okhttp3.Dispatcher dispatcher = new okhttp3.Dispatcher();
        dispatcher.setMaxRequests(24);
        dispatcher.setMaxRequestsPerHost(12);
        imageClient = new OkHttpClient.Builder()
                .dispatcher(dispatcher)
                .dns(hostname -> {
                    List<InetAddress> addresses = new ArrayList<>(okhttp3.Dns.SYSTEM.lookup(hostname));
                    addresses.sort(Comparator.comparingInt(address -> address instanceof Inet4Address ? 0 : 1));
                    List<InetAddress> ipv4 = new ArrayList<>();
                    for (InetAddress address : addresses) {
                        if (address instanceof Inet4Address) ipv4.add(address);
                    }
                    return ipv4.isEmpty() ? addresses : ipv4;
                })
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .callTimeout(75, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .followRedirects(true)
                .followSslRedirects(true)
                .build();
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(
                CHANNEL_ID, "웹툰 다운로드", NotificationManager.IMPORTANCE_LOW));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        boolean alreadyRunning = running.getAndSet(true);
        startForeground(NOTIFICATION_ID, notification("다운로드 준비 중", 0, 0));
        if (intent == null) {
            running.set(false);
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (alreadyRunning) return START_REDELIVER_INTENT;
        cancelled = false;
        PowerManager powerManager = getSystemService(PowerManager.class);
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WebtoonViewer:MobileCrawler");
        wakeLock.acquire(6L * 60L * 60L * 1000L);
        executor.execute(() -> runJob(intent, startId));
        return START_REDELIVER_INTENT;
    }

    private void runJob(Intent intent, int startId) {
        String startUrl = intent.getStringExtra(EXTRA_START_URL);
        int startEpisode = intent.getIntExtra(EXTRA_START_EPISODE, 1);
        int endEpisode = intent.getIntExtra(EXTRA_END_EPISODE, 0);
        boolean untilFinal = intent.getBooleanExtra(EXTRA_UNTIL_FINAL, false);
        String cookie = value(intent.getStringExtra(EXTRA_COOKIE));
        Map<String, String> cookieJar = parseCookieJar(intent.getStringExtra(EXTRA_COOKIE_JAR));
        String userAgent = value(intent.getStringExtra(EXTRA_USER_AGENT));
        String firstPageJson = intent.getStringExtra(EXTRA_FIRST_PAGE);
        checkpointUrl = value(startUrl);
        checkpointEpisode = startEpisode;
        int completed = 0;
        try {
            deletePartFiles(new File(getFilesDir(), "mobile_library"));
            persistJob(intent, "running", null);
            PageData firstData = parsePageJson(firstPageJson, startUrl);
            Matcher novelMatch = NOVEL_URL.matcher(value(startUrl));
            if (novelMatch.find()) {
                completed = runNovelJob(startUrl, startEpisode, endEpisode, untilFinal,
                        cookie, userAgent, firstData);
            } else {
                completed = runWebtoonJob(startUrl, startEpisode, endEpisode, untilFinal, cookie, cookieJar,
                        userAgent, firstData);
            }
            if (cancelled) throw new InterruptedException("사용자가 작업을 중지했습니다.");
            persistJob(intent, "complete", null);
            sendProgress("complete", "전체 다운로드 완료", 0, 0, 0, completed, true, null);
            running.set(false);
            notifyNow("전체 다운로드 완료 · " + completed + "개 회차", 0, 0);
        } catch (Exception error) {
            String message = error.getMessage() == null ? "다운로드에 실패했습니다." : error.getMessage();
            persistJob(intent, cancelled ? "cancelled" : "error", message);
            sendProgress(cancelled ? "cancelled" : "error", message, 0, 0, 0,
                    completed, true, message);
            running.set(false);
            notifyNow(cancelled ? "다운로드 중지됨" : "다운로드 오류: " + message, 0, 0);
        } finally {
            running.set(false);
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
            stopForeground(false);
            stopSelf();
        }
    }

    private int runWebtoonJob(String startUrl, int requestedStart, int endEpisode, boolean untilFinal,
                              String cookie, Map<String, String> cookieJar, String userAgent,
                              PageData firstData) throws Exception {
        Matcher startMatch = WEBTOON_URL.matcher(value(startUrl));
        if (!startMatch.find()) throw new Exception("지원하는 웹툰 작품 또는 회차 URL이 아닙니다.");
        String seriesId = startMatch.group(1);
        if (requestedStart <= 0) throw new Exception("시작 회차는 1 이상이어야 합니다.");
        if (!untilFinal && endEpisode < requestedStart) {
            throw new Exception("종료 회차는 시작 회차 이상이어야 합니다.");
        }
        String[] cookieBox = {value(cookie)};
        String seriesUrl = new URL(new URL(startUrl), "/webtoon/" + seriesId).toString();

        List<EpisodeLink> episodes = new ArrayList<>();
        if (firstData != null) episodes.addAll(firstData.episodeLinks);
        try {
            episodes.addAll(fetchWebtoonEpisodeLinks(seriesUrl, seriesId, cookieBox, userAgent));
        } catch (Exception error) {
            if (episodes.isEmpty()) throw error;
        }
        if (episodes.isEmpty() && firstData != null && firstData.episode > 0) {
            episodes.add(new EpisodeLink(firstData.episode, startUrl));
        }
        Map<Integer, EpisodeLink> uniqueEpisodes = new HashMap<>();
        for (EpisodeLink link : episodes) if (link.episode > 0) uniqueEpisodes.put(link.episode, link);
        episodes = new ArrayList<>(uniqueEpisodes.values());
        episodes.sort(Comparator.comparingInt(link -> link.episode));
        if (episodes.isEmpty()) throw new Exception("작품의 회차 목록을 불러오지 못했습니다. 작품 페이지를 연 뒤 다시 시작하세요.");

        int finalEpisode = episodes.get(episodes.size() - 1).episode;
        int requestedEnd = untilFinal ? finalEpisode : endEpisode;
        if (!uniqueEpisodes.containsKey(requestedStart)) {
            throw new Exception("작품 목록에 " + requestedStart + "화가 없습니다.");
        }
        if (!uniqueEpisodes.containsKey(requestedEnd)) {
            throw new Exception("작품 목록에 " + requestedEnd + "화가 없습니다. 현재 최종 회차: " + finalEpisode + "화");
        }

        SeriesMetadata metadata = new SeriesMetadata(firstData == null ? "" : firstData.seriesTitle,
                firstData == null ? "" : firstData.description,
                firstData == null ? "" : firstData.coverUrl);
        try {
            SeriesMetadata fetched = fetchWebtoonSeriesMetadata(seriesUrl, cookieBox, userAgent);
            metadata = new SeriesMetadata(fetched.title.isEmpty() ? metadata.title : fetched.title,
                    fetched.description.length() > metadata.description.length()
                            ? fetched.description : metadata.description,
                    fetched.coverUrl.isEmpty() ? metadata.coverUrl : fetched.coverUrl);
        } catch (Exception ignored) {
        }

        int lastEpisode = requestedStart - 1;
        int completed = 0;
        boolean metadataSaved = false;
        for (EpisodeLink link : episodes) {
            if (cancelled) break;
            int episode = link.episode;
            if (episode < requestedStart) continue;
            if (episode > requestedEnd) break;
            checkpointUrl = link.url;
            checkpointEpisode = episode;
            PageData data = firstData != null && firstData.episode == episode && !firstData.images.isEmpty()
                    ? firstData : fetchWebtoonPage(link.url, cookieBox, userAgent, seriesUrl, episode);
            String seriesTitle = !metadata.title.isEmpty() ? metadata.title
                    : !data.seriesTitle.isEmpty() ? data.seriesTitle
                    : seriesTitle(data.pageTitle, episode, "webtoon-" + seriesId);
            if (!metadataSaved) {
                saveSeriesMetadata(seriesId, seriesTitle, metadata, seriesUrl, cookieJar, userAgent);
                metadataSaved = true;
            }
            String displayName = seriesTitle + " - " + episode + "화";
            downloadEpisode(seriesId, seriesTitle, displayName, episode, link.url,
                    data.images, cookieJar, userAgent, completed);
            lastEpisode = episode;
            completed++;
            sendProgress("episode-complete", displayName + " 완료", episode,
                    data.images.size(), data.images.size(), completed, false, null);
        }
        if (lastEpisode < requestedEnd) {
            throw new Exception("요청한 " + requestedEnd + "화까지 도달하지 못했습니다. 마지막 저장: " + lastEpisode + "화");
        }
        return completed;
    }

    private int runNovelJob(String startUrl, int requestedStart, int endEpisode, boolean untilFinal,
                            String cookie, String userAgent, PageData firstData) throws Exception {
        Matcher startMatch = NOVEL_URL.matcher(value(startUrl));
        if (!startMatch.find()) throw new Exception("지원하는 소설 회차 URL이 아닙니다.");
        String seriesId = startMatch.group(1);
        if (firstData == null || !firstData.novel || firstData.episode <= 0) {
            throw new Exception("소설 본문이 열린 뒤 접속 확인 · 시작을 눌러주세요.");
        }
        if (requestedStart < firstData.episode) {
            throw new Exception("소설 " + requestedStart + "화를 시작하려면 해당 회차 또는 더 앞 회차를 먼저 열어주세요.");
        }
        if (!untilFinal && endEpisode < requestedStart) {
            throw new Exception("종료 회차는 시작 회차(" + requestedStart + "화) 이상이어야 합니다.");
        }
        String[] cookieBox = {value(cookie)};
        String captchaToken = firstData.captchaToken;
        String currentUrl = startUrl;
        String previousUrl = startUrl;
        int lastEpisode = requestedStart - 1;
        int completed = 0;
        while (!cancelled && currentUrl != null) {
            Matcher episodeMatch = NOVEL_URL.matcher(currentUrl);
            if (!episodeMatch.find() || !seriesId.equals(episodeMatch.group(1))) {
                throw new Exception("다음 소설 회차 주소가 같은 작품이 아닙니다.");
            }
            checkpointUrl = currentUrl;
            checkpointEpisode = Math.max(requestedStart, lastEpisode + 1);
            PageData data = firstData != null ? firstData
                    : fetchNovelPage(currentUrl, cookieBox[0], userAgent, previousUrl, captchaToken);
            firstData = null;
            int episode = data.episode;
            checkpointEpisode = episode;
            if (episode < requestedStart) {
                previousUrl = currentUrl;
                currentUrl = validateNext(currentUrl, data.nextUrl, seriesId, true);
                continue;
            }
            if (!untilFinal && episode > endEpisode) break;
            String text = data.novelText;
            if (text.trim().isEmpty()) {
                text = downloadNovelText(currentUrl, seriesId, episodeMatch.group(2), data.token,
                        cookieBox, userAgent, captchaToken);
            }
            String seriesTitle = data.seriesTitle.isEmpty() ? "novel-" + seriesId : data.seriesTitle;
            String displayName = seriesTitle + " - " + episode + "화"
                    + (data.chapterTitle.isEmpty() ? "" : " " + data.chapterTitle);
            saveNovelChapter(seriesId, seriesTitle, displayName, data.chapterTitle, episode,
                    currentUrl, text);
            lastEpisode = episode;
            completed++;
            sendProgress("episode-complete", displayName + " 완료", episode, 1, 1,
                    completed, false, null);
            notifyNow(displayName + " 완료", 1, 1);
            if (!untilFinal && episode >= endEpisode) break;
            String nextUrl = validateNext(currentUrl, data.nextUrl, seriesId, true);
            previousUrl = currentUrl;
            currentUrl = nextUrl;
        }
        if (!untilFinal && lastEpisode < endEpisode) {
            throw new Exception("요청한 " + endEpisode + "화까지 도달하지 못했습니다. 마지막 저장: " + lastEpisode + "화");
        }
        return completed;
    }

    private void downloadEpisode(String seriesId, String seriesTitle, String displayName,
                                 int episode, String pageUrl, List<ImageItem> images,
                                 Map<String, String> cookieJar, String userAgent,
                                 int completedEpisodes) throws Exception {
        if (images.isEmpty()) throw new Exception(episode + "화 이미지 URL을 찾지 못했습니다.");
        File seriesDirectory = new File(new File(getFilesDir(), "mobile_library"),
                safeName(seriesTitle) + "__" + seriesId);
        File episodeDirectory = new File(seriesDirectory, String.format(Locale.ROOT, "%06d", episode));
        File pagesDirectory = new File(episodeDirectory, "pages");
        if (!pagesDirectory.mkdirs() && !pagesDirectory.isDirectory()) {
            throw new Exception("저장 폴더를 만들지 못했습니다.");
        }
        File completedManifest = new File(episodeDirectory, "episode.properties");
        if (completedManifest.isFile() && countPages(pagesDirectory) >= images.size()) return;
        try {
            AtomicInteger finishedPages = new AtomicInteger();
            CompletionService<Integer> completion = new ExecutorCompletionService<>(pageExecutor);
            List<Future<Integer>> futures = new ArrayList<>();
            for (int index = 0; index < images.size(); index++) {
                if (cancelled || Thread.currentThread().isInterrupted()) throw new InterruptedException("다운로드 중지");
                ImageItem item = images.get(index);
                File existing = existingPageFile(pagesDirectory, index + 1);
                if (existing != null && existing.length() > 0L) {
                    finishedPages.incrementAndGet();
                    continue;
                }
                final int pageIndex = index + 1;
                File target = new File(pagesDirectory, String.format(Locale.ROOT, "%04d.webp", pageIndex));
                futures.add(completion.submit(() -> {
                    if (cancelled || Thread.currentThread().isInterrupted()) throw new InterruptedException("다운로드 중지");
                    downloadFile(item.url, target, pageUrl,
                            cookieForUrl(cookieJar, item.url), userAgent);
                    return pageIndex;
                }));
            }
            int initial = finishedPages.get();
            String connecting = displayName + " · 고속 " + PAGE_WORKERS + "개 병렬 · "
                    + initial + "/" + images.size();
            sendProgress("connecting", connecting, episode, initial, images.size(),
                    completedEpisodes, false, null);
            notifyNow(connecting, initial, images.size());
            try {
                for (int index = 0; index < futures.size(); index++) {
                    completion.take().get();
                    int done = finishedPages.incrementAndGet();
                    String message = displayName + " · " + done + "/" + images.size()
                            + " · WebP " + WEBP_QUALITY;
                    sendProgress("downloading", message, episode, done, images.size(),
                            completedEpisodes, false, null);
                    notifyProgressThrottled(message, done, images.size());
                }
            } catch (Exception error) {
                for (Future<Integer> future : futures) future.cancel(true);
                Throwable cause = error instanceof java.util.concurrent.ExecutionException
                        ? error.getCause() : error;
                if (cause instanceof InterruptedException) throw (InterruptedException) cause;
                if (cause instanceof Exception) throw (Exception) cause;
                throw new Exception(cause);
            }
            if (finishedPages.get() != images.size()) {
                throw new Exception("일부 페이지 다운로드를 완료하지 못했습니다.");
            }
            for (int index = 0; index < images.size(); index++) {
                if (existingPageFile(pagesDirectory, index + 1) == null) {
                    throw new Exception((index + 1) + "번 페이지 파일이 없습니다.");
                }
            }
            Properties properties = new Properties();
            properties.setProperty("seriesTitle", seriesTitle);
            properties.setProperty("displayName", displayName);
            properties.setProperty("episode", String.valueOf(episode));
            properties.setProperty("sourceUrl", pageUrl);
            properties.setProperty("pageCount", String.valueOf(images.size()));
            properties.setProperty("complete", "true");
            File temporaryManifest = new File(episodeDirectory, "episode.properties.part");
            try (FileOutputStream output = new FileOutputStream(temporaryManifest)) {
                properties.store(output, "Webtoon Viewer mobile episode");
            }
            if (completedManifest.exists() && !completedManifest.delete()) {
                throw new Exception("기존 회차 정보를 갱신하지 못했습니다.");
            }
            if (!temporaryManifest.renameTo(completedManifest)) {
                throw new Exception("회차 정보를 저장하지 못했습니다.");
            }
        } finally {
            deletePartFiles(episodeDirectory);
        }
    }

    private void downloadFile(String source, File target, String referer,
                              String cookie, String userAgent) throws Exception {
        Exception last = null;
        List<String> candidates = imageCandidates(source);
        for (int attempt = 0; attempt < candidates.size(); attempt++) {
            try {
                downloadFileWithHttp2(candidates.get(attempt), target, referer, cookie, userAgent);
                return;
            } catch (InterruptedException error) {
                throw error;
            } catch (Exception error) {
                last = error;
                if (attempt + 1 < candidates.size()) Thread.sleep(500L * (attempt + 1));
            }
        }
        throw last == null ? new Exception("Image download failed") : last;
    }

    private List<String> imageCandidates(String source) throws Exception {
        URL url = new URL(source);
        boolean mirrored = false;
        for (String mirror : IMAGE_MIRRORS) {
            if (mirror.equalsIgnoreCase(url.getHost())) {
                mirrored = true;
                break;
            }
        }
        List<String> candidates = new ArrayList<>();
        if (mirrored) {
            int offset = Math.floorMod(source.hashCode(), IMAGE_MIRRORS.length);
            for (int index = 0; index < IMAGE_MIRRORS.length; index++) {
                String mirror = IMAGE_MIRRORS[(offset + index) % IMAGE_MIRRORS.length];
                candidates.add(new URL(url.getProtocol(), mirror, url.getPort(), url.getFile()).toString());
            }
        } else {
            candidates.add(source);
            candidates.add(source);
            candidates.add(source);
        }
        return candidates;
    }

    private void downloadFileWithHttp2(String source, File target, String referer,
                                       String cookie, String userAgent) throws Exception {
        File temporary = new File(target.getParentFile(), target.getName() + ".raw.part");
        if (temporary.exists()) temporary.delete();
        Request.Builder builder = new Request.Builder()
                .url(source)
                .header("User-Agent", userAgent.isEmpty()
                        ? "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126 Mobile Safari/537.36"
                        : userAgent)
                .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                .header("Accept-Language", "ko-KR,ko;q=0.9,en;q=0.7")
                .header("Sec-Fetch-Dest", "image")
                .header("Sec-Fetch-Mode", "no-cors")
                .header("Sec-Fetch-Site", "cross-site");
        if (referer != null && !referer.isEmpty()) builder.header("Referer", referer);
        if (cookie != null && !cookie.isEmpty()) builder.header("Cookie", cookie);
        try (Response response = imageClient.newCall(builder.build()).execute()) {
            if (!response.isSuccessful()) throw new Exception("Image response " + response.code());
            ResponseBody body = response.body();
            if (body == null) throw new Exception("Image response has no body");
            try (InputStream input = new BufferedInputStream(body.byteStream());
                 FileOutputStream output = new FileOutputStream(temporary)) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    if (cancelled || Thread.currentThread().isInterrupted()) throw new InterruptedException();
                    output.write(buffer, 0, read);
                }
            }
            validateImageAndCommit(temporary, target);
        } finally {
            if (temporary.exists() && !target.exists()) temporary.delete();
        }
    }

    private void downloadFileOnce(String source, File target, String referer,
                                  String cookie, String userAgent, boolean forceIpv4) throws Exception {
        File temporary = new File(target.getParentFile(), target.getName() + ".raw.part");
        if (forceIpv4) {
            downloadRawIpv4(source, temporary, referer, cookie, userAgent, 0);
            validateImageAndCommit(temporary, target);
            return;
        }
        HttpURLConnection connection = null;
        try {
            connection = open(source, cookie, userAgent, referer, forceIpv4);
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) throw new Exception("이미지 응답 " + code);
            try (InputStream input = new BufferedInputStream(connection.getInputStream());
                 FileOutputStream output = new FileOutputStream(temporary)) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    if (cancelled || Thread.currentThread().isInterrupted()) throw new InterruptedException();
                    output.write(buffer, 0, read);
                }
            }
            validateImageAndCommit(temporary, target);
        } finally {
            if (connection != null) connection.disconnect();
            if (temporary.exists() && !target.exists()) temporary.delete();
        }
    }

    private void validateImageAndCommit(File temporary, File target) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(temporary.getAbsolutePath(), bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new Exception("다운로드된 파일이 올바른 이미지가 아닙니다.");
        }
        BitmapFactory.Options decode = new BitmapFactory.Options();
        decode.inPreferredConfig = Bitmap.Config.RGB_565;
        Bitmap bitmap = BitmapFactory.decodeFile(temporary.getAbsolutePath(), decode);
        if (bitmap == null) throw new Exception("다운로드된 이미지가 완전하지 않습니다.");
        File encoded = new File(target.getParentFile(), target.getName() + ".part");
        if (encoded.exists()) encoded.delete();
        try (BufferedOutputStream output = new BufferedOutputStream(new FileOutputStream(encoded), 64 * 1024)) {
            Bitmap.CompressFormat format = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    ? Bitmap.CompressFormat.WEBP_LOSSY : Bitmap.CompressFormat.WEBP;
            if (!bitmap.compress(format, WEBP_QUALITY, output)) {
                throw new Exception("WebP 이미지 변환에 실패했습니다.");
            }
        } finally {
            bitmap.recycle();
        }
        if (encoded.length() == 0L) throw new Exception("WebP 이미지 파일이 비어 있습니다.");
        if (target.exists() && !target.delete()) throw new Exception("기존 페이지를 바꾸지 못했습니다.");
        if (!encoded.renameTo(target)) throw new Exception("페이지 파일을 저장하지 못했습니다.");
        temporary.delete();
    }

    private void downloadRawIpv4(String source, File temporary, String referer,
                                 String cookie, String userAgent, int redirects) throws Exception {
        if (redirects > 5) throw new Exception("Too many image redirects");
        URL url = new URL(source);
        List<InetAddress> addresses = new ArrayList<>();
        for (InetAddress address : InetAddress.getAllByName(url.getHost())) {
            if (address instanceof Inet4Address) addresses.add(address);
        }
        if (addresses.isEmpty()) throw new Exception("IPv4 address not found for " + url.getHost());
        Exception last = null;
        for (InetAddress address : addresses) {
            try {
                downloadRawIpv4Address(url, address, temporary, referer, cookie, userAgent, redirects);
                return;
            } catch (InterruptedException error) {
                throw error;
            } catch (Exception error) {
                last = error;
                if (temporary.exists()) temporary.delete();
            }
        }
        throw last == null ? new Exception("IPv4 image request failed") : last;
    }

    private void downloadRawIpv4Address(URL url, InetAddress ipv4, File temporary,
                                        String referer, String cookie, String userAgent,
                                        int redirects) throws Exception {
        int port = url.getPort() > 0 ? url.getPort() : url.getDefaultPort();
        Socket raw = new Socket();
        raw.connect(new InetSocketAddress(ipv4, port), 30_000);
        raw.setSoTimeout(60_000);
        Socket socket = raw;
        if ("https".equalsIgnoreCase(url.getProtocol())) {
            SSLSocket secure = (SSLSocket) HttpsURLConnection.getDefaultSSLSocketFactory()
                    .createSocket(raw, url.getHost(), port, true);
            SSLParameters parameters = secure.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            parameters.setServerNames(Collections.singletonList(new SNIHostName(url.getHost())));
            secure.setSSLParameters(parameters);
            secure.startHandshake();
            socket = secure;
        }
        try (Socket closingSocket = socket;
             BufferedInputStream input = new BufferedInputStream(closingSocket.getInputStream());
             BufferedOutputStream request = new BufferedOutputStream(closingSocket.getOutputStream())) {
            String path = url.getFile().isEmpty() ? "/" : url.getFile();
            StringBuilder headers = new StringBuilder();
            headers.append("GET ").append(path).append(" HTTP/1.1\r\n");
            headers.append("Host: ").append(url.getHost()).append("\r\n");
            headers.append("User-Agent: ").append(safeHeader(userAgent.isEmpty()
                    ? "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126 Mobile Safari/537.36" : userAgent)).append("\r\n");
            headers.append("Accept: image/avif,image/webp,image/apng,image/*,*/*;q=0.8\r\n");
            headers.append("Accept-Language: ko-KR,ko;q=0.9,en;q=0.7\r\n");
            headers.append("Accept-Encoding: identity\r\n");
            headers.append("Sec-Fetch-Dest: image\r\n");
            headers.append("Sec-Fetch-Mode: no-cors\r\n");
            headers.append("Sec-Fetch-Site: cross-site\r\n");
            headers.append("Connection: close\r\n");
            if (referer != null && !referer.isEmpty()) headers.append("Referer: ").append(safeHeader(referer)).append("\r\n");
            if (!cookie.isEmpty() && url.getHost().equalsIgnoreCase(new URL(referer).getHost())) {
                headers.append("Cookie: ").append(safeHeader(cookie)).append("\r\n");
            }
            headers.append("\r\n");
            request.write(headers.toString().getBytes(StandardCharsets.ISO_8859_1));
            request.flush();

            String statusLine = readHttpLine(input);
            Matcher status = Pattern.compile("HTTP/\\d(?:\\.\\d)?\\s+(\\d{3})").matcher(value(statusLine));
            if (!status.find()) throw new Exception("Invalid image HTTP response");
            int code = Integer.parseInt(status.group(1));
            Map<String, String> responseHeaders = new HashMap<>();
            String line;
            while (!(line = readHttpLine(input)).isEmpty()) {
                int colon = line.indexOf(':');
                if (colon > 0) responseHeaders.put(line.substring(0, colon).trim().toLowerCase(Locale.ROOT),
                        line.substring(colon + 1).trim());
            }
            if (code >= 300 && code < 400 && responseHeaders.containsKey("location")) {
                downloadRawIpv4(new URL(url, responseHeaders.get("location")).toString(), temporary,
                        referer, cookie, userAgent, redirects + 1);
                return;
            }
            if (code < 200 || code >= 300) throw new Exception("이미지 응답 " + code);
            try (FileOutputStream output = new FileOutputStream(temporary)) {
                String transfer = value(responseHeaders.get("transfer-encoding")).toLowerCase(Locale.ROOT);
                try {
                    if (transfer.contains("chunked")) copyChunked(input, output);
                    else if (responseHeaders.containsKey("content-length")) {
                        copyFixed(input, output, Long.parseLong(responseHeaders.get("content-length")));
                    } else copyUntilEnd(input, output);
                } catch (SocketException reset) {
                    if (temporary.length() == 0L) throw reset;
                }
            }
        }
    }

    private String readHttpLine(InputStream input) throws Exception {
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        int previous = -1;
        int next;
        while ((next = input.read()) != -1) {
            if (previous == '\r' && next == '\n') break;
            if (previous != -1) line.write(previous);
            previous = next;
            if (line.size() > 16 * 1024) throw new Exception("HTTP header is too large");
        }
        if (next == -1 && previous != -1) line.write(previous);
        return line.toString(StandardCharsets.ISO_8859_1.name());
    }

    private void copyChunked(InputStream input, OutputStream output) throws Exception {
        while (true) {
            String sizeLine = readHttpLine(input).trim();
            int semicolon = sizeLine.indexOf(';');
            if (semicolon >= 0) sizeLine = sizeLine.substring(0, semicolon);
            long size = Long.parseLong(sizeLine, 16);
            if (size == 0) { readHttpLine(input); return; }
            copyFixed(input, output, size);
            readHttpLine(input);
        }
    }

    private void copyFixed(InputStream input, OutputStream output, long remaining) throws Exception {
        byte[] buffer = new byte[64 * 1024];
        while (remaining > 0) {
            if (cancelled || Thread.currentThread().isInterrupted()) throw new InterruptedException();
            int read = input.read(buffer, 0, (int) Math.min(buffer.length, remaining));
            if (read < 0) throw new Exception("Image response ended early");
            output.write(buffer, 0, read);
            remaining -= read;
        }
    }

    private void copyUntilEnd(InputStream input, OutputStream output) throws Exception {
        byte[] buffer = new byte[64 * 1024];
        int read;
        long total = 0L;
        try {
            while ((read = input.read(buffer)) != -1) {
                if (cancelled || Thread.currentThread().isInterrupted()) throw new InterruptedException();
                output.write(buffer, 0, read);
                total += read;
            }
        } catch (SocketException reset) {
            if (total == 0L) throw reset;
        }
    }

    private String safeHeader(String value) { return value(value).replace("\r", "").replace("\n", ""); }

    private PageData fetchNovelPage(String url, String cookie, String userAgent, String referer,
                                    String captchaToken) throws Exception {
        Exception last = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                return fetchNovelPageOnce(url, cookie, userAgent, referer, attempt > 1, captchaToken);
            } catch (InterruptedException error) {
                throw error;
            } catch (Exception error) {
                last = error;
                if (attempt < 3) Thread.sleep(500L * attempt);
            }
        }
        throw last == null ? new Exception("소설 회차 페이지를 불러오지 못했습니다.") : last;
    }

    private PageData fetchNovelPageOnce(String url, String cookie, String userAgent, String referer,
                                        boolean forceIpv4, String captchaToken) throws Exception {
        HttpURLConnection connection = open(url, cookie, userAgent, referer, forceIpv4);
        try {
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) throw new Exception("소설 회차 페이지 응답 " + code);
            String html = readText(connection.getInputStream());
            String normalized = html.replace("\\\"", "\"").replace("\\/", "/");
            Matcher urlMatch = NOVEL_URL.matcher(url);
            if (!urlMatch.find()) throw new Exception("올바른 소설 회차 주소가 아닙니다.");
            String seriesId = urlMatch.group(1);

            int episode = numberIn(firstMatch(normalized,
                    "\"episodeNo\"\\s*:\\s*\"(\\d+)\""), 0);
            if (episode <= 0) {
                episode = numberIn(firstMatch(normalized, "<strong[^>]*>\\s*(\\d+)\\s*화\\s*</strong>"), 0);
            }
            String token = firstMatch(normalized, "\"token\"\\s*:\\s*\"([^\"]+)\"");
            String seriesTitle = stripTags(htmlDecode(firstMatch(normalized,
                    "<a[^>]*href=[\"']/novel/" + Pattern.quote(seriesId)
                            + "/?[\"'][^>]*>(.*?)</a>"))).trim();
            String chapterTitle = stripTags(htmlDecode(firstMatch(normalized,
                    "<h1[^>]*class=[\"'][^\"']*ne-h1[^\"']*[\"'][^>]*>(.*?)</h1>"))).trim();
            String next = nextEpisodeUrl(normalized, url);
            Matcher title = TITLE_TAG.matcher(normalized);
            String pageTitle = title.find() ? stripTags(htmlDecode(title.group(1))).trim() : "";
            if (episode <= 0 || token.isEmpty()) {
                throw new Exception("소설 회차 번호 또는 본문 토큰을 찾지 못했습니다.");
            }
            return new PageData(true, pageTitle, Collections.emptyList(), next,
                    seriesTitle, chapterTitle, episode, "", token, captchaToken);
        } finally {
            connection.disconnect();
        }
    }

    private String downloadNovelText(String pageUrl, String novelId, String episodeId,
                                     String token, String[] cookieBox, String userAgent,
                                     String captchaToken) throws Exception {
        if (token == null || token.isEmpty()) throw new Exception("소설 본문 토큰이 없습니다.");
        String nv = cookieValue(cookieBox[0], "nv");
        if (nv.isEmpty()) {
            issueNovelSession(pageUrl, cookieBox, userAgent);
            nv = cookieValue(cookieBox[0], "nv");
        }
        if (nv.isEmpty()) throw new Exception("소설 세션이 없습니다. 페이지 본문이 열린 뒤 다시 시작하세요.");

        byte[] nonceBytes = new byte[24];
        new SecureRandom().nextBytes(nonceBytes);
        String nonce = base64Url(nonceBytes);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(nv.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String proof = base64Url(mac.doFinal((token + "." + nonce).getBytes(StandardCharsets.UTF_8)));
        JSONObject payload = new JSONObject();
        payload.put("novelId", novelId);
        payload.put("episodeId", episodeId);
        payload.put("token", token);
        payload.put("nonce", nonce);
        payload.put("proof", proof);
        if (captchaToken != null && !captchaToken.isEmpty()) payload.put("captchaToken", captchaToken);

        String apiUrl = new URL(new URL(pageUrl), "/api/novel-content").toString();
        Request request = new Request.Builder().url(apiUrl)
                .post(RequestBody.create(payload.toString(), MediaType.parse("application/json; charset=utf-8")))
                .header("User-Agent", userAgent.isEmpty()
                        ? "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126 Mobile Safari/537.36"
                        : userAgent)
                .header("Accept", "application/json")
                .header("Referer", pageUrl)
                .header("Cookie", cookieBox[0])
                .header("x-novel-client", "shadow-v3")
                .header("x-nv-session", nv)
                .build();
        try (Response response = imageClient.newCall(request).execute()) {
            mergeResponseCookies(response, cookieBox);
            ResponseBody body = response.body();
            JSONObject result = new JSONObject(body == null ? "{}" : body.string());
            if (!response.isSuccessful() || !result.optBoolean("ok", false)) {
                String error = result.optString("error", "HTTP " + response.code());
                if (error.contains("captcha")) {
                    throw new Exception("소설 사이트의 사람 확인이 필요합니다. 페이지에서 퍼즐을 완료한 뒤 다시 시작하세요.");
                }
                throw new Exception("소설 본문 요청 실패: " + error);
            }
            String encrypted = result.optString("payload", "");
            if (encrypted.isEmpty()) throw new Exception("소설 본문 응답이 비어 있습니다.");
            String seedPart = nv.split("\\.", 2)[0];
            byte[] seed = Base64.decode(padBase64(seedPart), Base64.URL_SAFE | Base64.NO_WRAP);
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            sha.update(seed);
            sha.update((":" + novelId + ":" + episodeId + ":v3").getBytes(StandardCharsets.UTF_8));
            byte[] key = sha.digest();
            byte[] packed = Base64.decode(padBase64(encrypted), Base64.URL_SAFE | Base64.NO_WRAP);
            if (packed.length < 28) throw new Exception("소설 본문 암호 데이터가 올바르지 않습니다.");
            byte[] iv = java.util.Arrays.copyOfRange(packed, 0, 12);
            byte[] ciphertext = java.util.Arrays.copyOfRange(packed, 12, packed.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
            String decoded = new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
            return novelPayloadToText(decoded);
        }
    }

    private void issueNovelSession(String pageUrl, String[] cookieBox, String userAgent) throws Exception {
        String issueUrl = new URL(new URL(pageUrl), "/api/nv-issue").toString();
        Request request = new Request.Builder().url(issueUrl)
                .post(RequestBody.create(new byte[0], null))
                .header("User-Agent", userAgent)
                .header("Referer", pageUrl)
                .header("Cookie", cookieBox[0])
                .build();
        try (Response response = imageClient.newCall(request).execute()) {
            mergeResponseCookies(response, cookieBox);
            if (!response.isSuccessful()) throw new Exception("소설 세션 발급 실패 " + response.code());
        }
    }

    private void mergeResponseCookies(Response response, String[] cookieBox) {
        Map<String, String> values = new java.util.LinkedHashMap<>();
        for (String part : value(cookieBox[0]).split(";")) {
            int equals = part.indexOf('=');
            if (equals > 0) values.put(part.substring(0, equals).trim(), part.substring(equals + 1).trim());
        }
        for (String header : response.headers("Set-Cookie")) {
            String pair = header.split(";", 2)[0];
            int equals = pair.indexOf('=');
            if (equals > 0) values.put(pair.substring(0, equals).trim(), pair.substring(equals + 1).trim());
        }
        StringBuilder merged = new StringBuilder();
        for (Map.Entry<String, String> entry : values.entrySet()) {
            if (merged.length() > 0) merged.append("; ");
            merged.append(entry.getKey()).append('=').append(entry.getValue());
        }
        cookieBox[0] = merged.toString();
    }

    private String novelPayloadToText(String decoded) throws Exception {
        if (!decoded.trim().startsWith("{")) return decoded.trim();
        JSONObject object = new JSONObject(decoded);
        String kind = object.optString("kind", "");
        if ("html".equals(kind)) {
            return normalizeNovelText(Html.fromHtml(object.optString("html", ""), Html.FROM_HTML_MODE_LEGACY)
                    .toString());
        }
        JSONArray paragraphs = object.optJSONArray("paragraphs");
        if (paragraphs == null) return decoded.trim();
        List<String> values = new ArrayList<>();
        for (int index = 0; index < paragraphs.length(); index++) values.add(paragraphs.optString(index, ""));
        if ("text-shuffled".equals(kind)) {
            JSONArray perm = object.optJSONArray("perm");
            if (perm != null && perm.length() == values.size()) {
                List<String> ordered = new ArrayList<>(Collections.nCopies(values.size(), ""));
                boolean valid = true;
                Set<Integer> used = new HashSet<>();
                for (int index = 0; index < values.size(); index++) {
                    int position = perm.optInt(index, -1);
                    if (position < 0 || position >= values.size() || !used.add(position)) { valid = false; break; }
                    ordered.set(position, values.get(index));
                }
                if (valid) values = ordered;
            }
        }
        StringBuilder text = new StringBuilder();
        for (String paragraph : values) {
            String cleaned = paragraph.trim();
            if (cleaned.isEmpty()) continue;
            if (text.length() > 0) text.append("\n\n");
            text.append(cleaned);
        }
        return normalizeNovelText(text.toString());
    }

    private String normalizeNovelText(String text) {
        return value(text).replace("\r\n", "\n").replace('\r', '\n')
                .replaceAll("[ \\t]+\\n", "\n").replaceAll("\\n{3,}", "\n\n").trim();
    }

    private void saveNovelChapter(String seriesId, String seriesTitle, String displayName,
                                  String chapterTitle, int episode, String sourceUrl,
                                  String text) throws Exception {
        File seriesDirectory = new File(new File(getFilesDir(), "mobile_library"),
                safeName(seriesTitle) + "__novel_" + seriesId);
        File chapterDirectory = new File(seriesDirectory, String.format(Locale.ROOT, "%06d", episode));
        if (!chapterDirectory.mkdirs() && !chapterDirectory.isDirectory()) {
            throw new Exception("소설 저장 폴더를 만들지 못했습니다.");
        }
        File chapter = new File(chapterDirectory, "chapter.txt");
        File manifest = new File(chapterDirectory, "novel.properties");
        if (manifest.isFile() && chapter.isFile() && chapter.length() > 0L) return;
        File chapterPart = new File(chapterDirectory, "chapter.txt.part");
        try (FileOutputStream output = new FileOutputStream(chapterPart)) {
            output.write(text.getBytes(StandardCharsets.UTF_8));
        }
        if (chapter.exists() && !chapter.delete()) throw new Exception("기존 소설 본문을 바꾸지 못했습니다.");
        if (!chapterPart.renameTo(chapter)) throw new Exception("소설 본문을 저장하지 못했습니다.");

        Properties properties = new Properties();
        properties.setProperty("seriesTitle", seriesTitle);
        properties.setProperty("displayName", displayName);
        properties.setProperty("chapterTitle", value(chapterTitle));
        properties.setProperty("episode", String.valueOf(episode));
        properties.setProperty("sourceUrl", sourceUrl);
        properties.setProperty("complete", "true");
        File part = new File(chapterDirectory, "novel.properties.part");
        try (FileOutputStream output = new FileOutputStream(part)) {
            properties.store(output, "Webtoon Viewer mobile novel chapter");
        }
        if (manifest.exists() && !manifest.delete()) throw new Exception("기존 소설 회차 정보를 바꾸지 못했습니다.");
        if (!part.renameTo(manifest)) throw new Exception("소설 회차 정보를 저장하지 못했습니다.");
    }

    private String nextEpisodeUrl(String html, String baseUrl) throws Exception {
        Matcher anchors = ANCHOR_TAG.matcher(html);
        while (anchors.find()) {
            String text = stripTags(htmlDecode(anchors.group(2))).replaceAll("\\s", "");
            if (!text.contains("다음화")) continue;
            String href = attribute(anchors.group(1), "href");
            return href.isEmpty() ? null : absoluteUrl(baseUrl, htmlDecode(href));
        }
        return null;
    }

    private String firstMatch(String text, String regex) {
        Matcher matcher = Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(value(text));
        return matcher.find() ? matcher.group(1) : "";
    }

    private String cookieValue(String cookies, String name) {
        for (String part : value(cookies).split(";")) {
            int equals = part.indexOf('=');
            if (equals > 0 && name.equals(part.substring(0, equals).trim())) {
                return part.substring(equals + 1).trim();
            }
        }
        return "";
    }

    private String base64Url(byte[] bytes) {
        return Base64.encodeToString(bytes, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
    }

    private String padBase64(String value) {
        int missing = (4 - value.length() % 4) % 4;
        StringBuilder padded = new StringBuilder(value);
        for (int index = 0; index < missing; index++) padded.append('=');
        return padded.toString();
    }

    private List<EpisodeLink> fetchWebtoonEpisodeLinks(String seriesUrl, String seriesId,
                                                        String[] cookieBox, String userAgent) throws Exception {
        String apiUrl = new URL(new URL(seriesUrl), "/api/webtoon/" + seriesId + "/episodes").toString();
        Request.Builder builder = new Request.Builder().url(apiUrl).get()
                .header("User-Agent", userAgent.isEmpty()
                        ? "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126 Mobile Safari/537.36"
                        : userAgent)
                .header("Accept", "application/json")
                .header("Accept-Language", "ko-KR,ko;q=0.9,en;q=0.7")
                .header("Referer", seriesUrl);
        if (!cookieBox[0].isEmpty()) builder.header("Cookie", cookieBox[0]);
        String bodyText;
        try (Response response = imageClient.newCall(builder.build()).execute()) {
            mergeResponseCookies(response, cookieBox);
            ResponseBody body = response.body();
            bodyText = body == null ? "" : body.string();
            if (!response.isSuccessful()) throw new Exception("웹툰 회차 목록 응답 " + response.code());
        }
        JSONArray array;
        if (bodyText.trim().startsWith("[")) {
            array = new JSONArray(bodyText);
        } else {
            JSONObject root = new JSONObject(bodyText);
            array = root.optJSONArray("episodes");
            if (array == null && root.optJSONObject("data") != null) {
                array = root.optJSONObject("data").optJSONArray("episodes");
            }
            if (array == null) array = root.optJSONArray("items");
        }
        if (array == null) throw new Exception("웹툰 회차 목록 형식을 확인하지 못했습니다.");
        List<EpisodeLink> result = new ArrayList<>();
        for (int index = 0; index < array.length(); index++) {
            JSONObject item = array.optJSONObject(index);
            if (item == null) continue;
            String id = firstNotEmpty(item.optString("sourceEpisodeId", ""),
                    item.optString("episodeId", ""), item.optString("sourceId", ""),
                    item.optString("id", ""));
            int episode = firstPositive(item.optInt("episodeNumber", 0), item.optInt("episodeNo", 0),
                    item.optInt("sourceEpisodeNo", 0), item.optInt("episode", 0),
                    item.optInt("no", 0), item.optInt("number", 0));
            if (episode <= 0) {
                String label = firstNotEmpty(item.optString("episodeLabel", ""),
                        item.optString("title", ""), item.optString("name", ""));
                Matcher match = Pattern.compile("(\\d+)\\s*화").matcher(label);
                if (match.find()) episode = Integer.parseInt(match.group(1));
            }
            if (!id.isEmpty() && episode > 0) {
                result.add(new EpisodeLink(episode,
                        new URL(new URL(seriesUrl), "/webtoon/" + seriesId + "/" + id).toString()));
            }
        }
        return result;
    }

    private String firstNotEmpty(String... values) {
        for (String item : values) if (item != null && !item.trim().isEmpty()) return item.trim();
        return "";
    }

    private int firstPositive(int... values) {
        for (int item : values) if (item > 0) return item;
        return 0;
    }

    private SeriesMetadata fetchWebtoonSeriesMetadata(String seriesUrl, String[] cookieBox,
                                                       String userAgent) throws Exception {
        Request.Builder builder = new Request.Builder().url(seriesUrl).get()
                .header("User-Agent", userAgent.isEmpty()
                        ? "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126 Mobile Safari/537.36"
                        : userAgent)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "ko-KR,ko;q=0.9,en;q=0.7");
        if (!cookieBox[0].isEmpty()) builder.header("Cookie", cookieBox[0]);
        String html;
        try (Response response = imageClient.newCall(builder.build()).execute()) {
            mergeResponseCookies(response, cookieBox);
            if (!response.isSuccessful()) throw new Exception("작품 정보 응답 " + response.code());
            ResponseBody body = response.body();
            html = body == null ? "" : body.string();
        }
        String normalized = html.replace("\\\"", "\"").replace("\\/", "/")
                .replace("\\u0026", "&");
        String title = htmlDecode(metaContent(normalized, "og:title"));
        int separator = title.indexOf(" - ");
        if (separator > 0) title = title.substring(0, separator).trim();
        if (title.isEmpty()) {
            title = stripTags(htmlDecode(firstMatch(normalized,
                    "<h1[^>]*>(.*?)</h1>"))).trim();
        }
        String description = htmlDecode(metaContent(normalized, "og:description"));
        if (description.isEmpty()) description = htmlDecode(metaContent(normalized, "description"));
        String cover = htmlDecode(metaContent(normalized, "og:image"));
        if (!cover.isEmpty()) cover = absoluteUrl(seriesUrl, cover);
        return new SeriesMetadata(title, description, cover);
    }

    private String metaContent(String html, String requestedName) {
        Matcher matcher = META_TAG.matcher(html);
        while (matcher.find()) {
            String tag = matcher.group();
            String name = firstNotEmpty(attribute(tag, "property"), attribute(tag, "name"));
            if (requestedName.equalsIgnoreCase(name)) return attribute(tag, "content");
        }
        return "";
    }

    private void saveSeriesMetadata(String seriesId, String seriesTitle, SeriesMetadata metadata,
                                    String seriesUrl, Map<String, String> cookieJar,
                                    String userAgent) {
        try {
            File seriesDirectory = new File(new File(getFilesDir(), "mobile_library"),
                    safeName(seriesTitle) + "__" + seriesId);
            if (!seriesDirectory.mkdirs() && !seriesDirectory.isDirectory()) return;
            Properties properties = new Properties();
            properties.setProperty("seriesTitle", seriesTitle);
            properties.setProperty("description", metadata.description);
            properties.setProperty("coverUrl", metadata.coverUrl);
            properties.setProperty("sourceUrl", seriesUrl);
            properties.setProperty("type", "webtoon");
            File part = new File(seriesDirectory, "series.properties.part");
            try (FileOutputStream output = new FileOutputStream(part)) {
                properties.store(output, "Webtoon Viewer mobile series");
            }
            File manifest = new File(seriesDirectory, "series.properties");
            if (manifest.exists()) manifest.delete();
            part.renameTo(manifest);
            File cover = new File(seriesDirectory, "cover.webp");
            if (!metadata.coverUrl.isEmpty() && (!cover.isFile() || cover.length() == 0L)) {
                try {
                    downloadFile(metadata.coverUrl, cover, seriesUrl,
                            cookieForUrl(cookieJar, metadata.coverUrl), userAgent);
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
    }

    private PageData fetchWebtoonPage(String url, String[] cookieBox, String userAgent,
                                      String referer, int expectedEpisode) throws Exception {
        Exception last = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                return fetchWebtoonPageOnce(url, cookieBox, userAgent, referer, expectedEpisode);
            } catch (InterruptedException error) {
                throw error;
            } catch (Exception error) {
                last = error;
                if (attempt < 3) Thread.sleep(450L * attempt);
            }
        }
        throw last == null ? new Exception("웹툰 회차 정보를 불러오지 못했습니다.") : last;
    }

    private PageData fetchWebtoonPageOnce(String url, String[] cookieBox, String userAgent,
                                          String referer, int expectedEpisode) throws Exception {
        Request.Builder pageRequest = new Request.Builder().url(url)
                .get()
                .header("User-Agent", userAgent.isEmpty()
                        ? "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126 Mobile Safari/537.36"
                        : userAgent)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "ko-KR,ko;q=0.9,en;q=0.7");
        if (!cookieBox[0].isEmpty()) pageRequest.header("Cookie", cookieBox[0]);
        if (referer != null && !referer.isEmpty()) pageRequest.header("Referer", referer);
        String html;
        try (Response response = imageClient.newCall(pageRequest.build()).execute()) {
            mergeResponseCookies(response, cookieBox);
            if (!response.isSuccessful()) throw new Exception("웹툰 회차 페이지 응답 " + response.code());
            ResponseBody body = response.body();
            if (body == null) throw new Exception("웹툰 회차 페이지가 비어 있습니다.");
            html = body.string();
        }
        String normalized = html.replace("\\\"", "\"").replace("\\/", "/")
                .replace("\\u0026", "&");
        Matcher urlMatch = WEBTOON_URL.matcher(url);
        if (!urlMatch.find()) throw new Exception("올바른 웹툰 회차 주소가 아닙니다.");
        String workId = urlMatch.group(1);
        int episode = numberIn(firstMatch(normalized,
                "\"episodeNumber\"\\s*:\\s*\"?(\\d+)\"?"), expectedEpisode);
        if (episode <= 0) episode = expectedEpisode;
        String episodeId = new URL(url).getPath();
        episodeId = episodeId.substring(episodeId.lastIndexOf('/') + 1);
        String workTitle = htmlDecode(firstMatch(normalized,
                "\"workTitle\"\\s*:\\s*\"([^\"]+)\"")).trim();
        String imagesToken = firstMatch(normalized,
                "\"imagesToken\"\\s*:\\s*\"([^\"]+)\"");
        String nextEpisodeId = firstMatch(normalized,
                "\"nextEpId\"\\s*:\\s*\"([^\"]+)\"");
        String next = nextEpisodeId.isEmpty() ? null
                : new URL(new URL(url), "/webtoon/" + workId + "/" + nextEpisodeId).toString();
        Matcher title = TITLE_TAG.matcher(normalized);
        String pageTitle = title.find() ? stripTags(htmlDecode(title.group(1))).trim() : "";
        if (imagesToken.isEmpty()) {
            throw new Exception(episode + "화 이미지 토큰을 찾지 못했습니다.");
        }
        List<ImageItem> images = downloadWebtoonImageList(url, workId, episodeId,
                imagesToken, cookieBox, userAgent);
        if (images.isEmpty()) throw new Exception(episode + "화 이미지 주소를 찾지 못했습니다.");
        String series = workTitle.isEmpty() ? seriesTitle(pageTitle, episode, "webtoon-" + workId)
                : workTitle;
        return new PageData(false, series + " " + episode + "화", images, next,
                series, "", episode, "", imagesToken, "");
    }

    private List<ImageItem> downloadWebtoonImageList(String pageUrl, String workId,
                                                     String episodeId, String imagesToken,
                                                     String[] cookieBox, String userAgent) throws Exception {
        String nv = cookieValue(cookieBox[0], "nv");
        if (nv.isEmpty()) {
            issueNovelSession(pageUrl, cookieBox, userAgent);
            nv = cookieValue(cookieBox[0], "nv");
        }
        if (nv.isEmpty()) throw new Exception("웹툰 세션이 없습니다. 페이지를 다시 연 뒤 시작하세요.");
        byte[] nonceBytes = new byte[24];
        new SecureRandom().nextBytes(nonceBytes);
        String nonce = base64Url(nonceBytes);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(nv.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String proof = base64Url(mac.doFinal(
                (imagesToken + "." + nonce).getBytes(StandardCharsets.UTF_8)));
        JSONObject payload = new JSONObject();
        payload.put("workId", workId);
        payload.put("episodeId", episodeId);
        payload.put("token", imagesToken);
        payload.put("nonce", nonce);
        payload.put("proof", proof);
        String apiUrl = new URL(new URL(pageUrl), "/api/webtoon-images").toString();
        Request request = new Request.Builder().url(apiUrl)
                .post(RequestBody.create(payload.toString(), MediaType.parse("application/json; charset=utf-8")))
                .header("User-Agent", userAgent.isEmpty()
                        ? "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126 Mobile Safari/537.36"
                        : userAgent)
                .header("Accept", "application/json")
                .header("Referer", pageUrl)
                .header("Cookie", cookieBox[0])
                .header("x-images-client", "viewer-v1")
                .header("x-nv-session", nv)
                .build();
        try (Response response = imageClient.newCall(request).execute()) {
            mergeResponseCookies(response, cookieBox);
            ResponseBody body = response.body();
            JSONObject result = new JSONObject(body == null ? "{}" : body.string());
            if (!response.isSuccessful() || !result.optBoolean("ok", false)) {
                String error = result.optString("error", "HTTP " + response.code());
                if (error.contains("ad_ack") || error.contains("fingerprint")) {
                    throw new Exception("다음 화 접속 확인이 만료되었습니다. 페이지를 다시 연 뒤 시작하세요.");
                }
                throw new Exception("웹툰 이미지 목록 요청 실패: " + error);
            }
            JSONArray array = result.optJSONArray("images");
            if (array == null) throw new Exception("웹툰 이미지 목록 응답이 비어 있습니다.");
            List<ImageItem> images = new ArrayList<>();
            for (int index = 0; index < array.length(); index++) {
                JSONObject item = array.optJSONObject(index);
                if (item == null) continue;
                String source = item.optString("src", "");
                if (source.isEmpty()) {
                    JSONArray candidates = item.optJSONArray("srcCandidates");
                    if (candidates != null && candidates.length() > 0) {
                        source = candidates.optString(0, "");
                    }
                }
                if (source.isEmpty()) continue;
                images.add(new ImageItem(item.optInt("page", index + 1),
                        absoluteUrl(pageUrl, source)));
            }
            images.sort(Comparator.comparingInt(item -> item.page));
            return images;
        }
    }

    private PageData fetchPage(String url, String cookie, String userAgent, String referer) throws Exception {
        Exception last = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                return fetchPageOnce(url, cookie, userAgent, referer, attempt > 1);
            } catch (InterruptedException error) {
                throw error;
            } catch (Exception error) {
                last = error;
                if (attempt < 3) Thread.sleep(900L * attempt);
            }
        }
        throw last == null ? new Exception("Episode page download failed") : last;
    }

    private PageData fetchPageOnce(String url, String cookie, String userAgent, String referer,
                                   boolean forceIpv4) throws Exception {
        HttpURLConnection connection = open(url, cookie, userAgent, referer, forceIpv4);
        try {
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) throw new Exception("회차 페이지 응답 " + code);
            String html = readText(connection.getInputStream());
            List<ImageItem> images = new ArrayList<>();
            Matcher tags = IMAGE_TAG.matcher(html);
            int position = 0;
            while (tags.find()) {
                String tag = tags.group();
                String className = attribute(tag, "class");
                String alt = attribute(tag, "alt");
                if (!className.contains("viewer-ratio-img") && !alt.toLowerCase(Locale.ROOT).startsWith("page ")) continue;
                String source = firstNonEmpty(attribute(tag, "data-original"),
                        attribute(tag, "data-src"), attribute(tag, "src"));
                if (source.isEmpty()) continue;
                int page = numberIn(alt, ++position);
                images.add(new ImageItem(page, absoluteUrl(url, htmlDecode(source))));
            }
            images.sort(Comparator.comparingInt(item -> item.page));
            String next = null;
            Matcher anchors = ANCHOR_TAG.matcher(html);
            while (anchors.find()) {
                String text = stripTags(htmlDecode(anchors.group(2))).replaceAll("\\s", "");
                if (!text.contains("다음화")) continue;
                String href = attribute(anchors.group(1), "href");
                if (!href.isEmpty()) next = absoluteUrl(url, htmlDecode(href));
                break;
            }
            Matcher title = TITLE_TAG.matcher(html);
            String pageTitle = title.find() ? stripTags(htmlDecode(title.group(1))).trim() : "";
            if (images.isEmpty()) {
                throw new Exception("페이지 이미지를 찾지 못했습니다. WebView에서 접속 확인을 다시 해주세요.");
            }
            return new PageData(pageTitle, images, next);
        } finally {
            connection.disconnect();
        }
    }

    private PageData parsePageJson(String json, String baseUrl) throws Exception {
        if (json == null || json.isEmpty()) return null;
        JSONObject object = new JSONObject(json);
        String kind = object.optString("kind", "webtoon");
        String next = object.optString("nextUrl", "");
        if ("novel".equals(kind)) {
            return new PageData(true, object.optString("title", ""), Collections.emptyList(),
                    next.isEmpty() ? null : absoluteUrl(baseUrl, next),
                    object.optString("seriesTitle", ""), object.optString("chapterTitle", ""),
                    object.optInt("episode", 0), object.optString("novelText", ""), "",
                    object.optString("captchaToken", ""));
        }
        JSONArray array = object.optJSONArray("images");
        List<ImageItem> images = new ArrayList<>();
        if (array != null) {
            for (int index = 0; index < array.length(); index++) {
                JSONObject item = array.getJSONObject(index);
                images.add(new ImageItem(item.optInt("page", index + 1),
                        absoluteUrl(baseUrl, item.getString("url"))));
            }
        }
        images.sort(Comparator.comparingInt(item -> item.page));
        List<EpisodeLink> links = new ArrayList<>();
        JSONArray episodeArray = object.optJSONArray("episodes");
        if (episodeArray != null) {
            for (int index = 0; index < episodeArray.length(); index++) {
                JSONObject item = episodeArray.optJSONObject(index);
                if (item == null) continue;
                int episode = item.optInt("episode", 0);
                String url = item.optString("url", "");
                if (episode > 0 && !url.isEmpty()) {
                    links.add(new EpisodeLink(episode, absoluteUrl(baseUrl, url)));
                }
            }
        }
        return new PageData(false, object.optString("title", ""), images,
                next.isEmpty() ? null : absoluteUrl(baseUrl, next),
                object.optString("seriesTitle", ""), "", object.optInt("episode", 0),
                "", "", "", object.optString("description", ""),
                object.optString("coverUrl", ""), links);
    }

    private HttpURLConnection open(String url, String cookie, String userAgent, String referer,
                                   boolean forceIpv4) throws Exception {
        URL targetUrl = new URL(url);
        HttpURLConnection connection;
        if (forceIpv4) connection = openIpv4(targetUrl);
        else connection = (HttpURLConnection) targetUrl.openConnection();
        connection.setConnectTimeout(forceIpv4 ? 30_000 : 12_000);
        connection.setReadTimeout(60_000);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty("User-Agent", userAgent.isEmpty()
                ? "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126 Mobile Safari/537.36" : userAgent);
        connection.setRequestProperty("Accept-Language", "ko-KR,ko;q=0.9,en;q=0.7");
        connection.setRequestProperty("Accept", "*/*");
        boolean sameHost = referer == null || referer.isEmpty()
                || targetUrl.getHost().equalsIgnoreCase(new URL(referer).getHost());
        if (!cookie.isEmpty() && sameHost) connection.setRequestProperty("Cookie", cookie);
        if (referer != null && !referer.isEmpty()) connection.setRequestProperty("Referer", referer);
        return connection;
    }

    private HttpURLConnection openIpv4(URL original) throws Exception {
        InetAddress ipv4 = null;
        for (InetAddress address : InetAddress.getAllByName(original.getHost())) {
            if (address instanceof Inet4Address) { ipv4 = address; break; }
        }
        if (ipv4 == null) throw new Exception("IPv4 address not found for " + original.getHost());
        int port = original.getPort() > 0 ? original.getPort() : original.getDefaultPort();
        URL resolved = new URL(original.getProtocol(), ipv4.getHostAddress(), port, original.getFile());
        HttpURLConnection connection = (HttpURLConnection) resolved.openConnection();
        String hostHeader = original.getHost();
        if (original.getPort() > 0 && original.getPort() != original.getDefaultPort()) {
            hostHeader += ":" + original.getPort();
        }
        connection.setRequestProperty("Host", hostHeader);
        if (connection instanceof HttpsURLConnection) {
            HttpsURLConnection secure = (HttpsURLConnection) connection;
            secure.setSSLSocketFactory(new HostnameSslSocketFactory(
                    HttpsURLConnection.getDefaultSSLSocketFactory(), original.getHost(), ipv4));
            secure.setHostnameVerifier((ignored, session) ->
                    HttpsURLConnection.getDefaultHostnameVerifier().verify(original.getHost(), session));
        }
        return connection;
    }

    private String validateNext(String currentUrl, String nextUrl, String seriesId,
                                boolean novel) throws Exception {
        if (nextUrl == null || nextUrl.isEmpty()) return null;
        URL current = new URL(currentUrl);
        URL next = new URL(current, nextUrl);
        String expected = (novel ? "/novel/" : "/webtoon/") + seriesId + "/";
        if (!current.getProtocol().equals(next.getProtocol()) || !current.getHost().equals(next.getHost())
                || !next.getPath().contains(expected)) {
            throw new Exception("예상하지 못한 다음 회차 주소입니다.");
        }
        return next.toString();
    }

    private void persistJob(Intent intent, String status, String error) {
        try {
            File jobs = new File(getFilesDir(), "mobile_jobs");
            jobs.mkdirs();
            Properties properties = new Properties();
            properties.setProperty("startUrl", value(intent.getStringExtra(EXTRA_START_URL)));
            properties.setProperty("startEpisode", String.valueOf(intent.getIntExtra(EXTRA_START_EPISODE, 1)));
            properties.setProperty("endEpisode", String.valueOf(intent.getIntExtra(EXTRA_END_EPISODE, 0)));
            properties.setProperty("untilFinal", String.valueOf(intent.getBooleanExtra(EXTRA_UNTIL_FINAL, false)));
            properties.setProperty("cookie", value(intent.getStringExtra(EXTRA_COOKIE)));
            properties.setProperty("cookieJar", value(intent.getStringExtra(EXTRA_COOKIE_JAR)));
            properties.setProperty("userAgent", value(intent.getStringExtra(EXTRA_USER_AGENT)));
            properties.setProperty("firstPage", value(intent.getStringExtra(EXTRA_FIRST_PAGE)));
            properties.setProperty("resumeUrl", checkpointUrl.isEmpty()
                    ? value(intent.getStringExtra(EXTRA_START_URL)) : checkpointUrl);
            properties.setProperty("resumeEpisode", String.valueOf(checkpointEpisode > 0
                    ? checkpointEpisode : intent.getIntExtra(EXTRA_START_EPISODE, 1)));
            properties.setProperty("status", status);
            if (error != null) properties.setProperty("error", error);
            try (FileOutputStream output = new FileOutputStream(new File(jobs, "last.properties"))) {
                properties.store(output, "Mobile crawler resumable job");
            }
        } catch (Exception ignored) {
        }
    }

    private void sendProgress(String phase, String message, int episode, int current, int total,
                              int completedEpisodes, boolean finished, String error) {
        Intent update = new Intent(ACTION_PROGRESS).setPackage(getPackageName());
        update.putExtra("phase", phase);
        update.putExtra("message", message);
        update.putExtra("episode", episode);
        update.putExtra("current", current);
        update.putExtra("total", total);
        update.putExtra("completedEpisodes", completedEpisodes);
        update.putExtra("resumeUrl", checkpointUrl);
        update.putExtra("resumeEpisode", checkpointEpisode);
        update.putExtra("finished", finished);
        if (error != null) update.putExtra("error", error);
        sendBroadcast(update);
    }

    private Notification notification(String message, int current, int total) {
        Intent launch = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, launch,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("웹툰 모바일 다운로드")
                .setContentText(message)
                .setContentIntent(pendingIntent)
                .setOnlyAlertOnce(true)
                .setOngoing(running.get());
        if (total > 0) builder.setProgress(total, current, false);
        else if (running.get()) builder.setProgress(0, 0, true);
        return builder.build();
    }

    private void notifyNow(String message, int current, int total) {
        getSystemService(NotificationManager.class).notify(
                NOTIFICATION_ID, notification(message, current, total));
    }

    private void notifyProgressThrottled(String message, int current, int total) {
        long now = android.os.SystemClock.elapsedRealtime();
        long previous = lastNotificationAt.get();
        if (current < total && now - previous < 450L) return;
        if (lastNotificationAt.compareAndSet(previous, now)) notifyNow(message, current, total);
    }

    private File existingPageFile(File directory, int page) {
        String base = String.format(Locale.ROOT, "%04d", page);
        File webp = new File(directory, base + ".webp");
        if (webp.isFile() && webp.length() > 0L) return webp;
        File legacy = new File(directory, base + ".img");
        return legacy.isFile() && legacy.length() > 0L ? legacy : null;
    }

    private int countPages(File directory) {
        File[] files = directory.listFiles(file -> file.isFile()
                && (file.getName().endsWith(".img") || file.getName().endsWith(".webp")));
        return files == null ? 0 : files.length;
    }

    private void deletePartFiles(File directory) {
        File[] files = directory.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (file.isDirectory()) deletePartFiles(file);
            else if (file.getName().endsWith(".part")) file.delete();
        }
    }

    private String seriesTitle(String pageTitle, int episode, String fallback) {
        String withoutSite = value(pageTitle).split("\\|")[0].trim();
        String beforeSubtitle = withoutSite.split(":")[0].trim();
        String cleaned = beforeSubtitle.replaceAll("(?:\\s+" + episode + "화)+\\s*$", "").trim();
        return cleaned.isEmpty() ? fallback : cleaned;
    }

    private String safeName(String value) {
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFC)
                .replaceAll("[<>:\"/\\\\|?*\\x00-\\x1f]", "_")
                .replaceAll("[. ]+$", "").trim();
        return normalized.isEmpty() ? "webtoon" : normalized.substring(0, Math.min(80, normalized.length()));
    }

    private String attribute(String tag, String name) {
        Matcher matcher = ATTRIBUTE.matcher(tag);
        while (matcher.find()) if (name.equalsIgnoreCase(matcher.group(1))) return matcher.group(3).trim();
        return "";
    }

    private String absoluteUrl(String base, String relative) throws Exception {
        return new URL(new URL(base), relative).toString();
    }

    private int numberIn(String text, int fallback) {
        Matcher matcher = Pattern.compile("(\\d+)").matcher(value(text));
        return matcher.find() ? Integer.parseInt(matcher.group(1)) : fallback;
    }

    private String readText(InputStream input) throws Exception {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            StringBuilder text = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) text.append(line).append('\n');
            return text.toString();
        }
    }

    private String htmlDecode(String text) {
        return value(text).replace("&amp;", "&").replace("&quot;", "\"")
                .replace("&#39;", "'").replace("&#x27;", "'").replace("&#X27;", "'")
                .replace("&lt;", "<").replace("&gt;", ">");
    }

    private String stripTags(String text) {
        return value(text).replaceAll("<[^>]+>", " ");
    }

    private String firstNonEmpty(String... values) {
        for (String item : values) if (item != null && !item.isEmpty()) return item;
        return "";
    }

    private Map<String, String> parseCookieJar(String json) {
        Map<String, String> result = new HashMap<>();
        try {
            JSONObject object = new JSONObject(value(json));
            java.util.Iterator<String> keys = object.keys();
            while (keys.hasNext()) {
                String host = keys.next();
                String cookie = object.optString(host, "");
                if (!host.isEmpty() && !cookie.isEmpty()) result.put(host.toLowerCase(Locale.ROOT), cookie);
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    private String cookieForUrl(Map<String, String> jar, String url) {
        try { return value(jar.get(new URL(url).getHost().toLowerCase(Locale.ROOT))); }
        catch (Exception ignored) { return ""; }
    }

    private String value(String text) { return text == null ? "" : text; }

    @Override
    public void onDestroy() {
        cancelled = true;
        executor.shutdownNow();
        pageExecutor.shutdownNow();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
