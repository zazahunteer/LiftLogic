package com.liftlogic.app.data;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import com.liftlogic.app.core.model.MuscleRegion;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Which verified demonstration belongs to which exercise. The list lives in
 * assets/exercise_media/index.json and is matched by exercise id, so the
 * workout history never depends on a media provider.
 *
 * The pictures come from the RepDB set through tools/exercise_media/import_exercise_pictures.py.
 * They are not in git, so a build without them has the list but no files: every method here then
 * answers null. No entry has a clip yet, so no play button appears. An entry marked "qaOnly" is a
 * technical test clip: it is ignored unless the app runs against the local test emulators.
 */
public final class ExerciseMedia {

    private static final String FOLDER = "exercise_media/";
    private static final String INDEX = FOLDER + "index.json";
    private static final int THUMBNAIL_CACHE_BYTES = 4 * 1024 * 1024;

    /** What the second picture shows, so its caption is a word people use in a gym. */
    public enum Position { BOTTOM, TOP, SQUEEZE, END }

    /**
     * The media of one exercise. Every asset except the source is optional. The rights
     * fields come from the same entry: who made it, under which licence, and whether a
     * qualified person has checked the exact variant and the full repetition.
     */
    public static final class Item {
        /** A moving demonstration of one repetition: an animated GIF or WebP, or a silent MP4. */
        public String clip;
        /** "gif", "webp" or "mp4". */
        public String clipType;
        /** Width / height of the clip, so the stage keeps the whole frame without cropping. */
        public float clipAspect;
        public String clipSource;
        public String poster;
        public String start;
        /** Null when the source has only one usable picture. */
        public String finish;
        public Position position = Position.END;
        /** The only picture shows the second position, not the start. */
        public boolean onlySecond;
        public String source;
        public String provider;
        public String providerAssetId;
        public int version;
        public String origin;
        public String license;
        public boolean verified;
        public final List<String> cues = new ArrayList<>();

        public boolean hasClip() {
            return clip != null;
        }

        /** True for a clip the platform decodes as an animated image (GIF or WebP). */
        public boolean isAnimatedImage() {
            return clip != null && !"mp4".equals(clipType);
        }

        public boolean hasStills() {
            return start != null;
        }
    }

    private static Map<String, Item> items;
    private static final LruCache<String, Bitmap> THUMBNAILS = new LruCache<String, Bitmap>(THUMBNAIL_CACHE_BYTES) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };

    private ExerciseMedia() {
    }

    /** The media of an exercise, or null when there is none. */
    public static synchronized Item of(Context context, String exerciseId) {
        if (items == null) {
            items = load(context, INDEX);
            if ((context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                items.putAll(load(context, FOLDER + "development.json"));
            }
        }
        return items.get(exerciseId);
    }

    /** A small static picture for a list row, or null. It never plays while the list scrolls. */
    public static Bitmap thumbnail(Context context, String exerciseId, int sizePixels) {
        Item item = of(context, exerciseId);
        String asset = item == null ? null : item.poster != null ? item.poster : item.start;
        if (asset == null) {
            return null;
        }
        Bitmap cached = THUMBNAILS.get(asset);
        if (cached != null) {
            return cached;
        }
        Bitmap decoded = decode(context, asset, sizePixels);
        if (decoded != null) {
            THUMBNAILS.put(asset, decoded);
        }
        return decoded;
    }

    /** The body with one muscle in colour, or null when the pictures are not in this build. */
    public static Bitmap muscle(Context context, MuscleRegion region, int sizePixels) {
        return decode(context, "muscle_" + region.name().toLowerCase(Locale.ROOT) + ".webp", sizePixels);
    }

    /** Reads a picture of the media folder, scaled down to about the wanted size. */
    public static Bitmap decode(Context context, String asset, int sizePixels) {
        try (InputStream bounds = context.getAssets().open(FOLDER + asset)) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(bounds, null, options);
            int sample = 1;
            while (Math.min(options.outWidth, options.outHeight) / (sample * 2) >= sizePixels) {
                sample *= 2;
            }
            try (InputStream image = context.getAssets().open(FOLDER + asset)) {
                BitmapFactory.Options scaled = new BitmapFactory.Options();
                scaled.inSampleSize = sample;
                return BitmapFactory.decodeStream(image, null, scaled);
            }
        } catch (IOException missing) {
            return null;
        }
    }

    public static String assetPath(String asset) {
        return FOLDER + asset;
    }

    private static Map<String, Item> load(Context context, String index) {
        Map<String, Item> result = new HashMap<>();
        String json;
        try (InputStream input = context.getAssets().open(index)) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) > 0) {
                bytes.write(buffer, 0, read);
            }
            json = new String(bytes.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException noIndex) {
            return result;
        }
        try {
            JSONObject root = new JSONObject(json);
            JSONArray entries = root.getJSONArray("items");
            for (int i = 0; i < entries.length(); i++) {
                JSONObject entry = entries.getJSONObject(i);
                if (entry.optBoolean("qaOnly", false) && !Backend.emulated()) {
                    continue;
                }
                Item item = new Item();
                item.clip = text(entry, "clip");
                item.clipType = item.clip == null ? null : typeOf(item.clip, text(entry, "clipType"));
                item.clipAspect = (float) entry.optDouble("clipAspect", 0);
                item.clipSource = text(entry, "clipSource");
                item.provider = text(entry, "provider");
                item.providerAssetId = text(entry, "providerAssetId");
                item.version = entry.optInt("version", 1);
                item.origin = text(entry, "origin");
                item.license = text(entry, "license");
                item.verified = entry.optBoolean("verified", false);
                item.poster = text(entry, "poster");
                item.start = text(entry, "start");
                item.finish = text(entry, "finish");
                item.position = position(text(entry, "position"));
                item.onlySecond = "second".equals(text(entry, "show"));
                item.source = text(entry, "source");
                JSONArray cues = entry.optJSONArray("cues");
                for (int c = 0; cues != null && c < cues.length() && c < 3; c++) {
                    item.cues.add(cues.getString(c));
                }
                result.put(entry.getString("exerciseId"), item);
            }
        } catch (JSONException broken) {
            result.clear();
        }
        return result;
    }

    private static Position position(String word) {
        for (Position position : Position.values()) {
            if (position.name().equalsIgnoreCase(word)) {
                return position;
            }
        }
        return Position.END;
    }

    /** A string field, or null when it is missing or JSON null ("null" is not a file name). */
    private static String text(JSONObject entry, String key) {
        return entry.isNull(key) ? null : entry.optString(key, null);
    }

    /** The declared type, or the one the file name implies. */
    static String typeOf(String file, String declared) {
        if (declared != null) {
            return declared.toLowerCase(Locale.ROOT);
        }
        String lower = file.toLowerCase(Locale.ROOT);
        return lower.endsWith(".mp4") ? "mp4" : lower.endsWith(".webp") ? "webp" : "gif";
    }
}
