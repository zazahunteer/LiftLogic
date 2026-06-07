package com.liftlogic.app.background;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.liftlogic.app.R;
import com.liftlogic.app.core.engine.RestClock;
import com.liftlogic.app.data.Prefs;
import com.liftlogic.app.data.RestStore;
import com.liftlogic.app.ui.AppLanguage;

/**
 * Counts down the rest between two sets.
 * <p>
 * It is a foreground service, so the countdown keeps running when the screen
 * is off or the user opens another app. The time left is shown in a
 * notification with two buttons. When the rest is over the phone vibrates
 * and a voice says which set comes next.
 * <p>
 * The workout screen connects to the service with a Binder to draw the timer
 * and to add time or skip the rest.
 */
public class RestTimerService extends Service {

    public static final String ACTION_START = "com.liftlogic.app.timer.START";
    public static final String ACTION_ADD = "com.liftlogic.app.timer.ADD";
    /** Stops the clock, or lets it go on. */
    public static final String ACTION_PAUSE = "com.liftlogic.app.timer.PAUSE";
    public static final String ACTION_STOP = "com.liftlogic.app.timer.STOP";

    private static final String EXTRA_SECONDS = "seconds";
    private static final String EXTRA_NEXT_TEXT = "next_text";
    private static final String EXTRA_NEXT_SPEECH = "next_speech";

    private static final int EXTRA_TIME_SECONDS = 15;
    private static final long VIBRATION_MILLIS = 400;
    /** The longest silence of the voice before the service stops. A long phrase is not cut in the middle. */
    private static final long SPEECH_LIMIT_MILLIS = 6000;
    /** The processor stays awake a little longer than the rest, never without an end. */
    private static final long WAKE_MARGIN_MILLIS = 10_000;

    /** The workout screen gets the countdown through this interface. */
    public interface Listener {
        void onTimerTick(int secondsLeft, int totalSeconds);

        void onTimerFinished();
    }

    /** Gives the screen a reference to this service. */
    public class LocalBinder extends Binder {
        public RestTimerService getService() {
            return RestTimerService.this;
        }
    }

    private final IBinder binder = new LocalBinder();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tick;
    private final Runnable end = this::end;

    private boolean foreground;
    /** A rest was started here and its end was not announced yet. */
    private boolean armed;
    /** The rest is over and the voice is still talking. */
    private boolean announcing;
    private RestStore store;
    private int secondsLeft;
    private int totalSeconds;
    private String nextText = "";
    private String nextSpeech = "";
    private Listener listener;
    private TextToSpeech speech;
    private boolean speechReady;
    /** Grows with every phrase, so the end of an old phrase never stops a new rest. */
    private int phrase;
    private AudioManager audio;
    private AudioFocusRequest focus;
    private PowerManager.WakeLock wakeLock;
    private long wakeUntil;

    /**
     * Starts a rest.
     * @param seconds the length of the rest
     * @param nextText a line about the next set, shown in the notification
     * @param nextSpeech the same line in words, for the voice
     */
    public static void start(Context context, int seconds, String nextText, String nextSpeech) {
        Intent intent = new Intent(context, RestTimerService.class)
                .setAction(ACTION_START)
                .putExtra(EXTRA_SECONDS, seconds)
                .putExtra(EXTRA_NEXT_TEXT, nextText)
                .putExtra(EXTRA_NEXT_SPEECH, nextSpeech);
        ContextCompat.startForegroundService(context, intent);
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(AppLanguage.use(base));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        store = new RestStore(this);
        audio = getSystemService(AudioManager.class);
        AudioAttributes voice = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
        // Music gets quieter for one phrase and comes back. A call that starts stops the phrase.
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(voice)
                .setOnAudioFocusChangeListener(change -> {
                    if (announcing && (change == AudioManager.AUDIOFOCUS_LOSS
                            || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)) {
                        end();
                    }
                }, handler).build();
        wakeLock = getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "liftlogic:rest");
        wakeLock.setReferenceCounted(false);
        speech = new TextToSpeech(this, status -> {
            speechReady = status == TextToSpeech.SUCCESS;
            if (speechReady) {
                speechReady = speech.setLanguage(AppLanguage.locale()) >= TextToSpeech.LANG_AVAILABLE;
                speech.setAudioAttributes(voice);
                speech.setOnUtteranceProgressListener(new PhraseEnd());
            }
        });
    }

    /** The engine reports from its own thread; the service works only on the main one. */
    private class PhraseEnd extends UtteranceProgressListener {
        @Override
        public void onStart(String id) {
            stillTalking(id);
        }

        @Override
        public void onRangeStart(String id, int start, int end, int frame) {
            stillTalking(id);
        }

        private void stillTalking(String id) {
            handler.post(() -> {
                if (announcing && id.equals(String.valueOf(phrase))) {
                    handler.removeCallbacks(end);
                    handler.postDelayed(end, SPEECH_LIMIT_MILLIS);
                }
            });
        }

        @Override
        public void onDone(String id) {
            finished(id);
        }

        @Override
        public void onError(String id) {
            finished(id);
        }

        private void finished(String id) {
            handler.post(() -> {
                if (announcing && id.equals(String.valueOf(phrase))) {
                    Log.i("RestTimerService", "Phrase finished");
                    end();
                }
            });
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_START.equals(action)) {
            begin(textExtra(intent, EXTRA_NEXT_TEXT), textExtra(intent, EXTRA_NEXT_SPEECH));
            store.describe(nextText, nextSpeech);
        } else if (ACTION_ADD.equals(action) || ACTION_PAUSE.equals(action)) {
            if (ACTION_PAUSE.equals(action)) {
                store.toggle();
            } else {
                store.adjust(EXTRA_TIME_SECONDS);
            }
            tick();
            if (!armed && !announcing) {
                resumeAfterKill(); // the button of a notification whose process was ended
            }
        } else if (ACTION_STOP.equals(action)) {
            skip();
        } else {
            resumeAfterKill();
        }
        // After the system ends the process it starts the service again without an intent.
        return START_STICKY;
    }

    private void begin(String text, String spoken) {
        stopTalking();
        handler.removeCallbacksAndMessages(null);
        nextText = text;
        nextSpeech = spoken;
        foreground = true;
        armed = true;
        refresh();
        RestNotification.startForeground(this, buildNotification());
        tick();
    }

    /** The saved clock knows how much is left. A rest that ended meanwhile is not announced late. */
    private void resumeAfterKill() {
        RestClock clock = store.read();
        if (store.left(clock) <= 0) {
            end();
            return;
        }
        try {
            begin(clock.nextText == null ? "" : clock.nextText, clock.nextSpeech == null ? "" : clock.nextSpeech);
        } catch (IllegalStateException notAllowed) {
            // Android may forbid this from the background. The workout screen still shows the time left.
            Log.w("RestTimerService", "The rest goes on without a notification", notAllowed);
            foreground = false;
            armed = false;
            stopSelf();
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        stopTalking();
        speech.shutdown();
        letSleep();
        super.onDestroy();
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public boolean isRunning() {
        return store.left(store.read()) > 0;
    }

    public int getSecondsLeft() {
        refresh();
        return secondsLeft;
    }

    public int getTotalSeconds() {
        refresh();
        return totalSeconds;
    }

    private void refresh() {
        RestClock clock = store.read();
        secondsLeft = (int) Math.ceil(store.left(clock) / 1000.0);
        totalSeconds = clock == null ? 0 : (int) (clock.total / 1000);
    }

    /** Ends the rest without an announcement, also in the middle of the phrase. */
    public void skip() {
        store.clear();
        end();
    }

    private void tick() {
        handler.removeCallbacks(tick);
        RestClock clock = store.read();
        long left = store.left(clock);
        refresh();
        if (left <= 0) {
            if (announcing) {
                return; // the voice ends the service
            }
            // No clock means the rest was skipped or undone on a screen: that is not "over".
            if (armed && clock != null) {
                announce();
            } else {
                end();
            }
            return;
        }
        if (clock.paused) {
            letSleep();
        } else if (armed) {
            stayAwake(left);
        }
        if (foreground) {
            getSystemService(NotificationManager.class).notify(NotificationHelper.ID_TIMER, buildNotification());
        }
        if (listener != null) {
            listener.onTimerTick(secondsLeft, totalSeconds);
        }
        handler.postDelayed(tick, RestClock.untilNextSecond(left));
    }

    /**
     * Keeps the processor on until the rest is over. A foreground service alone does not: with the
     * screen off the phone may sleep and the countdown would end late. An exact alarm would need a
     * special permission that the user has to find in the settings; this needs none.
     */
    private void stayAwake(long left) {
        long until = SystemClock.elapsedRealtime() + left;
        if (!wakeLock.isHeld() || Math.abs(until - wakeUntil) > 1000) {
            wakeUntil = until;
            wakeLock.acquire(left + SPEECH_LIMIT_MILLIS + WAKE_MARGIN_MILLIS);
        }
    }

    private void letSleep() {
        if (wakeLock.isHeld()) {
            wakeLock.release();
        }
    }

    /** The rest is over: vibrates, says what comes next and stays until the phrase ends. */
    private void announce() {
        Log.i("RestTimerService", "Rest over, late by ms: " + store.lateBy());
        armed = false;
        announcing = true;
        store.clear();
        if (listener != null) {
            listener.onTimerFinished();
        }
        Vibrator vibrator = getSystemService(Vibrator.class);
        if (vibrator != null && vibrator.hasVibrator()) {
            vibrator.vibrate(VibrationEffect.createOneShot(VIBRATION_MILLIS, VibrationEffect.DEFAULT_AMPLITUDE));
        }
        if (!speak()) {
            handler.postDelayed(end, VIBRATION_MILLIS);
            return;
        }
        if (foreground) {
            getSystemService(NotificationManager.class).notify(NotificationHelper.ID_TIMER, buildNotification());
        }
        handler.postDelayed(end, SPEECH_LIMIT_MILLIS);
    }

    /** False when the voice is off, not ready, or a call has the sound. */
    private boolean speak() {
        if (!speechReady || !new Prefs(this).isVoiceEnabled() || audio.getMode() != AudioManager.MODE_NORMAL
                || audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            return false;
        }
        phrase++;
        String text = getString(R.string.speech_rest_over) + " " + nextSpeech;
        return speech.speak(text, TextToSpeech.QUEUE_FLUSH, null, String.valueOf(phrase)) == TextToSpeech.SUCCESS;
    }

    private void stopTalking() {
        announcing = false;
        phrase++;
        speech.stop();
        audio.abandonAudioFocusRequest(focus);
    }

    private void end() {
        handler.removeCallbacksAndMessages(null);
        stopTalking();
        letSleep();
        armed = false;
        secondsLeft = 0;
        stopForeground(STOP_FOREGROUND_REMOVE);
        foreground = false;
        if (listener != null) {
            listener.onTimerFinished();
        }
        stopSelf();
    }

    private Notification buildNotification() {
        RestClock clock = store.read();
        return RestNotification.build(this, announcing, clock != null && clock.paused, secondsLeft, nextText);
    }

    private static String textExtra(Intent intent, String key) {
        String text = intent.getStringExtra(key);
        return text == null ? "" : text;
    }
}
