package com.liftlogic.app.ui;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.view.Surface;
import android.view.TextureView;

import androidx.annotation.NonNull;

import com.liftlogic.app.data.ExerciseMedia;

import java.io.IOException;

/**
 * Plays one short silent clip from the app's assets. It takes no audio focus,
 * so music and the rest timer go on, and it is released when the screen closes.
 */
final class DemoPlayer implements TextureView.SurfaceTextureListener {

    enum State { IDLE, LOADING, PLAYING, PAUSED, ENDED, FAILED }

    interface Listener {
        void onStateChanged(State state);
    }

    private final Context context;
    private final TextureView texture;
    private final String asset;
    private final Listener listener;
    private MediaPlayer player;
    private Surface surface;
    private State state = State.IDLE;
    private boolean looping;
    private boolean startWhenReady;

    DemoPlayer(Context context, TextureView texture, String asset, Listener listener) {
        this.context = context.getApplicationContext();
        this.texture = texture;
        this.asset = asset;
        this.listener = listener;
        texture.setSurfaceTextureListener(this);
    }

    State state() {
        return state;
    }

    boolean isLooping() {
        return looping;
    }

    void setLooping(boolean value) {
        looping = value;
        if (player != null) {
            player.setLooping(value);
        }
    }

    /** Starts, or continues after a pause. */
    void play() {
        if (state == State.PAUSED) {
            player.start();
            set(State.PLAYING);
            return;
        }
        if (state == State.ENDED) {
            replay();
            return;
        }
        startWhenReady = true;
        set(State.LOADING);
        if (texture.isAvailable()) {
            prepare(texture.getSurfaceTexture());
        }
    }

    void pause() {
        if (state == State.PLAYING) {
            player.pause();
            set(State.PAUSED);
        }
    }

    void replay() {
        if (player != null && (state == State.PLAYING || state == State.PAUSED || state == State.ENDED)) {
            player.seekTo(0);
            player.start();
            set(State.PLAYING);
        } else {
            play();
        }
    }

    /** Stops and frees the decoder. A later play() starts from the beginning. */
    void release() {
        startWhenReady = false;
        if (player != null) {
            player.release();
            player = null;
        }
        if (surface != null) {
            surface.release();
            surface = null;
        }
        set(State.IDLE);
    }

    private void prepare(SurfaceTexture surfaceTexture) {
        if (player != null) {
            return;
        }
        try (AssetFileDescriptor file = context.getAssets().openFd(
                ExerciseMedia.assetPath(asset))) {
            surface = new Surface(surfaceTexture);
            MediaPlayer created = new MediaPlayer();
            player = created;
            created.setSurface(surface);
            created.setDataSource(file.getFileDescriptor(), file.getStartOffset(), file.getLength());
            created.setVolume(0f, 0f);
            created.setLooping(looping);
            created.setOnPreparedListener(ready -> {
                if (startWhenReady) {
                    ready.start();
                    set(State.PLAYING);
                }
            });
            created.setOnVideoSizeChangedListener((sized, width, height) -> fitInside(width, height));
            created.setOnCompletionListener(done -> {
                if (!looping) {
                    set(State.ENDED);
                }
            });
            created.setOnErrorListener((failed, what, extra) -> {
                fail();
                return true;
            });
            created.prepareAsync();
        } catch (IOException | IllegalStateException | IllegalArgumentException error) {
            fail();
        }
    }

    /**
     * Scales the picture to fit inside the view with its own proportions, so the lifter,
     * the bar and the feet stay in view (a TextureView stretches by default).
     */
    private void fitInside(int videoWidth, int videoHeight) {
        int width = texture.getWidth();
        int height = texture.getHeight();
        if (videoWidth <= 0 || videoHeight <= 0 || width <= 0 || height <= 0) {
            return;
        }
        float scale = Math.min(width / (float) videoWidth, height / (float) videoHeight);
        Matrix matrix = new Matrix();
        matrix.setScale(videoWidth * scale / width, videoHeight * scale / height, width / 2f, height / 2f);
        texture.setTransform(matrix);
    }

    private void fail() {
        if (player != null) {
            player.release();
            player = null;
        }
        startWhenReady = false;
        set(State.FAILED);
    }

    private void set(State value) {
        state = value;
        listener.onStateChanged(value);
    }

    @Override
    public void onSurfaceTextureAvailable(@NonNull SurfaceTexture surfaceTexture, int width, int height) {
        if (startWhenReady && player == null) {
            prepare(surfaceTexture);
        }
    }

    @Override
    public void onSurfaceTextureSizeChanged(@NonNull SurfaceTexture surfaceTexture, int width, int height) {
    }

    @Override
    public boolean onSurfaceTextureDestroyed(@NonNull SurfaceTexture surfaceTexture) {
        release();
        return true;
    }

    @Override
    public void onSurfaceTextureUpdated(@NonNull SurfaceTexture surfaceTexture) {
    }
}
