package com.liftlogic.app.data.health;

import android.health.connect.HealthConnectException;
import android.health.connect.HealthConnectManager;
import android.health.connect.ReadRecordsRequestUsingFilters;
import android.health.connect.ReadRecordsResponse;
import android.health.connect.TimeInstantRangeFilter;
import android.health.connect.datatypes.Record;
import android.os.Build;
import android.os.OutcomeReceiver;

import androidx.annotation.RequiresApi;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/** Reads all records of one type from Health Connect, page after page. */
@RequiresApi(api = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
final class HealthRecords {
    private static final int PAGE_SIZE = 1000;
    private static final long NO_MORE_PAGES = -1;

    private final HealthConnectManager manager;
    private final Executor executor;
    private final Consumer<Exception> onError;

    HealthRecords(HealthConnectManager manager, Executor executor, Consumer<Exception> onError) {
        this.manager = manager;
        this.executor = executor;
        this.onError = onError;
    }

    /** Either done with every record, or the error and nothing else. */
    <T extends Record> void read(Class<T> type, TimeInstantRangeFilter time, Consumer<List<T>> done) {
        page(type, time, NO_MORE_PAGES, new ArrayList<>(), done);
    }

    private <T extends Record> void page(Class<T> type, TimeInstantRangeFilter time, long token, List<T> collected,
                                         Consumer<List<T>> done) {
        ReadRecordsRequestUsingFilters.Builder<T> request = new ReadRecordsRequestUsingFilters.Builder<>(type)
                .setTimeRangeFilter(time).setPageSize(PAGE_SIZE);
        if (token != NO_MORE_PAGES) {
            request.setPageToken(token);
        }
        try {
            manager.readRecords(request.build(), executor,
                    new OutcomeReceiver<ReadRecordsResponse<T>, HealthConnectException>() {
                        @Override
                        public void onResult(ReadRecordsResponse<T> response) {
                            collected.addAll(response.getRecords());
                            long next = response.getNextPageToken();
                            if (next != NO_MORE_PAGES) {
                                page(type, time, next, collected, done);
                            } else {
                                done.accept(collected);
                            }
                        }

                        @Override
                        public void onError(HealthConnectException error) {
                            onError.accept(error);
                        }
                    });
        } catch (RuntimeException error) {
            // For example a SecurityException when a permission was taken back during the read.
            onError.accept(error);
        }
    }
}
