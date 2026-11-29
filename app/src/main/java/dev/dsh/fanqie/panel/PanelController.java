package dev.dsh.fanqie.panel;

import android.app.Activity;

/** Stable Hook-facing lifecycle bridge; presentation is owned by PanelPresenter. */
public final class PanelController {
    private final PanelPresenter presenter = new PanelPresenter();

    public void onResume(Activity activity, String runtime) {
        presenter.onResume(activity, runtime);
    }

    public void onPause(Activity activity) {
        presenter.onPause(activity);
    }

    public void onDestroy(Activity activity) {
        presenter.onDestroy(activity);
    }
}
