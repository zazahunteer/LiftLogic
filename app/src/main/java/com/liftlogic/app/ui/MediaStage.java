package com.liftlogic.app.ui;

import android.content.Context;
import android.graphics.ImageDecoder;
import android.graphics.drawable.Animatable2;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.TextureView;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;
import androidx.core.view.ViewCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import com.google.android.material.button.MaterialButton;

import com.liftlogic.app.R;
import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.data.ExerciseMedia;
import com.liftlogic.app.ui.views.AspectFrameLayout;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The demonstration of one exercise, shared by exercise details and the workout's technique
 * sheet. It shows exactly one of these:
 *
 * - a moving repetition (an animated GIF / WebP, or a silent MP4): the first frame and one
 *   Watch demonstration button. Nothing moves before that tap. An animated image cannot seek,
 *   so its controls are Stop and Replay; a video gets Pause and Replay.
 * - the start and the second position next to each other (see {@link ExercisePictures}), no play button.
 * - the pictogram of the equipment when there is nothing else.
 *
 * "Couldn't load the demonstration" is a different state from "no recording", with a real
 * Retry. Playback stops when the screen goes to the background, another window takes the
 * focus, the stage is hidden or it leaves the screen, and the decoder is released then. With
 * system animations turned off, one repetition plays once instead of looping.
 *
 * The stage never touches workout data: it does not log sets or change the timer.
 */
public final class MediaStage extends LinearLayout implements DefaultLifecycleObserver {
    private static final float SQUARE = 1;
    private static final ExecutorService DECODER = Executors.newSingleThreadExecutor();

    private enum State { PICTURES, READY, LOADING, PLAYING, PAUSED, STOPPED, FAILED, UNSUPPORTED }

    private final Exercise exercise;
    private final String name;
    private final ExerciseMedia.Item media;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AspectFrameLayout frame;
    private final ImageView picture;
    private final MaterialButton play;
    private final View problem;
    private final TextView problemText;
    private final View retry;
    private final View controls;
    private final MaterialButton toggle;
    private final int targetWidth;

    private State state;
    private DemoPlayer video;
    private Drawable animation;
    /** Counts decode requests, so a result that arrives after Stop or a new tap is ignored. */
    private int request;

    public MediaStage(Context context, Exercise exercise, boolean compact) {
        super(context);
        setOrientation(VERTICAL);
        this.exercise = exercise;
        this.name = ExerciseWords.name(context, exercise);
        this.media = ExerciseMedia.of(context, exercise.getId());
        LayoutInflater.from(context).inflate(R.layout.view_media_stage, this, true);
        frame = findViewById(R.id.stageFrame);
        picture = findViewById(R.id.stagePicture);
        play = findViewById(R.id.stagePlay);
        problem = findViewById(R.id.stageProblem);
        problemText = findViewById(R.id.stageProblemText);
        retry = findViewById(R.id.stageRetry);
        controls = findViewById(R.id.stageControls);
        toggle = findViewById(R.id.stageToggle);

        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        frame.setMaxHeight(Math.round(screenHeight * (compact ? .3f : .4f)));
        targetWidth = getResources().getDisplayMetrics().widthPixels;

        BaseActivity host = PageUi.host(context);
        if (host != null) {
            host.getLifecycle().addObserver(this);
        }
        bind();
    }

    private void bind() {
        if (media == null || !media.hasClip()) {
            state = State.PICTURES;
            showPictures();
            return;
        }
        bindCredit();
        if (media.isAnimatedImage() && Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            // The platform decodes animated images from Android 9. Older devices get the stills.
            state = State.UNSUPPORTED;
            showPictures();
            addView(PageUi.text(getContext(), getContext().getString(R.string.gx_demo_needs_newer), R.style.Text_Secondary));
            return;
        }
        frame.setAspect(media.clipAspect > 0 ? media.clipAspect : SQUARE);
        showPoster();
        play.setOnClickListener(view -> start());
        retry.setOnClickListener(view -> start());
        toggle.setOnClickListener(view -> onToggle());
        findViewById(R.id.stageReplay).setOnClickListener(view -> replay());
        if (!media.isAnimatedImage()) {
            TextureView texture = findViewById(R.id.stageVideo);
            video = new DemoPlayer(getContext(), texture, media.clip, this::onVideoState);
            video.setLooping(Motion.enabled());
        }
        set(State.READY);
    }

    /** The pictures have their credit in About. A clip can have another author. */
    private void bindCredit() {
        TextView credit = findViewById(R.id.stageCredit);
        String source = media.clipSource != null ? media.clipSource : media.source;
        if (TextUtils.isEmpty(source)) {
            return;
        }
        credit.setVisibility(VISIBLE);
        credit.setText(media.verified ? source : getContext().getString(R.string.gx_demo_credit_unreviewed, source));
    }

    /** The first frame: the start still when there is one, otherwise the list poster. */
    private void showPoster() {
        String asset = media.start != null ? media.start : media.poster;
        if (asset != null) {
            picture.setImageBitmap(ExerciseMedia.decode(getContext(), asset, targetWidth));
        }
    }

    private void showPictures() {
        frame.setVisibility(GONE);
        LinearLayout pictures = PageUi.column(getContext());
        ExercisePictures.add(pictures, exercise);
        addView(pictures, 0, new LayoutParams(-1, -2));
    }

    private void start() {
        if (video != null) {
            findViewById(R.id.stageVideo).setVisibility(VISIBLE);
            video.play();
            return;
        }
        decode();
    }

    private void replay() {
        if (video != null) {
            video.replay();
        } else {
            decode();
        }
    }

    private void onToggle() {
        if (video != null) {
            if (state == State.PLAYING) {
                video.pause();
            } else {
                video.play();
            }
        } else if (state == State.PLAYING) {
            stopAnimation();
        } else {
            decode();
        }
    }

    /** Decodes the animated image away from the main thread, then starts it. */
    private void decode() {
        int mine = ++request;
        set(State.LOADING);
        Context context = getContext().getApplicationContext();
        String path = ExerciseMedia.assetPath(media.clip);
        int width = Math.max(1, frame.getWidth() > 0 ? frame.getWidth() : targetWidth);
        DECODER.execute(() -> {
            Drawable result = null;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                result = Decoder.load(context, path, width);
            }
            Drawable decoded = result;
            main.post(() -> onDecoded(mine, decoded));
        });
    }

    private void onDecoded(int mine, Drawable decoded) {
        if (mine != request || !isAttachedToWindow()) {
            return;
        }
        if (decoded == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !Decoder.isAnimated(decoded)) {
            set(State.FAILED);
            return;
        }
        animation = decoded;
        picture.setImageDrawable(decoded);
        Decoder.start((AnimatedImageDrawable) decoded, !Motion.enabled(), () -> {
            if (animation == decoded && state == State.PLAYING) {
                set(State.STOPPED);
            }
        });
        set(State.PLAYING);
    }

    /** Stops on the current frame. Replay starts again from the first frame. */
    private void stopAnimation() {
        request++;
        if (animation != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ((AnimatedImageDrawable) animation).stop();
        }
        if (state == State.PLAYING || state == State.LOADING) {
            set(State.STOPPED);
        }
    }

    /** Stops and frees the decoder; the first frame comes back with the Play button. */
    public void release() {
        request++;
        if (video != null) {
            video.release();
            findViewById(R.id.stageVideo).setVisibility(GONE);
        }
        if (animation != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ((AnimatedImageDrawable) animation).stop();
            }
            animation = null;
            showPoster();
        }
        if (state == State.PLAYING || state == State.PAUSED || state == State.STOPPED || state == State.LOADING) {
            set(State.READY);
        }
    }

    private void onVideoState(DemoPlayer.State value) {
        switch (value) {
            case LOADING:
                set(State.LOADING);
                break;
            case PLAYING:
                set(State.PLAYING);
                break;
            case PAUSED:
                set(State.PAUSED);
                break;
            case ENDED:
                set(State.STOPPED);
                break;
            case FAILED:
                set(State.FAILED);
                break;
            default:
                if (state != State.READY && state != State.FAILED) {
                    set(State.READY);
                }
                break;
        }
    }

    private void set(State value) {
        state = value;
        boolean active = value == State.PLAYING || value == State.PAUSED || value == State.STOPPED;
        play.setVisibility(value == State.READY ? VISIBLE : GONE);
        controls.setVisibility(active ? VISIBLE : GONE);
        if (video != null) {
            findViewById(R.id.stageVideo).setVisibility(active || value == State.LOADING ? VISIBLE : GONE);
            picture.setVisibility(active ? GONE : VISIBLE);
        }
        if (value == State.LOADING) {
            showProblem(getContext().getString(R.string.gx_demo_loading), false);
        } else if (value == State.FAILED) {
            showProblem(getContext().getString(R.string.gx_demo_failed), true);
        } else {
            problem.setVisibility(GONE);
        }
        boolean isVideo = video != null;
        if (value == State.PLAYING) {
            toggle.setText(isVideo ? R.string.gx_demo_pause : R.string.gx_demo_stop);
        } else {
            toggle.setText(isVideo && value == State.PAUSED ? R.string.gx_demo_play : R.string.gx_demo_play_again);
        }
        // A stopped animated image is replayed by the toggle itself, so one button is enough.
        findViewById(R.id.stageReplay).setVisibility(isVideo ? VISIBLE : GONE);
        frame.setContentDescription(getContext().getString(R.string.gx_demo_description, name));
        ViewCompat.setStateDescription(frame, getContext().getString(stateText(value)));
    }

    private static int stateText(State value) {
        switch (value) {
            case PLAYING:
                return R.string.gx_demo_state_playing;
            case LOADING:
                return R.string.gx_demo_loading;
            case FAILED:
                return R.string.gx_demo_failed;
            case PAUSED:
            case STOPPED:
                return R.string.gx_demo_state_stopped;
            default:
                return R.string.gx_demo_state_ready;
        }
    }

    private void showProblem(String text, boolean canRetry) {
        problem.setVisibility(VISIBLE);
        problemText.setText(text);
        retry.setVisibility(canRetry ? VISIBLE : GONE);
    }

    @Override
    public void onStop(@NonNull LifecycleOwner owner) {
        release();
    }

    @Override
    public void onDestroy(@NonNull LifecycleOwner owner) {
        owner.getLifecycle().removeObserver(this);
        release();
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (!hasWindowFocus) {
            pauseForNow();
        }
    }

    @Override
    public void onVisibilityAggregated(boolean isVisible) {
        super.onVisibilityAggregated(isVisible);
        if (!isVisible) {
            pauseForNow();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        release();
        BaseActivity host = PageUi.host(getContext());
        if (host != null) {
            host.getLifecycle().removeObserver(this);
        }
        super.onDetachedFromWindow();
    }

    /** Another window or a hidden stage: stop, keep the frame, and let the user replay. */
    private void pauseForNow() {
        if (state == State.LOADING || state == State.PLAYING) {
            if (video != null) {
                video.pause();
            } else {
                stopAnimation();
            }
        }
    }

    /** The calls that exist only from Android 9 (API 28). */
    @RequiresApi(Build.VERSION_CODES.P)
    private static final class Decoder {
        static Drawable load(Context context, String path, int width) {
            try {
                ImageDecoder.Source source = ImageDecoder.createSource(context.getAssets(), path);
                return ImageDecoder.decodeDrawable(source, (decoder, info, src) -> {
                    int w = info.getSize().getWidth();
                    if (w > width && w > 0) {
                        int h = Math.max(1, Math.round(info.getSize().getHeight() * (width / (float) w)));
                        decoder.setTargetSize(width, h);
                    }
                });
            } catch (IOException | RuntimeException broken) {
                return null;
            }
        }

        static boolean isAnimated(Drawable drawable) {
            return drawable instanceof AnimatedImageDrawable;
        }

        static void start(AnimatedImageDrawable drawable, boolean once, Runnable ended) {
            drawable.setRepeatCount(once ? 0 : AnimatedImageDrawable.REPEAT_INFINITE);
            drawable.registerAnimationCallback(new Animatable2.AnimationCallback() {
                @Override
                public void onAnimationEnd(Drawable finished) {
                    ended.run();
                }
            });
            drawable.start();
        }
    }
}
