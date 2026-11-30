package com.liftlogic.app.ui;

import android.content.Context;

import com.liftlogic.app.R;
import com.liftlogic.app.data.ai.AiError;
import com.liftlogic.app.data.ai.AiState;
import com.liftlogic.app.data.ai.BuiltInAiProvider;
import com.liftlogic.app.data.ai.CoachRouter;
import com.liftlogic.app.data.ai.SharePolicy;

/** The words for the states, failures and data categories of the coach. */
final class CoachTexts {
    private CoachTexts() {
    }

    /** Why another provider answers, or why nobody does. */
    static String notice(Context c, CoachRouter.Reason reason, boolean switched, AiError cause) {
        switch (reason) {
            case QUOTA:
                return c.getString(switched ? R.string.notice_switched_quota : R.string.notice_quota);
            case INVALID_KEY:
                return c.getString(switched ? R.string.notice_switched_invalid : R.string.notice_invalid);
            case PERMISSION:
                return c.getString(switched ? R.string.notice_switched_permission : R.string.notice_permission);
            case MODEL:
                return c.getString(switched ? R.string.notice_switched_model : R.string.notice_model);
            case TEMPORARY:
                return c.getString(switched ? R.string.notice_switched_temporary : R.string.notice_temporary);
            case NOT_CONNECTED:
                return c.getString(switched ? R.string.notice_switched_not_connected : R.string.notice_not_connected);
            case BUDGET:
                return c.getString(switched ? R.string.notice_switched_budget : R.string.notice_budget);
            case PAUSED:
                return c.getString(switched ? R.string.notice_switched_paused : R.string.notice_paused);
            default:
                return c.getString(switched ? R.string.notice_switched_other : R.string.notice_other, detail(cause));
        }
    }

    private static String detail(AiError error) {
        return error.getMessage().isEmpty() ? error.kind.name() : error.getMessage();
    }

    static String failure(Context c, AiError error) {
        switch (error.kind) {
            case OFFLINE:
                return c.getString(R.string.fail_offline);
            case SAFETY:
                return c.getString(R.string.fail_safety);
            case BUILT_IN_LIMIT:
                return c.getString(R.string.fail_builtin_limit, AiState.BUILT_IN_DAILY_LIMIT);
            case UNAVAILABLE:
                return c.getString(BuiltInAiProvider.CODE_APP_CHECK.equals(error.providerCode)
                        ? R.string.fail_app_check : R.string.fail_unavailable);
            case MODEL_UNAVAILABLE:
                return c.getString(R.string.fail_model);
            case TIMEOUT:
                return c.getString(R.string.fail_timeout);
            case RATE_LIMIT:
                if ("firebase_quota".equals(error.providerCode)) {
                    return c.getString(R.string.fail_builtin_busy);
                }
                return c.getString(R.string.fail_generic, error.getMessage());
            default:
                return c.getString(R.string.fail_generic, detail(error));
        }
    }

    /** The one cause the status row shows. */
    static int status(CoachRouter.Reason reason) {
        switch (reason) {
            case INVALID_KEY:
                return R.string.coach_status_invalid_key;
            case PERMISSION:
                return R.string.coach_status_permission;
            case MODEL:
                return R.string.coach_status_model;
            case QUOTA:
            case PAUSED:
                return R.string.coach_status_paused;
            case BUDGET:
                return R.string.coach_status_budget;
            default:
                return R.string.coach_status_not_connected;
        }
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
