package com.liftlogic.app.ui;

import android.content.Context;

import com.liftlogic.app.R;
import com.liftlogic.app.data.ai.SharePolicy;

/** The words for the states, failures and data categories of the coach. */
final class CoachTexts {
    private CoachTexts() {
    }

    static String category(Context c, SharePolicy.Category category) {
        switch (category) {
            case TRAINING:
                return c.getString(R.string.bx_share_training);
            case CHECK_IN:
                return c.getString(R.string.bx_share_check_in);
            case MANUAL_BODY:
                return c.getString(R.string.bx_share_body);
            case MANUAL_FOOD:
                return c.getString(R.string.bx_share_food);
            default:
                return c.getString(R.string.bx_share_sleep);
        }
    }

    /** Data that never leaves the phone. */
    static String kept(Context c, SharePolicy.DeviceCategory category) {
        switch (category) {
            case WATCH_SLEEP:
                return c.getString(R.string.bx_kept_watch_sleep);
            case RESTING_METRICS:
                return c.getString(R.string.bx_kept_resting);
            case IMPORTED_FOOD:
                return c.getString(R.string.bx_kept_food);
            case SCALE_READINGS:
                return c.getString(R.string.bx_kept_scale);
            default:
                return c.getString(R.string.bx_kept_readiness);
        }
    }
}
