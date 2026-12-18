package com.liftlogic.app.data.ai;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;

import com.liftlogic.app.core.body.Measurement;
import com.liftlogic.app.core.model.Workout;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DayLog;
import com.liftlogic.app.data.body.BodyRepository;

import java.io.File;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * The AI parts of one signed-in user: settings, encrypted keys, chat file,
 * providers and a small cache of built contexts.
 *
 * A session belongs to exactly one account. When another account signs in on
 * the same phone, a new session with that account's own files is made, so
 * keys, chats and data of two users never meet.
 */
public final class AiSession {
    private static AiSession current;

    private final Context context;
    private final String uid;
    private final AiStateStore store;
    private final AiState state;
    private final CredentialStore credentials;
    private final ChatStore chat;
    private final Poster poster;
    private final BooleanSupplier online;
    private final BuiltInAiProvider builtIn;
    /** Built contexts by question topics; dropped when the user's data changes. */
    private final Map<String, CoachPacket.Result> contextCache =
            new LinkedHashMap<String, CoachPacket.Result>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, CoachPacket.Result> eldest) {
            return size() > 8;
        }
    };
    private String cacheFingerprint;

    private AiSession(Context context, String uid) {
        this.context = context.getApplicationContext();
        this.uid = uid;
        String scope = UserScope.of(uid);
        store = new AiStateStore(this.context, scope);
        state = store.load();
        credentials = new CredentialStore(this.context, scope);
        chat = new ChatStore(new File(this.context.getFilesDir(), "ai/" + scope));
        Handler handler = new Handler(Looper.getMainLooper());
        poster = new Poster() {
            @Override
            public void post(Runnable task) {
                handler.post(task);
            }

            @Override
            public void postDelayed(Runnable task, long delayMillis) {
                handler.postDelayed(task, delayMillis);
            }

            @Override
            public void cancel(Runnable task) {
                handler.removeCallbacks(task);
            }
        };
        online = () -> isOnline(this.context);
        BuiltInModel.refresh(this.context);
        builtIn = new BuiltInAiProvider(this.context, online);
    }

    /** The session of the signed-in user, or null when nobody is signed in. */
    public static synchronized AiSession get(Context context) {
        String uid = AppData.get().auth().uid();
        if (uid == null) {
            current = null;
            return null;
        }
        if (current == null || !current.uid.equals(uid)) {
            current = new AiSession(context, uid);
        }
        return current;
    }

    /** Forgets the in-memory session at sign out. The user's encrypted files stay for their next sign in. */
    public static synchronized void signOut() {
        current = null;
    }

    public AiState state() {
        return state;
    }

    public void save() {
        store.save(state);
    }

    public AiStateStore store() {
        return store;
    }

    public CredentialStore credentials() {
        return credentials;
    }

    public ChatStore chat() {
        return chat;
    }

    public Poster poster() {
        return poster;
    }

    public boolean online() {
        return online.getAsBoolean();
    }

    /** An adapter for the given provider and key, or null when the address is not allowed. */
    public AiProvider provider(AiProviderType type, String apiKey, String baseUrl) {
        switch (type) {
            case ANTHROPIC:
                return new AnthropicProvider(apiKey, poster, online);
            case GEMINI:
                return new GeminiProvider(apiKey, poster, online);
            case OPENAI:
            case OPENROUTER:
                return new OpenAiCompatibleProvider(type, apiKey, type.defaultBaseUrl, poster, online);
            case CUSTOM:
                return EndpointPolicy.validate(baseUrl) != null ? null
                        : new OpenAiCompatibleProvider(type, apiKey, baseUrl, poster, online);
            default:
                return builtIn;
        }
    }

    /** The user's chosen provider with its saved key, or null when something is missing. */
    public AiProvider ownProvider() {
        if (state.provider == null) {
            return null;
        }
        String key = credentials.load(state.provider);
        return key == null ? null : provider(state.provider, key, state.baseUrl);
    }

    public CoachRouter router() {
        return new CoachRouter(state, this::save, state.mode == AiState.Mode.OWN ? ownProvider() : null, builtIn,
                poster, System::currentTimeMillis, ZoneId.systemDefault(), new Random());
    }

    /** The app's data of this user, read only. */
    public CoachContext.Data data() {
        AppData app = AppData.get();
        CoachContext.Data data = new CoachContext.Data();
        data.profile = app.getProfile();
        data.workouts = app.getWorkouts();
        data.dayLogs = app.days().all();
        data.healthDays = app.health().getDays();
        data.readiness = app.getReadiness();
        data.nutritionOf = app.days()::nutritionOf;
        BodyRepository body = BodyRepository.get(context);
        if (body != null) {
            data.measurements = body.all();
            data.weightPreferred = body.preferredFor("WEIGHT");
        }
        data.nowMillis = System.currentTimeMillis();
        data.zone = ZoneId.systemDefault();
        return data;
    }

    /**
     * The context packet for one request and one recipient, built again only
     * when the user's data, the question or that recipient's approvals changed.
     */
    public CoachPacket.Result packet(CoachContext.Data data, QuestionTopics topics, CoachPacket.Mode mode,
                                     String question, String recipient, boolean compact) {
        String fingerprint = fingerprint(data);
        if (!fingerprint.equals(cacheFingerprint)) {
            contextCache.clear();
            cacheFingerprint = fingerprint;
        }
        Set<SharePolicy.Category> allowed = state.allowed(recipient);
        String key = recipient + "|" + allowed + "|" + mode + "|" + question + "|" + topics.program + "|"
                + topics.recovery + "|" + topics.nutrition + "|" + topics.body + "|" + topics.appHelp + "|"
                + topics.exerciseIds + "|" + compact;
        CoachPacket.Result cached = contextCache.get(key);
        if (cached == null) {
            cached = CoachPacket.build(data, topics, mode, question, allowed, compact);
            contextCache.put(key, cached);
        }
        return cached;
    }

    /** Forgets built packets, for example after the user changed what may be shared. */
    public void forgetPackets() {
        contextCache.clear();
        cacheFingerprint = null;
    }

    /** Changes whenever anything the context is built from changes. */
    static String fingerprint(CoachContext.Data data) {
        long days = 0;
        for (DayLog log : data.dayLogs.values()) {
            days = days * 31 + log.getEpochDay();
            days = days * 31 + (log.getCheckIn() == null ? 0 : log.getCheckIn().getTimeMillis());
            days = days * 31 + (log.getNutrition() == null ? 0 : log.getNutrition().getUpdatedAt());
            days = days * 31 + (log.getManualSleepMinutes() == null ? 0 : log.getManualSleepMinutes());
            days = days * 31 + (log.getWeightKg() == null ? 0 : Math.round(log.getWeightKg() * 10));
        }
        long body = 0;
        for (Measurement m : data.measurements) {
            body = body * 31 + m.id.hashCode();
            body = body * 31 + Double.hashCode(m.value) + m.modifiedMillis;
        }
        days = days * 31 + body + data.weightPreferred.hashCode();
        long sets = 0;
        for (Workout workout : data.workouts) {
            sets = sets * 31 + workout.getDateMillis() + workout.getSets().size();
        }
        return LocalDate.now(data.zone) + "|" + data.workouts.size() + "|" + sets + "|" + days + "|"
                + data.healthDays.size() + "|" + data.readiness.asOfMillis + "|"
                + data.profile.getPlanRevision() + "|" + data.profile.getPlanMode() + "|"
                + data.profile.getWeightUpdatedAt() + "|" + data.profile.getNutritionTargetsChangedAt() + "|"
                + data.profile.getNutritionSource() + "|" + data.profile.getLiftGoals() + "|"
                + data.profile.getPriorityMuscles() + "|" + data.profile.getNextPlanIndex() + "|"
                + data.profile.getGoal() + "|" + data.profile.getExtraSets();
    }

    private static boolean isOnline(Context context) {
        ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
        if (manager == null) {
            return true;
        }
        NetworkCapabilities capabilities = manager.getNetworkCapabilities(manager.getActiveNetwork());
        return capabilities != null && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }
}
