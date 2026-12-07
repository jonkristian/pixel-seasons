package io.github.pixelseasons;

import android.service.dreams.DreamService;

/** The system screensaver; Android starts and stops it. */
public final class SeasonsDream extends DreamService {
    private SeasonsView view;

    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(false);
        view = new SeasonsView(this);
        setContentView(view);
    }

    @Override public void onDreamingStarted() {
        super.onDreamingStarted();
        if (view != null) view.start();
    }

    @Override public void onDreamingStopped() {
        if (view != null) view.stop();
        super.onDreamingStopped();
    }

    @Override public void onDetachedFromWindow() {
        if (view != null) { view.stop(); view = null; }
        super.onDetachedFromWindow();
    }
}
